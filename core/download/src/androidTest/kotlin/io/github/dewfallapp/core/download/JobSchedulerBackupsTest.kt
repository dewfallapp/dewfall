package io.github.dewfallapp.core.download

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Intent
import android.net.NetworkCapabilities
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.runner.RunWith

/**
 * JobSchedulerBackups against the real JobScheduler and AlarmManager, on Android 14 and later,
 * where the backup jobs and the check alarm exist: the backup job that it schedules, read back from
 * JobScheduler, and the check alarm's PendingIntent that it makes and cancels. The test app has
 * DownloadJobService and DownloadCheckReceiver from the module's manifest, but not the Hilt entry
 * points they need, so every test cancels what it made before a job or the alarm can start them: a
 * backup waits 30 seconds, the first check 35. The nudge isn't tested here, because JobScheduler
 * may start its job before its cancel. See ADR 0010's notes of November 28, 2026 and on #299, and
 * docs/testing.md#download-engine-tests.
 */
@RunWith(AndroidJUnit4::class)
class JobSchedulerBackupsTest {
    private val scheduler = testContext.getSystemService(JobScheduler::class.java)
    private val alarms = testContext.getSystemService(AlarmManager::class.java)
    private lateinit var backups: JobSchedulerBackups

    @BeforeTest
    fun setUp() {
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
        backups = JobSchedulerBackups(testContext)
        // Nothing of an earlier run of the tests is left, so what a test finds is its own.
        cleanUp()
    }

    /** Cancels both backups and the check alarm, also after a failed assertion. */
    @AfterTest
    fun cleanUp() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.UPSIDE_DOWN_CAKE) return
        scheduler.cancel(FIRST_BACKUP_JOB_ID)
        scheduler.cancel(SECOND_BACKUP_JOB_ID)
        checkIntent()?.let {
            alarms.cancel(it)
            it.cancel()
        }
    }

    /** The check alarm's PendingIntent, or null when none exists. */
    private fun checkIntent(): PendingIntent? =
        PendingIntent.getBroadcast(
            testContext,
            CHECK_REQUEST_CODE,
            Intent(testContext, DownloadCheckReceiver::class.java),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )

    @Test
    fun aBackupIsAJobForTheServiceOnAnyNetworkAfterItsDelayWithTheQueuesBackoff() {
        assertFalse(backups.anyScheduled())

        assertTrue(backups.arm(FIRST_BACKUP_JOB_ID))

        val job = assertNotNull(scheduler.getPendingJob(FIRST_BACKUP_JOB_ID))
        assertEquals(ComponentName(testContext, DownloadJobService::class.java), job.service)
        // NETWORK_TYPE_ANY: any network with internet, metered or not, not only an unmetered one.
        val network = assertNotNull(job.requiredNetwork)
        assertTrue(network.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET))
        assertFalse(network.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED))
        assertEquals(BACKUP_DELAY.inWholeMilliseconds, job.minLatencyMillis)
        assertEquals(BACKOFF_SECONDS * MILLIS_PER_SECOND, job.initialBackoffMillis)
        assertEquals(JobInfo.BACKOFF_POLICY_EXPONENTIAL, job.backoffPolicy)
        assertEquals(JobInfo.PRIORITY_HIGH, job.priority)
        assertFalse(job.isPersisted)
        assertFalse(job.isUserInitiated)
        assertTrue(backups.anyScheduled())
    }

    @Test
    fun aDisarmedBackupIsGone() {
        backups.arm(FIRST_BACKUP_JOB_ID)
        backups.arm(SECOND_BACKUP_JOB_ID)

        backups.disarm(FIRST_BACKUP_JOB_ID)

        assertNull(scheduler.getPendingJob(FIRST_BACKUP_JOB_ID))
        assertTrue(backups.anyScheduled())
        backups.disarm(SECOND_BACKUP_JOB_ID)
        assertFalse(backups.anyScheduled())
    }

    @Test
    fun theCheckAlarmHasItsPendingIntentUntilItsCancel() {
        assertNull(checkIntent())

        assertTrue(backups.armCheck(step = 0, generation = 1))

        assertNotNull(checkIntent())
        backups.cancelCheck()
        assertNull(checkIntent())
    }

    @Test
    fun aCancelWithNoCheckAlarmDoesNothing() {
        backups.cancelCheck()

        assertNull(checkIntent())
    }
}

private const val MILLIS_PER_SECOND = 1_000L
