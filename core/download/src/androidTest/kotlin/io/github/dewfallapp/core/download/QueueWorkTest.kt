package io.github.dewfallapp.core.download

import android.content.Context
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Looper
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkerParameters
import com.google.common.util.concurrent.ListenableFuture
import java.util.Collections
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.runner.RunWith

/**
 * The queue's WorkManager work, which runs the queue on Android 10 to 13, as WorkRunLauncher
 * enqueues it, in a test WorkManager: its network constraint, its REPLACE, its exponential backoff
 * after a run that asks to run again, and, below Android 12, that it is expedited. A probe worker
 * stands in for DownloadWorker, whose `doWork` DownloadWorkerTest covers, so these tests see only
 * what WorkManager does with the request. See ADR 0010 and docs/testing.md#download-engine-tests.
 */
@RunWith(AndroidJUnit4::class)
class QueueWorkTest {
    private val probes = AtomicInteger()
    private val foregroundAsks = AtomicInteger()
    private val startLoopers: MutableList<Looper?> = Collections.synchronizedList(mutableListOf())
    @Volatile private var answer: ListenableWorker.Result = ListenableWorker.Result.success()

    private val driver = startTestWorkManager { context, name, params ->
        check(name == DownloadWorker::class.java.name) { "Not the queue's work: $name" }
        probes.incrementAndGet()
        val probe = ProbeWorker(context, params, answer, foregroundAsks)
        LooperRecorder(context, params, probe, startLoopers)
    }

    @AfterTest
    fun tearDown() {
        stopTestWorkManager()
    }

    /** Launches the queue's work as QueueScheduler does, and returns it once WorkManager has it. */
    private fun launch(): WorkInfo {
        assertTrue(runBlocking { WorkRunLauncher(testContext).launch() })
        return awaitUniqueWork(QUEUE_WORK_NAME)
    }

    @Test
    fun theWorkWaitsForANetworkThenRuns() {
        val work = launch()

        assertEquals(NetworkType.CONNECTED, work.constraints.requiredNetworkType)
        // TestScheduler decides on this thread, so a work it held back hasn't started.
        assertEquals(WorkInfo.State.ENQUEUED, workNow(work.id).state)
        assertEquals(0, probes.get())

        driver.setAllConstraintsMet(work.id)

        awaitWork(work.id) { it.state == WorkInfo.State.SUCCEEDED }
        assertEquals(1, probes.get())
    }

    /**
     * That the test WorkManager calls a worker's `startWork` on the main thread, as the app's does.
     * It ends a work through the same executor, so this guards [startTestWorkManager]'s mode,
     * without which these tests can crash (#411).
     */
    @Test
    fun theWorkStartsOnTheMainThread() {
        val work = launch()

        driver.setAllConstraintsMet(work.id)

        awaitWork(work.id) { it.state == WorkInfo.State.SUCCEEDED }
        assertEquals(listOf<Looper?>(Looper.getMainLooper()), startLoopers.toList())
    }

    @Test
    fun aSecondLaunchReplacesTheWorkThatWaits() {
        val first = launch()

        assertTrue(runBlocking { WorkRunLauncher(testContext).launch() })

        val second = awaitUniqueWork(QUEUE_WORK_NAME) { it.id != first.id }
        assertNotEquals(first.id, second.id)
        assertEquals(WorkInfo.State.ENQUEUED, second.state)
        // REPLACE cancels a work that hasn't finished and deletes its rows, so it is gone.
        assertNull(workManager.getWorkInfoById(first.id).get())
        val works = workManager.getWorkInfosForUniqueWork(QUEUE_WORK_NAME).get()
        assertEquals(listOf(second.id), works.map { it.id })
        assertEquals(0, probes.get())
    }

    @Test
    fun aRunThatAsksToRunAgainWaitsForTheExponentialBackoff() {
        answer = ListenableWorker.Result.retry()
        val work = launch()
        val backoff = BACKOFF_SECONDS.seconds.inWholeMilliseconds

        // 30 s, 60 s and 120 s. LINEAR's would be 30 s, 60 s and 90 s, so the third pins it.
        for ((attempts, wait) in listOf(1 to backoff, 2 to 2 * backoff, 3 to 4 * backoff)) {
            // The time is read before the next TestDriver call, which would set it to now.
            val start = System.currentTimeMillis()
            val info = runUntilBackedOff(work.id, attempts)
            val end = System.currentTimeMillis()
            assertBetween(start + wait, end + wait, info.nextScheduleTimeMillis)
        }
        assertEquals(3, probes.get())
    }

    /**
     * Lets work [id] start run [attempts], and returns it once it backs off after that run. Before
     * a run after the first, WorkManager hands the work back to TestScheduler, which the test can't
     * see, and TestScheduler forgets a call that comes before that, so the call repeats until the
     * factory has made the run's worker. From then on it only waits for the run to end, so however
     * long the run takes, no later call starts another one.
     */
    private fun runUntilBackedOff(id: UUID, attempts: Int): WorkInfo {
        repeat(MAX_RUN_CALLS) {
            driver.setAllConstraintsMet(id)
            if (startedWithin(attempts, 1.seconds)) {
                val info = awaitWork(id) { it.isBackedOff(atLeast = attempts) }
                assertEquals(attempts, info.runAttemptCount, "Work $id ran past run $attempts")
                return info
            }
        }
        fail("Work $id didn't start run $attempts: ${workNow(id)}")
    }

    /** Whether the factory has made [attempts] workers, waiting for at most [timeout]. */
    private fun startedWithin(attempts: Int, timeout: Duration): Boolean {
        val end = System.nanoTime() + timeout.inWholeNanoseconds
        while (probes.get() < attempts) {
            if (System.nanoTime() > end) return false
            Thread.sleep(POLL_MS)
        }
        return true
    }

    @Test
    fun belowAndroid12TheWorkIsExpedited() {
        // Below Android 12 WorkManager runs expedited work in its foreground service, and asks the
        // worker for its notification first. From Android 12 on it hands expedited work to
        // JobScheduler, which the test WorkManager replaces, so nothing there shows it.
        assumeTrue(Build.VERSION.SDK_INT < Build.VERSION_CODES.S)
        val work = launch()

        driver.setAllConstraintsMet(work.id)

        awaitWork(work.id) { it.state == WorkInfo.State.SUCCEEDED }
        assertEquals(1, foregroundAsks.get())
    }
}

/**
 * The most calls that [QueueWorkTest.runUntilBackedOff] makes, a second apart, before the work
 * starts a run.
 */
private const val MAX_RUN_CALLS = 10

/** How often [QueueWorkTest.runUntilBackedOff] looks whether a run has started. */
private const val POLL_MS = 20L

private fun WorkInfo.isBackedOff(atLeast: Int): Boolean =
    state == WorkInfo.State.ENQUEUED && runAttemptCount >= atLeast

/**
 * Runs [probe] as its own, and adds the looper of the thread that starts it to [loopers], or null
 * for a thread without one. It exists only for that: CoroutineWorker's `startWork` is final.
 */
private class LooperRecorder(
    context: Context,
    params: WorkerParameters,
    private val probe: ListenableWorker,
    private val loopers: MutableList<Looper?>,
) : ListenableWorker(context, params) {
    override fun startWork(): ListenableFuture<Result> {
        loopers += Looper.myLooper()
        return probe.startWork()
    }

    override fun getForegroundInfoAsync(): ListenableFuture<ForegroundInfo> =
        probe.getForegroundInfoAsync()
}

/**
 * Stands in for DownloadWorker: it ends with [answer], and gives the download notification as its
 * foreground info, counting each time WorkManager asks for it.
 */
private class ProbeWorker(
    context: Context,
    params: WorkerParameters,
    private val answer: Result,
    private val foregroundAsks: AtomicInteger,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = answer

    override suspend fun getForegroundInfo(): ForegroundInfo {
        foregroundAsks.incrementAndGet()
        return ForegroundInfo(
            DOWNLOAD_NOTIFICATION_ID,
            testNotifications(applicationContext).running(null),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
    }
}
