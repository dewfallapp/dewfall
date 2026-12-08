package io.github.dewfallapp.core.download

import io.github.dewfallapp.core.data.download.QueueState
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.VideoId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

private val VIDEO = VideoId("aaaaaaaaaaa")

/** How long a lock test may take before it fails instead of hanging. */
private val LOCK_LIMIT = 10.seconds

/** How long a lock test waits for a cancelled wait to give the lock back. */
private val LOCK_SETTLE = 200.milliseconds

class QueueSchedulerTest {
    private val queue = FakeQueue()
    private val runState = DownloadRunState()
    private val launcher = CountingLauncher()

    private fun scheduler(scope: CoroutineScope) =
        QueueScheduler(queue, runState, launcher, FakeBackups(), StopCheck {}, scope, Logger.Silent)

    @Test
    fun `a waiting download schedules a run`() = runTest {
        queue.add(FakeRow(VIDEO, "f"))

        scheduler(backgroundScope).startNow()

        assertEquals(1, launcher.launches)
        assertEquals(RunPhase.SCHEDULED, runState.phase)
    }

    @Test
    fun `nothing waits, nothing is scheduled`() = runTest {
        queue.add(FakeRow(VIDEO, "f", state = QueueState.PAUSED))

        scheduler(backgroundScope).startNow()

        assertEquals(0, launcher.launches)
        assertEquals(RunPhase.IDLE, runState.phase)
    }

    @Test
    fun `no run is scheduled while one is scheduled or running`() = runTest {
        queue.add(FakeRow(VIDEO, "f"))
        for (phase in listOf(RunPhase.SCHEDULED, RunPhase.RUNNING)) {
            runState.phase = phase

            scheduler(backgroundScope).startNow()

            assertEquals(0, launcher.launches)
            assertEquals(phase, runState.phase)
            // Only a running run marks the ask: a scheduled one claims everything anyway.
            assertEquals(phase == RunPhase.RUNNING, runState.askedDuringRun)
        }
    }

    @Test
    fun `a backup run is handed back to the user-initiated job once, with its rows as they are`() =
        runTest {
            queue.add(FakeRow(VIDEO, "f", state = QueueState.DOWNLOADING))
            runState.phase = RunPhase.RUNNING
            runState.backupRun = true
            val scheduler = scheduler(backgroundScope)

            scheduler.startNow()
            scheduler.startNow()

            assertEquals(1, launcher.launches)
            assertFalse(runState.backupRun)
            assertEquals(QueueState.DOWNLOADING, queue.row(VIDEO).state)
            assertEquals(RunPhase.RUNNING, runState.phase)
        }

    @Test
    fun `a refused hand-back is tried again at the next start`() = runTest {
        queue.add(FakeRow(VIDEO, "f", state = QueueState.DOWNLOADING))
        runState.phase = RunPhase.RUNNING
        runState.backupRun = true
        launcher.accepts = false
        val scheduler = scheduler(backgroundScope)

        scheduler.startNow()
        assertTrue(runState.backupRun)
        launcher.accepts = true
        scheduler.startNow()

        assertEquals(2, launcher.launches)
        assertFalse(runState.backupRun)
    }

    @Test
    fun `a running row left by an ended process waits again and is scheduled`() = runTest {
        queue.add(FakeRow(VIDEO, "f", state = QueueState.DOWNLOADING))

        scheduler(backgroundScope).startNow()

        assertEquals(QueueState.WAITING, queue.row(VIDEO).state)
        assertEquals(1, launcher.launches)
    }

    @Test
    fun `while the app's run is active, a start resets only the user's rows`() = runTest {
        queue.add(FakeRow(VIDEO, "f", state = QueueState.DOWNLOADING))
        val app = VideoId("bbbbbbbbbbb")
        queue.add(FakeRow(app, "g", state = QueueState.DOWNLOADING, byApp = true))
        runState.appRunActive = true

        scheduler(backgroundScope).startNow()

        assertEquals(QueueState.WAITING, queue.row(VIDEO).state)
        assertEquals(QueueState.DOWNLOADING, queue.row(app).state)
        assertEquals(1, launcher.launches)
    }

    /**
     * A tap on "Download now" just after the app's run claimed the row: the write matches nothing,
     * and the start that follows schedules no run, so the app's run goes on with its row (#67).
     */
    @Test
    fun `while the app's run downloads its row and none of the user's waits, none is scheduled`() =
        runTest {
            val app = VideoId("bbbbbbbbbbb")
            queue.add(FakeRow(app, "g", state = QueueState.DOWNLOADING, byApp = true))
            runState.appRunActive = true

            scheduler(backgroundScope).startNow()

            assertEquals(0, launcher.launches)
            assertEquals(RunPhase.IDLE, runState.phase)
            assertEquals(QueueState.DOWNLOADING, queue.row(app).state)
            assertTrue(queue.row(app).byApp)
        }

    @Test
    fun `with no app's run active, a start resets the app's rows too, and schedules none`() =
        runTest {
            val app = VideoId("bbbbbbbbbbb")
            queue.add(FakeRow(app, "g", state = QueueState.DOWNLOADING, byApp = true))

            scheduler(backgroundScope).startNow()

            assertEquals(QueueState.WAITING, queue.row(app).state)
            assertEquals(0, launcher.launches)
        }

    @Test
    fun `a cancel during the start's reset keeps the lock until the reset ends`() = runTest {
        queue.add(FakeRow(VIDEO, "f", state = QueueState.DOWNLOADING))
        val resetting = CompletableDeferred<Unit>()
        val resetEnds = CompletableDeferred<Unit>()
        queue.afterReset = {
            resetting.complete(Unit)
            resetEnds.await()
        }

        withContext(Dispatchers.Default) {
            withTimeout(LOCK_LIMIT) {
                val start = launch { scheduler(this).startNow() }
                try {
                    resetting.await()
                    start.cancel()
                    // A cancelled wait would give the lock back within this time.
                    delay(LOCK_SETTLE)
                    assertTrue(runState.mutex.isLocked)
                } finally {
                    // Always, so a failed check or a timeout fails the test instead of hanging it.
                    resetEnds.complete(Unit)
                }
                start.join()
            }
        }

        assertFalse(runState.mutex.isLocked)
        assertEquals(QueueState.WAITING, queue.row(VIDEO).state)
    }

    @Test
    fun `a refused schedule leaves the row waiting for the next start`() = runTest {
        queue.add(FakeRow(VIDEO, "f"))
        launcher.accepts = false
        val scheduler = scheduler(backgroundScope)

        scheduler.startNow()

        assertEquals(QueueState.WAITING, queue.row(VIDEO).state)
        assertEquals(RunPhase.IDLE, runState.phase)
        launcher.accepts = true
        scheduler.startNow()
        assertEquals(2, launcher.launches)
        assertEquals(RunPhase.SCHEDULED, runState.phase)
    }

    @Test
    fun `a jobless run is replaced only while it runs`() = runTest {
        runState.phase = RunPhase.RUNNING

        assertEquals(Relaunch.REPLACED, scheduler(backgroundScope).replaceJoblessRun())

        assertEquals(1, launcher.launches)
        // So the replaced run's end leaves the phase to the new work.
        assertEquals(RunPhase.SCHEDULED, runState.phase)
    }

    @Test
    fun `a refused replace leaves the run running`() = runTest {
        runState.phase = RunPhase.RUNNING
        launcher.accepts = false

        assertEquals(Relaunch.REFUSED, scheduler(backgroundScope).replaceJoblessRun())

        assertEquals(1, launcher.launches)
        assertEquals(RunPhase.RUNNING, runState.phase)
    }

    @Test
    fun `no replace while no run is running`() = runTest {
        for (phase in listOf(RunPhase.IDLE, RunPhase.SCHEDULED)) {
            runState.phase = phase

            assertEquals(Relaunch.NOT_RUNNING, scheduler(backgroundScope).replaceJoblessRun())

            assertEquals(phase, runState.phase)
        }
        assertEquals(0, launcher.launches)
    }
}

class PausesAfterExitTest {
    @Test
    fun `a stop by the user while a download ran pauses`() {
        assertTrue(pausesAfterExit(LatestExit(stopped = true, atMillis = 2_000), true, 1_000))
    }

    @Test
    fun `a swipe from the recent apps while downloads only waited doesn't pause`() {
        assertFalse(pausesAfterExit(LatestExit(stopped = true, atMillis = 2_000), false, 1_000))
    }

    @Test
    fun `an update at or after the exit doesn't pause`() {
        assertFalse(pausesAfterExit(LatestExit(stopped = true, atMillis = 2_000), true, 2_000))
        assertFalse(pausesAfterExit(LatestExit(stopped = true, atMillis = 2_000), true, 3_000))
    }

    @Test
    fun `a swipe during a backup run with a backup scheduled doesn't pause`() {
        assertFalse(
            pausesAfterExit(
                LatestExit(stopped = true, atMillis = 2_000, foreground = false),
                true,
                1_000,
                backupRanLast = true,
                backupScheduled = true,
            ),
        )
    }

    @Test
    fun `Force stop during a backup run pauses, because it cancelled every backup`() {
        assertTrue(
            pausesAfterExit(
                LatestExit(stopped = true, atMillis = 2_000),
                true,
                1_000,
                backupRanLast = true,
                backupScheduled = false,
            ),
        )
    }

    @Test
    fun `a Stop beside a backup run, while the player's service ran, pauses`() {
        // The player's foreground service made the Task Manager list the app.
        assertTrue(
            pausesAfterExit(
                LatestExit(stopped = true, atMillis = 2_000, foreground = true),
                true,
                1_000,
                backupRanLast = true,
                backupScheduled = true,
            ),
        )
    }

    @Test
    fun `a Stop during a user-initiated run pauses, with its backup scheduled`() {
        assertTrue(
            pausesAfterExit(
                LatestExit(stopped = true, atMillis = 2_000),
                true,
                1_000,
                backupRanLast = false,
                backupScheduled = true,
            ),
        )
    }

    @Test
    fun `a swipe that ended a background process doesn't pause`() {
        assertFalse(
            pausesAfterExit(
                LatestExit(stopped = true, atMillis = 2_000, foreground = false, swiped = true),
                true,
                1_000,
            ),
        )
    }

    @Test
    fun `a swipe that ended a foreground process pauses, as on a maker's phone`() {
        assertTrue(
            pausesAfterExit(
                LatestExit(stopped = true, atMillis = 2_000, foreground = true, swiped = true),
                true,
                1_000,
            ),
        )
    }

    @Test
    fun `Force stop and the Task Manager's Stop, which aren't swipes, still pause`() {
        for (foreground in listOf(true, false)) {
            val exit =
                LatestExit(
                    stopped = true,
                    atMillis = 2_000,
                    foreground = foreground,
                    swiped = false,
                )
            assertTrue(pausesAfterExit(exit, true, 1_000))
            assertTrue(pausesAfterExit(exit, true, 1_000, backupRanLast = true))
            assertTrue(pausesAfterExit(exit, true, 1_000, backupScheduled = true))
        }
    }

    @Test
    fun `a swipe while downloads only waited, or after an update, doesn't pause either`() {
        val swipe = LatestExit(stopped = true, atMillis = 2_000, foreground = false, swiped = true)
        assertFalse(pausesAfterExit(swipe, false, 1_000))
        assertFalse(pausesAfterExit(swipe, true, 2_000))
    }

    @Test
    fun `only the exact description on Android 11 to 13 is a swipe`() {
        for (sdk in 30..33) {
            assertTrue(isSwipe(sdk, "remove task"), "SDK $sdk")
        }
        assertFalse(isSwipe(29, "remove task"))
        assertFalse(isSwipe(34, "remove task"))
        assertFalse(isSwipe(37, "remove task"))
        for (description in
            listOf(
                "stop io.github.dewfallapp due to from pid 4705",
                "fully stop io.github.dewfallapp/0 by user request",
                "Remove task",
                "remove task ",
                "",
                null,
            )) {
            assertFalse(isSwipe(32, description), "$description")
        }
    }

    @Test
    fun `another reason or no record doesn't pause`() {
        assertFalse(pausesAfterExit(LatestExit(stopped = false, atMillis = 2_000), true, 1_000))
        assertFalse(pausesAfterExit(null, true, 1_000))
    }
}
