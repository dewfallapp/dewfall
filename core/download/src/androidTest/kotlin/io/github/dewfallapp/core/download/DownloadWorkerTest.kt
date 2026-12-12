package io.github.dewfallapp.core.download

import android.app.Notification
import android.content.Context
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import io.github.dewfallapp.core.model.DownloadProgress
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assume.assumeTrue
import org.junit.runner.RunWith

/**
 * DownloadWorker's `doWork`, built by WorkManager's TestListenableWorkerBuilder with fakes of the
 * queue's run and of JoblessWorkCheck's watch: what the worker passes to its watch, when the watch
 * ends, how the run's outcome becomes the worker's result, and the foreground service.
 * DownloadRunner and JoblessWorkCheck, which the fakes stand in for, have JVM tests in src/test.
 * See docs/testing.md#download-engine-tests.
 */
@RunWith(AndroidJUnit4::class)
class DownloadWorkerTest {
    private val lines = Lines()

    /** Builds the worker with [run], [watch] and [foreground], as WorkManager would make it. */
    private fun worker(
        run: QueueRun,
        watch: WorkJobWatch = RecordingWatch(),
        foreground: RecordingForeground = RecordingForeground(),
        inForeground: Boolean = false,
    ): DownloadWorker =
        TestListenableWorkerBuilder<DownloadWorker>(testContext)
            .setWorkerFactory(
                object : WorkerFactory() {
                    override fun createWorker(
                        appContext: Context,
                        workerClassName: String,
                        workerParameters: WorkerParameters,
                    ): ListenableWorker =
                        DownloadWorker(
                            appContext,
                            workerParameters,
                            run,
                            testNotifications(appContext),
                            watch,
                            lines.logger,
                            inForeground = { inForeground },
                        )
                },
            )
            .setForegroundUpdater(foreground)
            .build()

    private fun DownloadWorker.work(): ListenableWorker.Result = runBlocking {
        withTimeout(TIMEOUT) { doWork() }
    }

    @Test
    fun theWatchGetsTheWorkersOwnIdWhileTheRunRuns() {
        val watch = RecordingWatch()
        // The run ends only once the watch has started, so the two run side by side.
        val worker = worker(FakeQueueRun { _, _ -> watchStarted(watch) }, watch)

        val result = worker.work()

        assertEquals(ListenableWorker.Result.success(), result)
        assertEquals(worker.id, runBlocking { watch.started.await() })
    }

    @Test
    fun theWatchIsCancelledWhenTheRunReturns() {
        val watch = RecordingWatch()
        val worker = worker(FakeQueueRun { _, _ -> watchStarted(watch) }, watch)

        worker.work()

        assertTrue(watch.cancelled.isCompleted)
    }

    @Test
    fun theWatchIsCancelledWhenTheRunThrows() {
        val watch = RecordingWatch()
        val worker =
            worker(
                FakeQueueRun { _, _ ->
                    watchStarted(watch)
                    throw IllegalStateException("broken queue")
                },
                watch,
            )

        val result = worker.work()

        assertEquals(ListenableWorker.Result.retry(), result)
        assertTrue(watch.cancelled.isCompleted)
        assertEquals(listOf("Download job failed"), lines.heads())
    }

    @Test
    fun aRunThatAsksToRunAgainIsARetry() {
        val worker = worker(FakeQueueRun { _, _ -> RunOutcome.RETRY })

        assertEquals(ListenableWorker.Result.retry(), worker.work())
    }

    @Test
    fun aRunThatEmptiedTheQueueIsASuccess() {
        val worker = worker(FakeQueueRun { _, _ -> RunOutcome.DONE })

        assertEquals(ListenableWorker.Result.success(), worker.work())
    }

    @Test
    fun aForegroundRunShowsItsNotificationAtTheStartAndOnEachNewPercent() {
        val foreground = RecordingForeground()
        val run = FakeQueueRun { report, _ ->
            report.progress(DownloadProgress(10, 100))
            report.progress(DownloadProgress(10, 100))
            report.progress(DownloadProgress(20, 100))
            RunOutcome.DONE
        }
        // In the foreground, every Android version asks for the foreground service.
        val worker = worker(run, foreground = foreground, inForeground = true)

        val result = worker.work()

        assertEquals(ListenableWorker.Result.success(), result)
        // The start, then 10% and 20%; the repeated 10% shows nothing new.
        assertEquals(
            listOf(null, 10, 20),
            foreground.infos.map { it.notification.progressPercent() },
        )
        assertTrue(foreground.infos.all { it.notificationId == DOWNLOAD_NOTIFICATION_ID })
    }

    @Test
    fun aRefusedForegroundServiceIsARetryAndRunsNothing() {
        val run = FakeQueueRun { _, _ -> RunOutcome.DONE }
        val refused = RecordingForeground(refusal = IllegalStateException("not allowed"))
        val worker = worker(run, foreground = refused, inForeground = true)

        val result = worker.work()

        assertEquals(ListenableWorker.Result.retry(), result)
        assertEquals(0, run.runs)
        assertEquals(listOf("Download foreground service refused"), lines.heads())
    }

    @Test
    fun fromAndroid12ARunInTheBackgroundNeverAsksForTheForeground() {
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
        val foreground = RecordingForeground()
        val run = FakeQueueRun { report, _ ->
            report.progress(DownloadProgress(10, 100))
            RunOutcome.DONE
        }
        val worker = worker(run, foreground = foreground, inForeground = false)

        val result = worker.work()

        assertEquals(ListenableWorker.Result.success(), result)
        assertEquals(1, run.runs)
        assertTrue(foreground.infos.isEmpty())
    }

    @Test
    fun onAndroid10And11ARunInTheBackgroundStillAsksForTheForeground() {
        assumeTrue(Build.VERSION.SDK_INT < Build.VERSION_CODES.S)
        val foreground = RecordingForeground()
        val run = FakeQueueRun { report, _ ->
            report.progress(DownloadProgress(10, 100))
            RunOutcome.DONE
        }
        // Android 10 and 11 allow a foreground service at any time, so the app's state doesn't
        // matter there.
        val worker = worker(run, foreground = foreground, inForeground = false)

        val result = worker.work()

        assertEquals(ListenableWorker.Result.success(), result)
        assertEquals(
            listOf(null, 10),
            foreground.infos.map { it.notification.progressPercent() },
        )
    }
}

/** How long a worker may take before the test fails, instead of hanging. */
private val TIMEOUT = 10.seconds

/** Waits until [watch] has started, then says the queue is done. */
private suspend fun watchStarted(watch: RecordingWatch): RunOutcome {
    watch.started.await()
    return RunOutcome.DONE
}

/** The percent the download notification's progress bar shows, or null when it shows none. */
private fun Notification.progressPercent(): Int? =
    if (extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE)) {
        null
    } else {
        extras.getInt(Notification.EXTRA_PROGRESS)
    }
