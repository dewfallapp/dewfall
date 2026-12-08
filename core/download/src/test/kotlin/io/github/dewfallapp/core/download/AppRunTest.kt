package io.github.dewfallapp.core.download

import io.github.dewfallapp.core.data.download.DownloadFileKind
import io.github.dewfallapp.core.data.download.QueueState
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.DownloadFailure
import io.github.dewfallapp.core.model.MediaRequestRefused
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.core.model.YouTubeError
import io.github.dewfallapp.core.model.YouTubeResult
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/** How long a test of the run lock waits in real time before it fails. */
private val LIMIT = 10.seconds

/** How long a test waits for a lock that it expects to stay held. */
private val SETTLE = 200.milliseconds

private val THIRD = VideoId("ccccccccccc")

/**
 * The app's own run of the queue: what it claims, how it yields to the user's runs, and how it
 * ends. See the background-sync spec.
 */
internal class AppRunTest : RunnerFixture() {
    private fun appRow(id: VideoId, published: Long? = null) =
        queue.add(FakeRow(id, id.value + "-folder", byApp = true, published = published))

    /** The video's media holds its first range until [release] counts down, after [writing]. */
    private fun holdFirstRange(writing: CompletableDeferred<Unit>, release: CountDownLatch) =
        FakeMedia(video) { n, _ ->
            if (n == 1) {
                writing.complete(Unit)
                // Bounded, so a request that is never cancelled can't block forever.
                if (!release.await(LIMIT.inWholeSeconds, TimeUnit.SECONDS)) {
                    throw IOException("Never released")
                }
            }
            null
        }

    @Test
    fun `it downloads only the app's rows, newest first, and writes no run record`() = runTest {
        appRow(FIRST, published = 100)
        appRow(SECOND, published = 300)
        appRow(THIRD, published = null)
        waiting(VideoId("ddddddddddd"))
        val order = mutableListOf<VideoId>()
        queue.afterClaim = {
            order += queue.all().single { it.state == QueueState.DOWNLOADING }.videoId
        }

        assertEquals(AppRunOutcome.DONE, runner().runForApp())

        assertEquals(listOf(SECOND, FIRST, THIRD), order)
        assertEquals(QueueState.WAITING, queue.row(VideoId("ddddddddddd")).state)
        assertFalse(record.active)
        assertFalse(runState.appRunActive)
        assertTrue("App downloads run started" in lines)
        assertTrue("App downloads run ended done=true yielded=false" in lines)
    }

    @Test
    fun `a run of the user's never claims the app's rows`() = runTest {
        appRow(FIRST)

        assertEquals(RunOutcome.DONE, run())

        assertEquals(QueueState.WAITING, queue.row(FIRST).state)
    }

    @Test
    fun `a user's run that comes during the app's download goes first`() = runTest {
        appRow(FIRST)
        waiting(SECOND)
        val writing = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        routed = media(1, video = holdFirstRange(writing, release))
        var appRowAtUsersClaim: FakeRow? = null
        queue.afterClaim = {
            if (queue.row(SECOND).state == QueueState.DOWNLOADING) {
                appRowAtUsersClaim = queue.row(FIRST)
            }
        }

        try {
            withContext(Dispatchers.Default) {
                withTimeout(LIMIT) {
                    val app = async { runner().runForApp() }
                    writing.await()
                    // The app's attempt holds its first range when the user's run asks for the
                    // lock.
                    val user = async { runner().run {} }
                    runState.userRunsWaiting.first { it == 0 }
                    assertEquals(RunOutcome.DONE, user.await())
                    // The app's download waited with its bytes while the user's ran.
                    assertEquals(QueueState.DOWNLOADED, queue.row(SECOND).state)
                    release.countDown()
                    assertEquals(AppRunOutcome.DONE, app.await())
                }
            }
        } finally {
            release.countDown()
        }

        // When the user's run claimed its download, the app's waited again, with its bytes.
        val waited = checkNotNull(appRowAtUsersClaim)
        assertEquals(QueueState.WAITING, waited.state)
        assertTrue(waited.downloadedBytes > 0)
        assertEquals(QueueState.DOWNLOADED, queue.row(FIRST).state)
        assertTrue("App downloads run ended done=false yielded=true" in lines)
    }

    @Test
    fun `the app's run waits while a user's run holds the lock`() = runTest {
        waiting(FIRST)
        appRow(SECOND)
        val writing = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        routed = media(1, video = holdFirstRange(writing, release))

        try {
            withContext(Dispatchers.Default) {
                withTimeout(LIMIT) {
                    val user = launch { runner().run {} }
                    writing.await()
                    val app = async { runner().runForApp() }
                    delay(200)
                    assertEquals(QueueState.WAITING, queue.row(SECOND).state)
                    release.countDown()
                    user.join()
                    assertEquals(AppRunOutcome.DONE, app.await())
                }
            }
        } finally {
            release.countDown()
        }

        assertEquals(QueueState.DOWNLOADED, queue.row(FIRST).state)
        assertEquals(QueueState.DOWNLOADED, queue.row(SECOND).state)
    }

    @Test
    fun `a download that YouTube blocks ends the app's run for the night`() = runTest {
        appRow(FIRST, published = 2)
        appRow(SECOND, published = 1)
        routed =
            media(
                1,
                video = FakeMedia(video) { n, chain -> if (n == 1) status(chain, 404) else null },
            )

        assertEquals(AppRunOutcome.YOUTUBE, runner().runForApp())

        assertEquals(QueueState.WAITING, queue.row(FIRST).state)
        assertEquals(1, queue.row(FIRST).youtubeTries)
        assertEquals(QueueState.WAITING, queue.row(SECOND).state)
    }

    @Test
    fun `a blocked or broken links call or a refused media request ends the night`() = runTest {
        val blocks =
            listOf<() -> Unit>(
                { linkAnswers += YouTubeResult.Failure(YouTubeError.BLOCKED) },
                { linkAnswers += YouTubeResult.Failure(YouTubeError.BROKEN) },
                {
                    routed =
                        media(
                            1,
                            video =
                                FakeMedia(video) { _, _ ->
                                    throw MediaRequestRefused(
                                        MediaRequestRefused.Reason.HOST_NOT_ALLOWED,
                                    )
                                },
                        )
                },
            )
        for ((index, block) in blocks.withIndex()) {
            val id = VideoId("blocked000$index")
            appRow(id, published = 10L + index)
            block()

            assertEquals(AppRunOutcome.YOUTUBE, runner().runForApp(), "block $index")

            assertEquals(QueueState.WAITING, queue.row(id).state, "block $index")
            assertEquals(1, queue.row(id).youtubeTries, "block $index")
            queue.remove(id)
            routed = media(1)
        }
    }

    @Test
    fun `a third YouTube block fails the download, and the app's run goes on`() = runTest {
        queue.add(
            FakeRow(FIRST, FIRST.value + "-folder", byApp = true, youtubeTries = 2, published = 2),
        )
        appRow(SECOND, published = 1)
        linkAnswers += YouTubeResult.Failure(YouTubeError.BLOCKED)

        assertEquals(AppRunOutcome.DONE, runner().runForApp())

        assertEquals(DownloadFailure.YOUTUBE, queue.row(FIRST).failure)
        assertEquals(QueueState.DOWNLOADED, queue.row(SECOND).state)
    }

    @Test
    fun `a download that waits for the network ends the app's run, waiting`() = runTest {
        appRow(FIRST, published = 2)
        appRow(SECOND, published = 1)
        linkAnswers += YouTubeResult.Failure(YouTubeError.NETWORK)

        assertEquals(AppRunOutcome.WAITING, runner().runForApp())

        assertEquals(QueueState.WAITING, queue.row(FIRST).state)
        assertEquals(0, queue.row(FIRST).youtubeTries)
        assertEquals(QueueState.WAITING, queue.row(SECOND).state)
    }

    @Test
    fun `a download that fails on the phone ends the app's run, waiting`() = runTest {
        appRow(FIRST, published = 2)
        queue.failNextFormats = true

        assertEquals(AppRunOutcome.WAITING, runner().runForApp())

        assertEquals(QueueState.WAITING, queue.row(FIRST).state)
    }

    @Test
    fun `no room on the phone ends the app's run for the night`() = runTest {
        appRow(FIRST, published = 2)
        appRow(SECOND, published = 1)
        free = 1_000

        assertEquals(AppRunOutcome.NO_ROOM, runner().runForApp())

        assertEquals(DownloadFailure.NO_SPACE, queue.row(FIRST).failure)
        assertEquals(QueueState.WAITING, queue.row(SECOND).state)
    }

    @Test
    fun `before each claim it removes its waiting rows that left the inbox`() = runTest {
        appRow(FIRST, published = 2)
        appRow(SECOND, published = 1)
        queue.leftInbox += SECOND
        val stale = files.part(SECOND.value + "-folder", DownloadFileKind.VIDEO)
        stale.parentFile?.mkdirs()
        stale.writeBytes(ByteArray(10))

        assertEquals(AppRunOutcome.DONE, runner().runForApp())

        assertEquals(QueueState.DOWNLOADED, queue.row(FIRST).state)
        assertTrue(queue.all().none { it.videoId == SECOND })
        assertFalse(stale.exists())
        assertTrue("App downloads removed removed=1" in lines)
    }

    @Test
    fun `a cancel puts the app's download back, with no pause`() = runTest {
        appRow(FIRST)
        val writing = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        routed = media(1, video = holdFirstRange(writing, release))

        try {
            withContext(Dispatchers.Default) {
                withTimeout(LIMIT) {
                    val app = launch { runner().runForApp() }
                    writing.await()
                    app.cancel()
                    release.countDown()
                    app.join()
                }
            }
        } finally {
            release.countDown()
        }

        assertEquals(QueueState.WAITING, queue.row(FIRST).state)
        assertEquals(0, queue.pauses)
        assertFalse(record.active)
        assertFalse(runState.appRunActive)
        assertTrue("App downloads run ended done=false yielded=false" in lines)
    }

    @Test
    fun `a cancel during the reset keeps the run lock until the reset ends`() = runTest {
        appRow(FIRST)
        val resetting = CompletableDeferred<Unit>()
        val resetEnds = CompletableDeferred<Unit>()
        queue.afterReset = {
            resetting.complete(Unit)
            resetEnds.await()
        }

        withContext(Dispatchers.Default) {
            withTimeout(LIMIT) {
                val app = launch { runner().runForApp() }
                try {
                    resetting.await()
                    app.cancel()
                    // A cancelled wait would give the lock back within this time.
                    delay(SETTLE)
                    assertTrue(runState.runLock.isLocked)
                } finally {
                    // Always, so a failed check or a timeout fails the test instead of hanging it.
                    resetEnds.complete(Unit)
                }
                app.join()
            }
        }

        assertFalse(runState.runLock.isLocked)
        assertFalse(runState.appRunActive)
        assertEquals(QueueState.WAITING, queue.row(FIRST).state)
    }

    @Test
    fun `a user's run stopped by Android while it waits for the lock leaves at once`() = runTest {
        waiting(FIRST)
        runState.runLock.lock()
        runState.phase = RunPhase.SCHEDULED
        try {
            withContext(Dispatchers.Default) {
                withTimeout(LIMIT) {
                    val user = launch { runner().run(stoppedByUser = { false }) {} }
                    runState.userRunsWaiting.first { it == 1 }
                    user.cancel()
                    user.join()
                }
            }
        } finally {
            runState.runLock.unlock()
        }

        assertEquals(RunPhase.IDLE, runState.phase)
        assertEquals(0, runState.userRunsWaiting.value)
        assertEquals(QueueState.WAITING, queue.row(FIRST).state)
    }

    @Test
    fun `a user's stop while it waits for the lock keeps its count until it pauses`() = runTest {
        waiting(FIRST)
        runState.runLock.lock()
        runState.phase = RunPhase.SCHEDULED
        withContext(Dispatchers.Default) {
            withTimeout(LIMIT) {
                val user = launch { runner().run(stoppedByUser = { true }) {} }
                // The lock goes back however the checks end, so a failure or the timeout can't
                // leave the user's run waiting for it in its NonCancellable pause.
                try {
                    runState.userRunsWaiting.first { it == 1 }
                    user.cancel()
                    delay(200)
                    // It waits for the lock to pause, and the app's run would yield to it.
                    assertEquals(1, runState.userRunsWaiting.value)
                    assertEquals(RunPhase.SCHEDULED, runState.phase)
                } finally {
                    runState.runLock.unlock()
                }
                user.join()
            }
        }

        assertEquals(QueueState.PAUSED, queue.row(FIRST).state)
        assertEquals(0, runState.userRunsWaiting.value)
        assertEquals(RunPhase.IDLE, runState.phase)
    }

    @Test
    fun `a start during the app's run never resets its running row`() = runTest {
        appRow(FIRST)
        val scheduler =
            QueueScheduler(
                queue,
                runState,
                CountingLauncher(),
                NoBackups,
                StopCheck {},
                backgroundScope,
                Logger.Silent,
            )
        var afterClaim: QueueState? = null
        queue.afterClaim = {
            // The app's run is active from before its first claim.
            scheduler.startNow()
            afterClaim = queue.row(FIRST).state
        }

        assertEquals(AppRunOutcome.DONE, runner().runForApp())

        assertEquals(QueueState.DOWNLOADING, afterClaim)
        assertFalse(runState.appRunActive)
        assertEquals(QueueState.DOWNLOADED, queue.row(FIRST).state)
    }

    @Test
    fun `a tap during the app's run schedules the user's own run, never only marks the ask`() =
        runTest {
            appRow(FIRST)
            val launcher = CountingLauncher()
            val scheduler =
                QueueScheduler(
                    queue,
                    runState,
                    launcher,
                    NoBackups,
                    StopCheck {},
                    backgroundScope,
                    Logger.Silent,
                )
            queue.afterClaim = {
                // The user taps a download while the app's run downloads its own.
                if (queue.all().none { !it.byApp }) {
                    waiting(SECOND)
                    scheduler.startNow()
                }
            }

            assertEquals(AppRunOutcome.DONE, runner().runForApp())

            // The app's run leaves the phase to the user's runs, so the tap scheduled a run of its
            // own, whatever the app's run ends with, and its row waits for that run.
            assertEquals(1, launcher.launches)
            assertEquals(RunPhase.SCHEDULED, runState.phase)
            assertFalse(runState.askedDuringRun)
            assertEquals(QueueState.WAITING, queue.row(SECOND).state)
        }
}
