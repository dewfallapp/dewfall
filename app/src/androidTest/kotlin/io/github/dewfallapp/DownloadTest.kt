package io.github.dewfallapp

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.job.JobScheduler
import android.content.Intent
import android.os.Build
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkManager
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import io.github.dewfallapp.core.data.download.DownloadFiles
import io.github.dewfallapp.core.data.download.DownloadsRepository
import io.github.dewfallapp.core.download.DownloadCheckReceiver
import io.github.dewfallapp.core.model.DownloadStatus
import io.github.dewfallapp.fake.FakeNetwork
import io.github.dewfallapp.fake.TestVideo
import java.io.File
import java.util.concurrent.CountDownLatch
import javax.inject.Inject
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.runner.RunWith

/**
 * The backup jobs that DownloadJobService keeps armed on Android 14 and later: `:core:download`'s
 * FIRST_BACKUP_JOB_ID and SECOND_BACKUP_JOB_ID, which are internal there.
 */
private val BACKUP_JOB_IDS = listOf(55, 56)

/**
 * The request code of the check alarm that a run which asks to run again sets on Android 14 and
 * later: `:core:download`'s CHECK_REQUEST_CODE, which is internal there.
 */
private const val CHECK_REQUEST_CODE = 57

/** How often a wait for JobScheduler's state looks again. */
private const val POLL_MS = 200L

/** How long a download of the test video may take on a cold emulator. */
private const val DOWNLOAD_TIMEOUT_MS = 60_000L

/**
 * How long a paused download may take to finish after the second ask, which schedules a run at
 * once, replacing any pending backoff, or makes the run that is still running claim again, and how
 * long a download that waited may take to go on after the job's first backoff of 30 seconds: the
 * check alarm comes 35 seconds after the run's end, and AlarmManager may deliver it up to 26
 * seconds late, with room for a slow emulator.
 */
private const val RETRY_TIMEOUT_MS = 180_000L

/**
 * The download engine end to end, through the real job, the real runner and an in-memory database,
 * with the fake YouTube layer and its asset media: on Android 14 and later the user-initiated data
 * transfer job, and below it the WorkManager worker. MainActivity shows first, so the app is
 * visible when the download is scheduled, as a UIDT job needs. Each wait reads the download's
 * status until it is what the test expects, with a generous timeout, never a fixed sleep. See
 * docs/testing.md#emulator-tests.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class DownloadTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)

    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    @Inject lateinit var downloads: DownloadsRepository

    @Inject lateinit var files: DownloadFiles

    @Inject lateinit var network: FakeNetwork

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    /** Starts with no download folders, which a debug build used by hand may have left. */
    @BeforeTest
    fun inject() {
        hilt.inject()
        files.root.deleteRecursively()
    }

    /** So the next test starts with no job, no check alarm and no files. */
    @AfterTest
    fun cleanUp() {
        context.getSystemService(JobScheduler::class.java).cancelAll()
        WorkManager.getInstance(context).cancelAllWork().result.get()
        cancelCheck()
        files.root.deleteRecursively()
    }

    private val jobs = context.getSystemService(JobScheduler::class.java)

    /**
     * The check alarm's PendingIntent, or null when none exists. The tests run in the app's
     * process, so it is the app's own.
     */
    private fun checkIntent(): PendingIntent? =
        PendingIntent.getBroadcast(
            context,
            CHECK_REQUEST_CODE,
            Intent(context, DownloadCheckReceiver::class.java),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )

    /**
     * Cancels the check alarm and its PendingIntent, which neither AlarmManager's cancel nor a
     * delivered alarm ends, so a later check finds only its own.
     */
    private fun cancelCheck() {
        checkIntent()?.let {
            context.getSystemService(AlarmManager::class.java).cancel(it)
            it.cancel()
        }
    }

    /**
     * Waits until [done] says true of JobScheduler's state or of the check alarm, polling, for a
     * download's time.
     */
    private suspend fun awaitJobs(done: () -> Boolean) =
        withTimeout(DOWNLOAD_TIMEOUT_MS) {
            while (!done()) {
                delay(POLL_MS)
            }
        }

    private suspend fun awaitStatus(timeoutMs: Long, matches: (DownloadStatus) -> Boolean) =
        withTimeout(timeoutMs) { downloads.status(TestVideo.id).first(matches) }

    private fun asset(name: String): ByteArray =
        InstrumentationRegistry.getInstrumentation().context.assets.open(name).use {
            it.readBytes()
        }

    /** The one download folder's files, by name. */
    private fun downloadedFiles(): Map<String, File> {
        val folders = files.root.listFiles().orEmpty().toList()
        assertEquals(1, folders.size)
        return folders.single().listFiles().orEmpty().associateBy { it.name }
    }

    @Test
    fun aDownloadKeepsBothFilesByteForByte() = runBlocking {
        downloads.download(TestVideo.summary)

        val done = awaitStatus(DOWNLOAD_TIMEOUT_MS) { it is DownloadStatus.Downloaded }

        val kept = downloadedFiles()
        assertEquals(setOf("video.mp4", "audio.m4a"), kept.keys)
        assertContentEquals(asset(TestVideo.VIDEO_ASSET), kept.getValue("video.mp4").readBytes())
        assertContentEquals(asset(TestVideo.AUDIO_ASSET), kept.getValue("audio.m4a").readBytes())
        assertEquals(
            kept.values.sumOf { it.length() },
            assertIs<DownloadStatus.Downloaded>(done).bytes,
        )
    }

    @Test
    fun aPausedDownloadGoesOnWhenAskedAgain() = runBlocking {
        // With no connection, the download waits. Its run may already have asked to run again
        // later, or not have claimed it yet: either way, the pause holds and the second ask goes
        // on.
        network.setReachable(false)
        downloads.download(TestVideo.summary)
        awaitStatus(DOWNLOAD_TIMEOUT_MS) { it is DownloadStatus.Waiting }

        downloads.pause(TestVideo.id)
        awaitStatus(DOWNLOAD_TIMEOUT_MS) { it is DownloadStatus.Paused }
        network.setReachable(true)
        downloads.download(TestVideo.summary)

        awaitStatus(RETRY_TIMEOUT_MS) { it is DownloadStatus.Downloaded }
        assertContentEquals(
            asset(TestVideo.VIDEO_ASSET),
            downloadedFiles().getValue("video.mp4").readBytes(),
        )
    }

    @Test
    fun aDownloadThatWaitedGoesOnByItself() = runBlocking {
        // The requests fail while Android still says the phone is connected, as when YouTube
        // blocks a download, so the run asks to run again and no change of network starts the
        // next one: only the job's backoff does, which the check alarm makes JobScheduler keep.
        // Another test class may have left a check alarm, so what the wait finds is this run's.
        cancelCheck()
        network.setReachable(false)
        downloads.download(TestVideo.summary)
        awaitStatus(DOWNLOAD_TIMEOUT_MS) { it is DownloadStatus.Waiting }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            awaitJobs { checkIntent() != null }
        }

        network.setReachable(true)

        awaitStatus(RETRY_TIMEOUT_MS) { it is DownloadStatus.Downloaded }
        assertContentEquals(
            asset(TestVideo.VIDEO_ASSET),
            downloadedFiles().getValue("video.mp4").readBytes(),
        )
    }

    @Test
    fun aRunningDownloadKeepsABackupJobArmed() = runBlocking {
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
        val hold = CountDownLatch(1)
        network.mediaHold = hold
        try {
            downloads.download(TestVideo.summary)
            awaitStatus(DOWNLOAD_TIMEOUT_MS) { it is DownloadStatus.Downloading }

            awaitJobs { jobs.getPendingJob(BACKUP_JOB_IDS[0]) != null }
        } finally {
            hold.countDown()
        }

        awaitStatus(DOWNLOAD_TIMEOUT_MS) { it is DownloadStatus.Downloaded }
        // The row says Downloaded before the run's end cancels the backup.
        awaitJobs { BACKUP_JOB_IDS.all { jobs.getPendingJob(it) == null } }
    }
}
