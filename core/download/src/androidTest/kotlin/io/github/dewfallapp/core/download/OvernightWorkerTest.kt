package io.github.dewfallapp.core.download

import android.content.Context
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import java.util.Collections
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.runner.RunWith

/**
 * OvernightWorker's `doWork`, built by WorkManager's TestListenableWorkerBuilder with fakes of its
 * steps and the real OvernightJobWatch over a fake of JobScheduler's jobs: that the watch asks
 * about the worker's own work, and that a run with no job sets the relaunch and ends. The watch
 * asks every 2 seconds, so each test takes a few seconds. `overnightRun` and the watch have JVM
 * tests in src/test. See docs/testing.md#download-engine-tests.
 */
@RunWith(AndroidJUnit4::class)
class OvernightWorkerTest {
    private val lines = Lines()
    private val events: MutableList<String> = Collections.synchronizedList(mutableListOf())
    // Two tries in a row so far, so a run that resets the count shows it.
    private val tries = MemoryTries(count = 2)
    private val schedule = RecordingSchedule()

    /** Builds the worker with [downloads] and a watch over [jobs], as WorkManager would make it. */
    private fun worker(jobs: WorkJobs, downloads: AppDownloads): OvernightWorker =
        TestListenableWorkerBuilder<OvernightWorker>(testContext)
            .setWorkerFactory(
                object : WorkerFactory() {
                    override fun createWorker(
                        appContext: Context,
                        workerClassName: String,
                        workerParameters: WorkerParameters,
                    ): ListenableWorker =
                        OvernightWorker(
                            appContext,
                            workerParameters,
                            AnsweringChecker(events),
                            downloads,
                            MemoryCheckEnded(),
                            RecordingCleanup(events),
                            Clock.System,
                            NextTry(tries, schedule),
                            OvernightJobWatch(jobs, schedule, lines.logger),
                            lines.logger,
                        )
                },
            )
            .build()

    private fun OvernightWorker.work(): ListenableWorker.Result = runBlocking {
        withTimeout(TIMEOUT) { doWork() }
    }

    @Test
    fun theWatchAsksAboutTheWorkersOwnWorkAndTheRunEndsWithSuccess() {
        val jobs = RecordingWorkJobs(hasJob = true)
        // The downloads end only once the watch has asked, so the two run side by side.
        val downloads =
            RecordingAppDownloads(events) {
                jobs.asked.await()
                AppRunOutcome.DONE
            }
        val worker = worker(jobs, downloads)

        val result = worker.work()

        assertEquals(ListenableWorker.Result.success(), result)
        assertTrue(jobs.ids.isNotEmpty())
        assertTrue(jobs.ids.all { it == worker.id }, "asked about ${jobs.ids}")
        assertEquals(
            listOf("night", "check", "queue", "cleanup", "delete old", "run"),
            events.toList(),
        )
        // A run that asked for nothing starts the tries' count again, and sets no try.
        assertEquals(0, tries.count)
        assertTrue(schedule.waits.isEmpty())
    }

    @Test
    fun aRunWithNoJobSetsTheRelaunchAndEndsWithSuccess() {
        val jobs = RecordingWorkJobs(hasJob = false)
        // The downloads would run until a stop, which a run with no job never gets.
        val downloads = RecordingAppDownloads(events) { awaitCancellation() }
        val worker = worker(jobs, downloads)

        val result = worker.work()

        assertEquals(ListenableWorker.Result.success(), result)
        assertEquals(listOf(15.minutes), schedule.waits.toList())
        assertTrue("run cancelled" in events, "events: $events")
        // The relaunch is no try: the count stays as it was, and nothing wrote it.
        assertEquals(0, tries.writes)
        assertEquals(2, tries.count)
        assertTrue(jobs.ids.all { it == worker.id }, "asked about ${jobs.ids}")
        val relaunched = "Overnight work had no job, relaunch set minutes=15"
        assertTrue(relaunched in lines.heads(), "log: ${lines.heads()}")
    }
}

/** How long a worker may take before the test fails: the watch needs two checks 2 s apart. */
private val TIMEOUT = 20.seconds
