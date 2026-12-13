package io.github.dewfallapp.core.download

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkInfo
import androidx.work.WorkerParameters
import androidx.work.testing.TestDriver
import io.github.dewfallapp.core.data.subscriptions.CheckOutcome
import java.util.Collections
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.runner.RunWith

/**
 * The overnight work in a test WorkManager: OvernightSchedule, WorkManagerPeriodicEnqueue and
 * WorkManagerTrySchedule enqueue the real requests, and the real OvernightWorker runs with fakes of
 * its steps, so these tests see what WorkManager does with the work's delay, constraints, period,
 * try and relaunch, and with a stop by Android. See ADR 0012 and its notes for #61 and #288, and
 * docs/testing.md#download-engine-tests.
 */
@RunWith(AndroidJUnit4::class)
class OvernightScheduleTest {
    private val lines = Lines()
    private val events: MutableList<String> = Collections.synchronizedList(mutableListOf())
    // Two tries in a row so far, so a try is the third, and a run that resets the count shows it.
    private val tries = MemoryTries(count = 2)
    private val enqueue = RecordingEnqueue(WorkManagerPeriodicEnqueue(testContext))
    private val trySchedule = RecordingTrySchedule(WorkManagerTrySchedule(enqueue, Clock.System))
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val workers = AtomicInteger()
    private val ends = Channel<Unit>(Channel.UNLIMITED)

    // What the next worker's steps do, which a test sets before the run, on the test's thread.
    @Volatile private var checkAnswer = CheckOutcome.FINISHED
    @Volatile private var jobs = RecordingWorkJobs(hasJob = true)
    @Volatile private var downloadsRun: suspend () -> AppRunOutcome = { AppRunOutcome.DONE }

    private val driver: TestDriver = startTestWorkManager { context, name, params ->
        check(name == OvernightWorker::class.java.name) { "Not the overnight work: $name" }
        workers.incrementAndGet()
        val worker =
            OvernightWorker(
                context,
                params,
                AnsweringChecker(events) { checkAnswer },
                RecordingAppDownloads(events) { downloadsRun() },
                MemoryCheckEnded(),
                RecordingCleanup(events),
                Clock.System,
                NextTry(tries, trySchedule),
                OvernightJobWatch(jobs, trySchedule, lines.logger),
                lines.logger,
            )
        EndingWorker(context, params, worker, ends)
    }

    @AfterTest
    fun tearDown() {
        scope.cancel()
        stopTestWorkManager()
    }

    /** Schedules the work as the app's start does, and returns it once WorkManager has it. */
    private fun schedule(): WorkInfo {
        OvernightSchedule(enqueue, scope, lines.logger).schedule()
        assertEquals(ExistingPeriodicWorkPolicy.KEEP to true, enqueue.next())
        return awaitUniqueWork(OVERNIGHT_WORK_NAME)
    }

    /**
     * That work [id] waits and no worker ran, read at once: TestScheduler decides on this thread.
     */
    private fun assertWaits(id: UUID, workersSoFar: Int) {
        assertEquals(WorkInfo.State.ENQUEUED, workNow(id).state)
        assertEquals(workersSoFar, workers.get())
    }

    /**
     * Waits for the end of a period that began after [since]: the work is ENQUEUED again, its next
     * run a whole interval after the run's end. Before the run TestScheduler set it to the run's
     * start, and while it runs WorkManager gives no time.
     */
    private fun awaitNextPeriod(id: UUID, since: Long): WorkInfo =
        awaitWork(id) {
            it.state == WorkInfo.State.ENQUEUED &&
                it.nextScheduleTimeMillis >= since + OVERNIGHT_INTERVAL.inWholeMilliseconds
        }

    /** Waits for the end of a run whose try or relaunch moved the work's next run. */
    private fun awaitMovedRun(id: UUID): WorkInfo =
        awaitWork(id) {
            it.state == WorkInfo.State.ENQUEUED && it.generation == 1
        }

    @Test
    fun theWorkWaitsForItsDelayAndItsConstraintsThenRunsOnceAndWaitsForItsNextPeriod() {
        val work = schedule()

        assertEquals(WorkInfo.State.ENQUEUED, work.state)
        assertEquals(NetworkType.UNMETERED, work.constraints.requiredNetworkType)
        assertTrue(work.constraints.requiresCharging())
        assertEquals(OVERNIGHT_FIRST_DELAY.inWholeMilliseconds, work.initialDelayMillis)
        val period = checkNotNull(work.periodicityInfo)
        assertEquals(OVERNIGHT_INTERVAL.inWholeMilliseconds, period.repeatIntervalMillis)
        // No flex: the work may run at any time once the interval has passed.
        assertEquals(OVERNIGHT_INTERVAL.inWholeMilliseconds, period.flexIntervalMillis)

        driver.setAllConstraintsMet(work.id)
        assertWaits(work.id, workersSoFar = 0)
        val start = System.currentTimeMillis()
        driver.setInitialDelayMet(work.id)
        val after = awaitNextPeriod(work.id, start)

        assertEquals(1, workers.get())
        assertEquals(
            listOf("night", "check", "queue", "cleanup", "delete old", "run"),
            events.toList(),
        )
        assertEquals(0, after.runAttemptCount)
        assertEquals(0, after.generation)
        assertEquals(0, tries.count)
    }

    @Test
    fun aSecondScheduleKeepsTheWorkAsItIs() {
        val first = schedule()
        driver.setInitialDelayMet(first.id)
        assertWaits(first.id, workersSoFar = 0)

        OvernightSchedule(enqueue, scope, lines.logger).schedule()

        assertEquals(ExistingPeriodicWorkPolicy.KEEP to true, enqueue.next())
        val works = workManager.getWorkInfosForUniqueWork(OVERNIGHT_WORK_NAME).get()
        assertEquals(listOf(first.id), works.map { it.id })
        assertEquals(0, works.single().generation)
        assertWaits(first.id, workersSoFar = 0)
    }

    @Test
    fun afterARunTheWorkRunsAgainOnlyOnceItsPeriodHasPassed() {
        val work = schedule()
        driver.setAllConstraintsMet(work.id)
        val firstStart = System.currentTimeMillis()
        driver.setInitialDelayMet(work.id)
        awaitNextPeriod(work.id, firstStart)

        driver.setAllConstraintsMet(work.id)
        assertWaits(work.id, workersSoFar = 1)
        val start = System.currentTimeMillis()
        driver.setPeriodDelayMet(work.id)
        awaitNextPeriod(work.id, start)

        assertEquals(2, workers.get())
        assertEquals(2, events.count { it == "run" })
    }

    @Test
    fun aRunThatAsksForATryMovesTheNextRunAndKeepsTheWork() {
        checkAnswer = CheckOutcome.CANT_REACH_YOUTUBE
        val work = schedule()
        driver.setAllConstraintsMet(work.id)
        val start = System.currentTimeMillis()
        driver.setInitialDelayMet(work.id)

        // Read before any other TestDriver call, which would set the time to now.
        val after = awaitMovedRun(work.id)
        val end = System.currentTimeMillis()

        val wait = tryWait(3)
        assertEquals(listOf(wait), trySchedule.waits.toList())
        assertEquals(ExistingPeriodicWorkPolicy.UPDATE to true, enqueue.next())
        assertEquals(3, tries.count)
        assertBetween(start + wait.ms, end + wait.ms, after.nextScheduleTimeMillis)
        // The UPDATE kept the work, its ID, its interval and its constraints.
        assertEquals(work.id, awaitUniqueWork(OVERNIGHT_WORK_NAME).id)
        assertEquals(work.constraints, after.constraints)
        assertEquals(work.periodicityInfo, after.periodicityInfo)
    }

    @Test
    fun aRunWithNoJobSetsTheRelaunchAndTheWorkWaitsForIt() {
        jobs = RecordingWorkJobs(hasJob = false)
        // The downloads would run until a stop, which a run with no job never gets.
        downloadsRun = { awaitCancellation() }
        val work = schedule()
        driver.setAllConstraintsMet(work.id)
        val start = System.currentTimeMillis()
        driver.setInitialDelayMet(work.id)

        val after = awaitMovedRun(work.id)
        val end = System.currentTimeMillis()

        assertEquals(listOf(RELAUNCH_WAIT), trySchedule.waits.toList())
        assertEquals(ExistingPeriodicWorkPolicy.UPDATE to true, enqueue.next())
        assertBetween(
            start + RELAUNCH_WAIT.ms,
            end + RELAUNCH_WAIT.ms,
            after.nextScheduleTimeMillis,
        )
        assertTrue("run cancelled" in events, "events: $events")
        // The relaunch is no try: the count stays as it was, and nothing wrote it.
        assertEquals(2, tries.count)
        assertEquals(0, tries.writes)
        assertEquals(work.id, awaitUniqueWork(OVERNIGHT_WORK_NAME).id)
    }

    @Test
    fun aStopWhenThePhoneIsUnpluggedSetsNoTryAndTheWorkWaitsToRunAgain() {
        val downloading = CompletableDeferred<Unit>()
        downloadsRun = {
            downloading.complete(Unit)
            awaitCancellation()
        }
        val work = schedule()
        driver.setAllConstraintsMet(work.id)
        driver.setInitialDelayMet(work.id)
        runBlocking { withTimeout(WORK_TIMEOUT) { downloading.await() } }

        driver.stopRunningWorkWithReason(work.id, WorkInfo.STOP_REASON_CONSTRAINT_CHARGING)

        val after = awaitWork(work.id) { it.state == WorkInfo.State.ENQUEUED }
        // WorkManager sets the work ENQUEUED as it cancels the run, so wait for the run's end.
        runBlocking { withTimeout(WORK_TIMEOUT) { ends.receive() } }
        assertTrue("run cancelled" in events, "events: $events")
        assertTrue(trySchedule.waits.isEmpty(), "waits: ${trySchedule.waits}")
        assertEquals(2, tries.count)
        assertEquals(0, tries.writes)
        assertEquals(0, after.generation)
        assertEquals(work.id, awaitUniqueWork(OVERNIGHT_WORK_NAME).id)
    }
}

/**
 * Runs [worker]'s `doWork` as its own, and sends to [ends] once it has ended, even by a cancel.
 * WorkManager sets a stopped work ENQUEUED as soon as it cancels the run, before the run's code has
 * ended, so a test that checks what the run left waits for this. It has the worker's own
 * parameters, so the worker sees its own work ID.
 */
private class EndingWorker(
    context: Context,
    params: WorkerParameters,
    private val worker: CoroutineWorker,
    private val ends: Channel<Unit>,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result =
        try {
            worker.doWork()
        } finally {
            ends.trySend(Unit)
        }
}

/** The real PeriodicEnqueue, which hands each call's policy and result to the test. */
private class RecordingEnqueue(private val real: PeriodicEnqueue) : PeriodicEnqueue {
    private val results = Channel<Pair<ExistingPeriodicWorkPolicy, Boolean>>(Channel.UNLIMITED)

    override suspend fun enqueue(
        name: String,
        policy: ExistingPeriodicWorkPolicy,
        request: PeriodicWorkRequest,
    ): Boolean = real.enqueue(name, policy, request).also { results.send(policy to it) }

    /** The next call's policy and result, once the call ended. */
    fun next(): Pair<ExistingPeriodicWorkPolicy, Boolean> = runBlocking {
        withTimeout(WORK_TIMEOUT) { results.receive() }
    }
}

/** The real TrySchedule, which records each wait it was asked for. */
private class RecordingTrySchedule(private val real: TrySchedule) : TrySchedule {
    val waits: MutableList<Duration> = Collections.synchronizedList(mutableListOf())

    override suspend fun set(wait: Duration): Boolean {
        waits += wait
        return real.set(wait)
    }
}

private val Duration.ms: Long
    get() = inWholeMilliseconds
