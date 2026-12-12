package io.github.dewfallapp

import android.app.job.JobScheduler
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkManager
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import io.github.dewfallapp.core.data.download.DownloadFiles
import io.github.dewfallapp.core.data.download.DownloadsRepository
import io.github.dewfallapp.core.model.DownloadStatus
import io.github.dewfallapp.fake.FakeNetwork
import io.github.dewfallapp.fake.TestVideo
import java.util.concurrent.CountDownLatch
import javax.inject.Inject
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.runner.RunWith

/** The queue's user-initiated job: `:core:download`'s QUEUE_JOB_ID, which is internal there. */
private const val QUEUE_JOB_ID = 54

/** JobParameters' STOP_REASON_CONSTRAINT_CONNECTIVITY: the network the job needs went away. */
private const val STOP_REASON_CONNECTIVITY = 7

/** JobParameters' STOP_REASON_USER: the user stopped the app, as the Task Manager's Stop does. */
private const val STOP_REASON_USER = 13

/**
 * JobParameters' INTERNAL_STOP_REASON_CONSTRAINTS_NOT_SATISFIED, which goes with a lost network.
 */
private const val INTERNAL_STOP_REASON_CONSTRAINTS = 1

/** How often a wait for the check alarm looks again. */
private const val POLL_MS = 200L

/** How long a download of the test video may take to start on a cold emulator. */
private const val DOWNLOAD_TIMEOUT_MS = 60_000L

/**
 * How long the test watches for a check alarm that a user's stop must not arm. A lost network's
 * stop arms it as its run ends: each whole test, the download's start included, took under 2
 * seconds in the runs of December 12, 2026, so this leaves a wide margin. ADR 0010's hand check
 * of #307 watched 150 seconds, which a test can't spend.
 */
private const val NO_CHECK_WATCH_MS = 5_000L

/**
 * #307's hand checks as a test, on Android 14 and later: a stop of the tapped download's
 * user-initiated job by Android arms the check alarm, and a stop by the user doesn't, and pauses
 * the download. AssetMedia holds the download's media request on FakeNetwork's latch, so the run is
 * still downloading when the test stops job 54 with `cmd jobscheduler stop`, whose `-s` and `-i`
 * set the stop reasons, as the hand checks did. The command returns before the app handles the
 * stop, so the test keeps the request held until the stop's effect shows, the pause or the alarm,
 * and the download can't finish first. The writer's call resumes at the cancel, so neither waits
 * for the held request. The test reads the check alarm's PendingIntent, not `dumpsys alarm`, whose
 * output is no stable interface, and checks that none exists before the stop, so the one it finds
 * was armed by the stop. MainActivity shows first, so the app is visible when the download is
 * scheduled, as a user-initiated job needs. See ADR 0010's note on #307 and
 * docs/testing.md#emulator-tests.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class StopArmsCheckTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)

    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    @Inject lateinit var downloads: DownloadsRepository

    @Inject lateinit var files: DownloadFiles

    @Inject lateinit var network: FakeNetwork

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val hold = CountDownLatch(1)

    @BeforeTest
    fun setUp() {
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
        hilt.inject()
        files.root.deleteRecursively()
        // Another test class may have left one, so the one a test finds is armed by its stop.
        cancelCheck(context)
    }

    /** So the next test starts with no job, no check alarm and no files, also after a failure. */
    @AfterTest
    fun cleanUp() {
        hold.countDown()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        context.getSystemService(JobScheduler::class.java).cancelAll()
        WorkManager.getInstance(context).cancelAllWork().result.get()
        cancelCheck(context)
        files.root.deleteRecursively()
    }

    /**
     * Starts the test video's download, held on its media request, and stops job 54 with
     * [arguments], the stop reasons, once the download shows as downloading. It returns what
     * jobscheduler printed, for a failure's message, and leaves the request held, which the test
     * lets go once the stop's effect shows, and the cleanup in any case.
     */
    private suspend fun downloadThenStop(arguments: String): String {
        assertNull(checkIntent(context), "A check alarm existed before the stop")
        network.mediaHold = hold
        downloads.download(TestVideo.summary)
        withTimeout(DOWNLOAD_TIMEOUT_MS) {
            downloads.status(TestVideo.id).first { it is DownloadStatus.Downloading }
        }

        return shell("cmd jobscheduler stop $arguments ${context.packageName} $QUEUE_JOB_ID")
    }

    /** Runs [command] as the shell user, as `adb shell` does, and returns what it printed. */
    private fun shell(command: String): String =
        ParcelFileDescriptor.AutoCloseInputStream(
                InstrumentationRegistry.getInstrumentation()
                    .uiAutomation
                    .executeShellCommand(command),
            )
            .bufferedReader()
            .use { it.readText() }

    @Test
    fun aStopForALostNetworkArmsTheCheckAlarm() = runBlocking {
        val answer =
            downloadThenStop("-s $STOP_REASON_CONNECTIVITY -i $INTERNAL_STOP_REASON_CONSTRAINTS")

        val armed =
            withTimeoutOrNull(DOWNLOAD_TIMEOUT_MS) {
                while (checkIntent(context) == null) {
                    delay(POLL_MS)
                }
            }
        assertNotNull(armed, "No check alarm after the stop, which jobscheduler answered: $answer")
        hold.countDown()
    }

    @Test
    fun aStopByTheUserPausesTheDownloadAndArmsNoCheckAlarm() = runBlocking {
        val answer = downloadThenStop("-s $STOP_REASON_USER")

        val paused =
            withTimeoutOrNull(DOWNLOAD_TIMEOUT_MS) {
                downloads.status(TestVideo.id).first { it is DownloadStatus.Paused }
            }
        assertNotNull(paused, "Not paused after the stop, which jobscheduler answered: $answer")
        hold.countDown()
        // The stopped run arms the alarm, if it does, as it ends, just after it pauses the
        // download, so the test watches for a while rather than look once.
        val watchEnd = System.currentTimeMillis() + NO_CHECK_WATCH_MS
        while (System.currentTimeMillis() < watchEnd) {
            assertNull(checkIntent(context), "The user's stop armed the check alarm")
            delay(POLL_MS)
        }
    }
}
