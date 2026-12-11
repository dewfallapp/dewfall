package io.github.dewfallapp.core.download

import androidx.work.ListenableWorker
import io.github.dewfallapp.core.logging.LogLevel
import io.github.dewfallapp.core.logging.LogWriter
import io.github.dewfallapp.core.logging.Logger
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

private val WORK = UUID.fromString("00000000-0000-0000-0000-000000000003")

/** Answers each check from [answers] in turn, then with [then], and counts the checks. */
private class Jobs(vararg answers: Boolean, private val then: Boolean = true) : WorkJobs {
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

/** A schedule that records each wait, takes [takes], and answers [sets] or throws [failure]. */
private class Relaunches(
    private val sets: Boolean = true,
    private val failure: Exception? = null,
    private val takes: Duration = Duration.ZERO,
) : TrySchedule {
    val waits = mutableListOf<Duration>()

    override suspend fun set(wait: Duration): Boolean {
        waits += wait
        delay(takes)
        failure?.let { throw it }
        return sets
    }
}

/** Steps that record their start, their cancel and their end, and run for [length]. */
private class Steps(private val length: Duration = 10.minutes) {
    val events = mutableListOf<String>()

    suspend fun run(): ListenableWorker.Result {
        events += "start"
        try {
            delay(length)
        } catch (e: CancellationException) {
            events += "cancelled"
            throw e
        }
        events += "end"
        return ListenableWorker.Result.retry()
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class OvernightJobWatchTest {
    private val lines = mutableListOf<String>()
    // Only each line's first line: a warning with an error adds its stack after it.
    private val logger =
        Logger(LogWriter { _, _, text -> lines += text.lineSequence().first() }, LogLevel.DEBUG)

    private fun watch(jobs: WorkJobs, relaunches: TrySchedule = Relaunches()) =
        OvernightJobWatch(jobs, relaunches, logger)

    @Test
    fun `a run with its job at every check goes on and keeps its result`() = runTest {
        val jobs = Jobs()
        val relaunches = Relaunches()
        val steps = Steps()

        val result = runWatched(WORK, watch(jobs, relaunches)) { steps.run() }

        assertEquals(ListenableWorker.Result.retry(), result)
        assertEquals(listOf("start", "end"), steps.events)
        assertEquals(emptyList(), relaunches.waits)
        // Every 2 seconds for 60 seconds, then no more.
        assertEquals(30, jobs.checks)
        assertEquals(emptyList(), lines)
    }

    @Test
    fun `two misses in a row set a 15-minute relaunch and end the run with success`() = runTest {
        val relaunches = Relaunches()
        val steps = Steps()

        val result = runWatched(WORK, watch(Jobs(then = false), relaunches)) { steps.run() }

        assertEquals(ListenableWorker.Result.success(), result)
        assertEquals(listOf("start", "cancelled"), steps.events)
        assertEquals(listOf(15.minutes), relaunches.waits)
        // Two checks, 2 seconds apart.
        assertEquals(4_000, currentTime)
        assertEquals(listOf("Overnight work had no job, relaunch set minutes=15"), lines)
    }

    @Test
    fun `a miss then a job doesn't act`() = runTest {
        val relaunches = Relaunches()
        val steps = Steps()

        runWatched(WORK, watch(Jobs(false, true, false, true), relaunches)) { steps.run() }

        assertEquals(listOf("start", "end"), steps.events)
        assertEquals(emptyList(), relaunches.waits)
    }

    @Test
    fun `misses after the window don't act`() = runTest {
        val jobs = Jobs(*BooleanArray(29) { true }, then = false)
        val relaunches = Relaunches()
        val steps = Steps()

        runWatched(WORK, watch(jobs, relaunches)) { steps.run() }

        // One miss at 60 seconds, the window's last check, and nothing after it.
        assertEquals(30, jobs.checks)
        assertEquals(listOf("start", "end"), steps.events)
        assertEquals(emptyList(), relaunches.waits)
    }

    @Test
    fun `the window and the interval are the caller's`() = runTest {
        val jobs = Jobs()

        runWatched(WORK, watch(jobs), window = 10.seconds, every = 5.seconds) { Steps().run() }

        assertEquals(2, jobs.checks)
    }

    @Test
    fun `a check that throws counts as a job, and logs once`() = runTest {
        val jobs = Jobs().apply { failure = IllegalStateException("binder") }
        val relaunches = Relaunches()
        val steps = Steps()

        runWatched(WORK, watch(jobs, relaunches)) { steps.run() }

        assertEquals(listOf("start", "end"), steps.events)
        assertEquals(emptyList(), relaunches.waits)
        assertEquals(listOf("Overnight job check failed"), lines)
    }

    @Test
    fun `a relaunch that isn't set lets the run go on to its end`() = runTest {
        val relaunches = Relaunches(sets = false)
        val steps = Steps()

        val result = runWatched(WORK, watch(Jobs(then = false), relaunches)) { steps.run() }

        assertEquals(ListenableWorker.Result.retry(), result)
        assertEquals(listOf("start", "end"), steps.events)
        assertEquals(listOf(15.minutes), relaunches.waits)
        assertEquals(listOf("Overnight work had no job, relaunch not set"), lines)
    }

    @Test
    fun `a relaunch that throws lets the run go on to its end`() = runTest {
        val relaunches = Relaunches(failure = IllegalStateException("database"))
        val steps = Steps()

        val result = runWatched(WORK, watch(Jobs(then = false), relaunches)) { steps.run() }

        assertEquals(ListenableWorker.Result.retry(), result)
        assertEquals(listOf("start", "end"), steps.events)
        assertEquals(listOf("Overnight work had no job, relaunch not set"), lines)
    }

    @Test
    fun `the watch acts once per process`() = runTest {
        val relaunches = Relaunches()
        val watch = watch(Jobs(then = false), relaunches)
        runWatched(WORK, watch) { Steps().run() }
        val later = Steps()

        val result = runWatched(WORK, watch) { later.run() }

        assertEquals(ListenableWorker.Result.retry(), result)
        assertEquals(listOf("start", "end"), later.events)
        assertEquals(listOf(15.minutes), relaunches.waits)
    }

    @Test
    fun `a relaunch that wasn't set uses up the process's turn too`() = runTest {
        val relaunches = Relaunches(sets = false)
        val watch = watch(Jobs(then = false), relaunches)
        runWatched(WORK, watch) { Steps().run() }

        runWatched(WORK, watch) { Steps().run() }

        assertEquals(listOf(15.minutes), relaunches.waits)
    }

    @Test
    fun `a stop of the worker is thrown on and sets nothing`() = runTest {
        val relaunches = Relaunches()
        val steps = Steps()
        val worker = async {
            runWatched(WORK, watch(Jobs(then = false), relaunches)) { steps.run() }
        }
        // One miss, at 2 seconds.
        advanceTimeBy(3.seconds)

        worker.cancel()

        assertFailsWith<CancellationException> { worker.await() }
        assertEquals(listOf("start", "cancelled"), steps.events)
        assertEquals(emptyList(), relaunches.waits)
    }

    @Test
    fun `steps that end before two misses end the watch`() = runTest {
        val jobs = Jobs(then = false)
        val relaunches = Relaunches()
        val steps = Steps(length = 3.seconds)

        val result = runWatched(WORK, watch(jobs, relaunches)) { steps.run() }

        assertEquals(ListenableWorker.Result.retry(), result)
        assertEquals(1, jobs.checks)
        assertEquals(emptyList(), relaunches.waits)
        assertEquals(3_000, currentTime)
    }

    @Test
    fun `steps that cancel themselves without a relaunch are thrown on`() = runTest {
        val outcome = runCatching {
            runWatched(WORK, watch(Jobs())) { throw CancellationException("own") }
        }

        assertTrue(outcome.exceptionOrNull() is CancellationException)
    }

    @Test
    fun `a run that waits keeps waiting until the relaunch ends it`() = runTest {
        var ended = false
        val worker = async {
            runWatched(WORK, watch(Jobs(then = false))) {
                try {
                    awaitCancellation()
                } finally {
                    ended = true
                }
            }
        }
        runCurrent()
        assertFalse(ended)

        advanceTimeBy(5.seconds)

        assertTrue(ended)
        assertEquals(ListenableWorker.Result.success(), worker.await())
    }

    @Test
    fun `a run that settles first keeps its end, and leaves the watch its turn`() = runTest {
        val relaunches = Relaunches()
        val watch = watch(Jobs(then = false), relaunches)
        var settles: Boolean? = null

        val result =
            runWatched(WORK, watch) { end ->
                // The settlement starts at 3 seconds and still runs at the second miss, at 4.
                withContext(NonCancellable) {
                    delay(3.seconds)
                    settles = end.settle()
                    delay(5.seconds)
                }
                ListenableWorker.Result.retry()
            }

        assertEquals(true, settles)
        assertEquals(ListenableWorker.Result.retry(), result)
        assertEquals(emptyList(), relaunches.waits)
        assertEquals(emptyList(), lines)
        runWatched(WORK, watch) { Steps().run() }
        assertEquals(listOf(15.minutes), relaunches.waits)
    }

    @Test
    fun `a relaunch set first leaves the run nothing to settle`() = runTest {
        val relaunches = Relaunches()
        var settles: Boolean? = null

        val result =
            runWatched(WORK, watch(Jobs(then = false), relaunches)) { end ->
                withContext(NonCancellable) {
                    delay(5.seconds)
                    settles = end.settle()
                }
                ListenableWorker.Result.retry()
            }

        assertEquals(false, settles)
        assertEquals(ListenableWorker.Result.success(), result)
        assertEquals(listOf(15.minutes), relaunches.waits)
    }

    @Test
    fun `a settlement that comes while the relaunch is set waits for it, and settles nothing`() =
        runTest {
            // The relaunch starts at 4 seconds and is set at 7.
            val relaunches = Relaunches(takes = 3.seconds)
            var settles: Boolean? = null
            var answeredAt = 0L

            val result =
                runWatched(WORK, watch(Jobs(then = false), relaunches)) { end ->
                    withContext(NonCancellable) {
                        delay(5.seconds)
                        settles = end.settle()
                        answeredAt = currentTime
                    }
                    ListenableWorker.Result.retry()
                }

            assertEquals(false, settles)
            assertEquals(7_000, answeredAt)
            assertEquals(ListenableWorker.Result.success(), result)
            assertEquals(listOf(15.minutes), relaunches.waits)
        }

    @Test
    fun `a relaunch that isn't set leaves the settlement to the run`() = runTest {
        var settles: Boolean? = null

        runWatched(WORK, watch(Jobs(then = false), Relaunches(sets = false))) { end ->
            withContext(NonCancellable) {
                delay(5.seconds)
                settles = end.settle()
            }
            ListenableWorker.Result.retry()
        }

        assertEquals(true, settles)
    }
}
