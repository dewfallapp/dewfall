package io.github.dewfallapp.core.download

import android.os.Build
import io.github.dewfallapp.core.logging.LogLevel
import io.github.dewfallapp.core.logging.LogWriter
import io.github.dewfallapp.core.logging.Logger
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private val WORK = UUID.fromString("00000000-0000-0000-0000-000000000001")
private val OTHER_WORK = UUID.fromString("00000000-0000-0000-0000-000000000002")

private const val API_32 = 32

/** Answers each check from [answers] in turn, then with [then], and counts the checks. */
private class ScriptedJobs(vararg answers: Boolean, var then: Boolean = true) : WorkJobs {
    private val left = answers.toMutableList()
    var checks = 0

    /** Thrown by every check when set. */
    var failure: Exception? = null

    override fun hasJob(workId: UUID): Boolean {
        checks++
        failure?.let { throw it }
        return if (left.isEmpty()) then else left.removeAt(0)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class JoblessWorkCheckTest {
    private val runState = DownloadRunState().apply { phase = RunPhase.RUNNING }
    private val launcher = CountingLauncher()
    private val lines = mutableListOf<String>()
    private val logger = Logger(LogWriter { _, _, text -> lines += text }, LogLevel.DEBUG)

    private fun check(jobs: WorkJobs, scope: CoroutineScope) =
        JoblessWorkCheck(
            jobs,
            QueueScheduler(
                FakeQueue(),
                runState,
                launcher,
                FakeBackups(),
                StopCheck {},
                scope,
                logger,
            ),
            logger,
        )

    private fun TestScope.watchFully(check: JoblessWorkCheck, sdk: Int = API_32) {
        // In the test's own scope, which advanceUntilIdle runs to the end, unlike backgroundScope.
        launch { check.watch(WORK, sdk) }
        advanceUntilIdle()
    }

    @Test
    fun `a job's extra names its own work only`() {
        assertTrue(namesWork(FIRST_WORK_JOB_ID, WORK.toString(), WORK))
        assertFalse(namesWork(FIRST_WORK_JOB_ID, OTHER_WORK.toString(), WORK))
    }

    @Test
    fun `the app's own jobs never count as the work's`() {
        for (id in listOf(QUEUE_JOB_ID, FIRST_BACKUP_JOB_ID, SECOND_BACKUP_JOB_ID, NUDGE_JOB_ID)) {
            assertFalse(namesWork(id, null, WORK))
        }
    }

    @Test
    fun `a job without the extra counts only in WorkManager's range`() {
        assertTrue(namesWork(FIRST_WORK_JOB_ID, null, WORK))
        assertTrue(namesWork(LAST_WORK_JOB_ID, null, WORK))
        assertFalse(namesWork(FIRST_WORK_JOB_ID - 1, null, WORK))
        assertFalse(namesWork(LAST_WORK_JOB_ID + 1, null, WORK))
        assertFalse(namesWork(QUEUE_JOB_ID, null, WORK))
    }

    @Test
    fun `it watches on Android 10 to 13 only`() {
        assertTrue(watchesJobs(Build.VERSION_CODES.Q))
        assertTrue(watchesJobs(Build.VERSION_CODES.TIRAMISU))
        assertFalse(watchesJobs(Build.VERSION_CODES.UPSIDE_DOWN_CAKE))
    }

    @Test
    fun `a run with its job all along is never replaced`() = runTest {
        val jobs = ScriptedJobs()

        watchFully(check(jobs, backgroundScope))

        assertEquals((JOB_WATCH_FOR / JOB_CHECK_EVERY).toInt(), jobs.checks)
        assertEquals(0, launcher.launches)
        assertEquals(RunPhase.RUNNING, runState.phase)
    }

    @Test
    fun `one miss is never enough`() = runTest {
        watchFully(check(ScriptedJobs(false, true, false, true), backgroundScope))

        assertEquals(0, launcher.launches)
    }

    @Test
    fun `two misses in a row replace the run once and end the watch`() = runTest {
        val jobs = ScriptedJobs(true, false, false, then = false)

        watchFully(check(jobs, backgroundScope))

        assertEquals(1, launcher.launches)
        assertEquals(3, jobs.checks)
        assertEquals(RunPhase.SCHEDULED, runState.phase)
        assertTrue(
            lines.any { "Download work had no job, scheduled again" in it },
            lines.toString(),
        )
    }

    @Test
    fun `the replace comes about 10 seconds into the run`() = runTest {
        backgroundScope.launch {
            check(ScriptedJobs(then = false), backgroundScope).watch(WORK, API_32)
        }

        advanceTimeBy(JOB_CHECK_EVERY * JOB_MISSES)
        runCurrent()

        assertEquals(1, launcher.launches)
    }

    @Test
    fun `a second watch in the process never replaces again`() = runTest {
        val check = check(ScriptedJobs(then = false), backgroundScope)
        watchFully(check)
        runState.phase = RunPhase.RUNNING

        watchFully(check)

        assertEquals(1, launcher.launches)
    }

    @Test
    fun `a refused replace logs once and ends every watch in the process`() = runTest {
        launcher.accepts = false
        val jobs = ScriptedJobs(then = false)
        val check = check(jobs, backgroundScope)

        watchFully(check)
        val checks = jobs.checks
        watchFully(check)

        assertEquals(1, launcher.launches)
        assertEquals(RunPhase.RUNNING, runState.phase)
        assertEquals(JOB_MISSES, checks)
        assertEquals(checks, jobs.checks)
        assertEquals(1, lines.count { "Download work had no job, not scheduled" in it })
    }

    @Test
    fun `a launch that throws counts as refused`() = runTest {
        val throwing = RunLauncher { error("enqueue failed") }
        val check =
            JoblessWorkCheck(
                ScriptedJobs(then = false),
                QueueScheduler(
                    FakeQueue(),
                    runState,
                    throwing,
                    FakeBackups(),
                    StopCheck {},
                    backgroundScope,
                    logger,
                ),
                logger,
            )

        watchFully(check)

        assertEquals(RunPhase.RUNNING, runState.phase)
        assertTrue(lines.any { "Download run not scheduled again" in it }, lines.toString())
        assertTrue(lines.any { "Download work had no job, not scheduled" in it }, lines.toString())
    }

    @Test
    fun `while no run is running, it keeps watching and replaces once one is`() = runTest {
        runState.phase = RunPhase.IDLE
        backgroundScope.launch {
            check(ScriptedJobs(then = false), backgroundScope).watch(WORK, API_32)
        }
        advanceTimeBy(JOB_CHECK_EVERY * (JOB_MISSES + 1))
        runCurrent()
        assertEquals(0, launcher.launches)
        assertEquals(RunPhase.IDLE, runState.phase)

        runState.phase = RunPhase.RUNNING
        advanceTimeBy(JOB_CHECK_EVERY)
        runCurrent()

        assertEquals(1, launcher.launches)
        assertEquals(RunPhase.SCHEDULED, runState.phase)
    }

    @Test
    fun `a scheduled phase is left alone`() = runTest {
        runState.phase = RunPhase.SCHEDULED

        watchFully(check(ScriptedJobs(then = false), backgroundScope))

        assertEquals(0, launcher.launches)
        assertEquals(RunPhase.SCHEDULED, runState.phase)
    }

    @Test
    fun `the watch ends after the run's first minute`() = runTest {
        val checks = (JOB_WATCH_FOR / JOB_CHECK_EVERY).toInt()
        val jobs = ScriptedJobs(*BooleanArray(checks - 1) { true }, then = false)

        watchFully(check(jobs, backgroundScope))

        assertEquals(checks, jobs.checks)
        assertEquals(0, launcher.launches)
    }

    @Test
    fun `a watch whose run ended checks no more`() = runTest {
        val jobs = ScriptedJobs(then = false)
        val watch = backgroundScope.launch { check(jobs, backgroundScope).watch(WORK, API_32) }
        advanceTimeBy(JOB_CHECK_EVERY)
        runCurrent()

        watch.cancel()
        advanceUntilIdle()

        assertEquals(1, jobs.checks)
        assertEquals(0, launcher.launches)
    }

    @Test
    fun `a check that throws counts as a job and logs once`() = runTest {
        val jobs = ScriptedJobs().apply { failure = IllegalStateException("binder") }

        watchFully(check(jobs, backgroundScope))

        assertEquals(0, launcher.launches)
        assertEquals(1, lines.count { "Download job check failed" in it })
    }

    @Test
    fun `it doesn't watch from Android 14 on`() = runTest {
        val jobs = ScriptedJobs(then = false)

        watchFully(check(jobs, backgroundScope), Build.VERSION_CODES.UPSIDE_DOWN_CAKE)

        assertEquals(0, jobs.checks)
        assertEquals(0, launcher.launches)
    }

    @Test
    fun `it watches at both ends of its versions`() = runTest {
        for (sdk in listOf(Build.VERSION_CODES.Q, Build.VERSION_CODES.TIRAMISU)) {
            runState.phase = RunPhase.RUNNING

            watchFully(check(ScriptedJobs(then = false), backgroundScope), sdk)
        }

        assertEquals(2, launcher.launches)
    }
}
