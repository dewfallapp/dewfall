package io.github.dewfallapp.core.download

import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.WorkInfo
import androidx.work.testing.TestDriver
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assume.assumeTrue
import org.junit.runner.RunWith

/**
 * The real DownloadWorker in a test WorkManager, enqueued by WorkRunLauncher and stopped by
 * TestDriver with a reason, as Android stops a job: that the run's `stoppedByUser` says whether the
 * user stopped the app, which pauses the queue. WorkManager gives the reason from Android 12 on, so
 * these tests skip below it. The worker runs as a plain job, since the app isn't in the foreground,
 * so it starts no foreground service in the test's process. See ADR 0010 and
 * docs/testing.md#download-engine-tests.
 */
@RunWith(AndroidJUnit4::class)
class DownloadWorkerStopTest {
    private val lines = Lines()
    private val running = CompletableDeferred<Unit>()
    private val stoppedByUser = CompletableDeferred<Boolean>()
    private val run = FakeQueueRun { _, stoppedByUser ->
        running.complete(Unit)
        try {
            awaitCancellation()
        } finally {
            this.stoppedByUser.complete(stoppedByUser())
        }
    }
    private lateinit var driver: TestDriver

    @BeforeTest
    fun setUp() {
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
        driver = startTestWorkManager { context, name, params ->
            check(name == DownloadWorker::class.java.name) { "Not the queue's work: $name" }
            DownloadWorker(
                context,
                params,
                run,
                testNotifications(context),
                RecordingWatch(),
                lines.logger,
                inForeground = { false },
            )
        }
    }

    @AfterTest
    fun tearDown() {
        if (::driver.isInitialized) stopTestWorkManager()
    }

    /** Launches the queue's work, lets it run, and stops it with [reason] while it downloads. */
    private fun stopWith(reason: Int): Boolean {
        assertTrue(runBlocking { WorkRunLauncher(testContext).launch() })
        val work = awaitUniqueWork(QUEUE_WORK_NAME)
        driver.setAllConstraintsMet(work.id)
        runBlocking { withTimeout(WORK_TIMEOUT) { running.await() } }

        driver.stopRunningWorkWithReason(work.id, reason)

        val stopped = runBlocking { withTimeout(WORK_TIMEOUT) { stoppedByUser.await() } }
        assertEquals(1, run.runs)
        return stopped
    }

    @Test
    fun aStopByTheUserSaysSoToTheRun() {
        assertTrue(stopWith(WorkInfo.STOP_REASON_USER))
    }

    @Test
    fun aStopByALostNetworkIsNoStopByTheUser() {
        assertFalse(stopWith(WorkInfo.STOP_REASON_CONSTRAINT_CONNECTIVITY))
    }
}
