package io.github.dewfallapp

import android.app.Application
import androidx.work.Configuration
import androidx.work.WorkerFactory
import dagger.hilt.android.HiltAndroidApp
import io.github.dewfallapp.core.data.cleanup.RightAwayCleanup
import io.github.dewfallapp.core.data.debuginfo.ErrorRecorder
import io.github.dewfallapp.core.download.DownloadWorkerFactory
import io.github.dewfallapp.core.download.DownloadsAfterStop
import io.github.dewfallapp.core.download.FIRST_WORK_JOB_ID
import io.github.dewfallapp.core.download.LAST_WORK_JOB_ID
import io.github.dewfallapp.core.download.LeftoverProgress
import io.github.dewfallapp.core.download.OvernightSchedule
import io.github.dewfallapp.core.download.SpaceWaitNotice
import io.github.dewfallapp.logging.CrashHandler
import javax.inject.Inject

/**
 * The app's Application class. Hilt builds the app-wide dependency container from it. It gives
 * WorkManager its configuration, so WorkManager starts on demand with the download worker's
 * factory, and at the process's start it checks whether the user stopped the app while a download
 * ran, so the downloads pause, schedules the overnight work, keeping a schedule that exists, and
 * starts "Right away" cleanup, which acts only while that choice is set, and starts following the
 * wait for space, whose notification any process start may post or take away. Before those, it
 * takes away a progress notification of the app's own downloads that an ended process left. First
 * of all, it sets the handler that records a crash, as ADR 0007's note on #82 says. See ADR 0005,
 * ADR 0010, ADR 0012, docs/architecture.md#the-wait-for-space and
 * docs/architecture.md#the-progress-notification.
 */
@HiltAndroidApp
class DewfallApplication : Application(), Configuration.Provider {
    @Inject internal lateinit var errorRecorder: ErrorRecorder
    @Inject internal lateinit var workerFactory: DownloadWorkerFactory
    @Inject internal lateinit var downloadsAfterStop: DownloadsAfterStop
    @Inject internal lateinit var overnightSchedule: OvernightSchedule
    @Inject internal lateinit var rightAwayCleanup: RightAwayCleanup
    @Inject internal lateinit var spaceWaitNotice: SpaceWaitNotice
    @Inject internal lateinit var leftoverProgress: LeftoverProgress

    override val workManagerConfiguration: Configuration
        get() = downloadWorkConfiguration(workerFactory)

    override fun onCreate() {
        super.onCreate()
        // First, so a crash in the rest of the start is recorded too.
        Thread.setDefaultUncaughtExceptionHandler(
            CrashHandler(
                record = errorRecorder::recordCrash,
                next = Thread.getDefaultUncaughtExceptionHandler(),
            ),
        )
        // Before anything can start a run of the app's downloads, which could post it.
        leftoverProgress.clear()
        downloadsAfterStop.check()
        overnightSchedule.schedule()
        rightAwayCleanup.start()
        spaceWaitNotice.start()
    }
}

/**
 * WorkManager's configuration: the download worker's factory, and a range of JobScheduler job IDs
 * from `:core:download`, which leaves out the download jobs' own, 54 to 57, as WorkManager's lint
 * check asks of an app with a JobService of its own. From Android 14, WorkManager's jobs also have
 * a namespace of their own. It sets no logging level: WorkManager 2.12.0 picks its logger before
 * the configuration applies, so its DEBUG lines go on, and they hold no user data, because the work
 * carries none. See ADR 0010.
 */
internal fun downloadWorkConfiguration(factory: WorkerFactory): Configuration =
    Configuration.Builder()
        .setWorkerFactory(factory)
        .setJobSchedulerJobIdRange(FIRST_WORK_JOB_ID, LAST_WORK_JOB_ID)
        .build()
