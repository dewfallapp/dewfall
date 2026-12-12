package io.github.dewfallapp.core.download

import android.app.job.JobScheduler
import android.content.Context
import android.os.Build
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.dewfallapp.core.logging.Logger
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.delay

/**
 * The key under which WorkManager 2.12.0 puts a work's ID into its JobScheduler job's extras, read
 * from SystemJobInfoConverter.EXTRA_WORK_SPEC_ID, which SystemJobService reads back. It isn't
 * public API, so a work-runtime update must check it again, and repeat #283's hand check. A job
 * without it still counts, by [namesWork], so a renamed key never starts a run again.
 */
private const val WORK_SPEC_ID_EXTRA = "EXTRA_WORK_SPEC_ID"

/** How often the watch asks for the work's job. */
internal val JOB_CHECK_EVERY: Duration = 5.seconds

/**
 * How long after a run's start the watch asks. WorkManager's race happens as it starts in a new
 * process, as the run starts, so a later run always has its job.
 */
internal val JOB_WATCH_FOR: Duration = 60.seconds

/**
 * How many misses in a row the watch needs, so one moment between a cancel and a schedule never
 * counts.
 */
internal const val JOB_MISSES = 2

/**
 * Watches a run of the tapped download's work for the JobScheduler job behind it, as
 * [JoblessWorkCheck] does. DownloadWorker takes it, so its tests can see what it watches.
 */
internal fun interface WorkJobWatch {
    /** Watches the run of work [workId], until its watch ends or it is cancelled. */
    suspend fun watch(workId: UUID)
}

/** Whether JobScheduler holds a job, scheduled or running, for a WorkManager work. */
internal fun interface WorkJobs {
    fun hasJob(workId: UUID): Boolean
}

/**
 * Whether a JobScheduler job with [jobId] and the work ID [workSpecId] from its extras is the job
 * of work [workId]. A job without that extra counts when its ID is in WorkManager's range, so a
 * later WorkManager that renames the key makes the check see a job, as before #283, instead of
 * starting the run again each time.
 */
internal fun namesWork(jobId: Int, workSpecId: String?, workId: UUID): Boolean =
    if (workSpecId != null) {
        workSpecId == workId.toString()
    } else {
        jobId in FIRST_WORK_JOB_ID..LAST_WORK_JOB_ID
    }

/**
 * The JobScheduler namespace where WorkManager 2.12.0 schedules its jobs from Android 14 on, read
 * from JobSchedulerExt.WORKMANAGER_NAMESPACE, which isn't public API. A work-runtime update must
 * check it again, with the overnight work's hand check in docs/testing.md.
 */
private const val WORKMANAGER_NAMESPACE = "androidx.work.systemjobscheduler"

/**
 * [WorkJobs] from JobScheduler's pending jobs, which list running jobs too: JobSchedulerService
 * keeps a job in its store until the job ends. They are only the app's own jobs. It reads the
 * namespace where WorkManager schedules its jobs: the app's default namespace below Android 14, and
 * WorkManager's own from Android 14 on, which the default namespace's list leaves out. [namesWork]
 * then keeps only the work's own job, so the app's jobs 54 to 57 never count.
 */
internal class JobSchedulerWorkJobs @Inject constructor(@ApplicationContext context: Context) :
    WorkJobs {
    private val scheduler = context.getSystemService(JobScheduler::class.java)

    override fun hasJob(workId: UUID): Boolean {
        val workScheduler =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                scheduler.forNamespace(WORKMANAGER_NAMESPACE)
            } else {
                scheduler
            }
        for (job in workScheduler.allPendingJobs) {
            if (namesWork(job.id, job.extras.getString(WORK_SPEC_ID_EXTRA), workId)) return true
        }
        return false
    }
}

/**
 * Whether a run on Android [sdk] watches for its job: Android 10 to 13, where DownloadWorker runs
 * the tapped download. WorkManager 2.12's start in a new process can leave the worker without a job
 * on every one of them, after a swipe that it reads as a force stop (from API 30) or after any end
 * of a process whose work was running.
 */
internal fun watchesJobs(sdk: Int): Boolean = sdk < Build.VERSION_CODES.UPSIDE_DOWN_CAKE

/**
 * Finds a download worker that runs with no JobScheduler job behind it, and schedules the tapped
 * download's work again, once per process. As WorkManager 2.12 starts in a new process, it
 * schedules again the job of work that was running when the last process ended, and from API 30
 * every job after a swipe, which it reads as a force stop. That races the job that started the
 * process, so the worker can run with no job at all. Then, if the process ends again, nothing
 * starts the download until the app shows. See ADR 0010's note for #283.
 */
@Singleton
internal class JoblessWorkCheck
@Inject
constructor(
    private val jobs: WorkJobs,
    private val scheduler: QueueScheduler,
    logger: Logger,
) : WorkJobWatch {
    private val log = logger.withTag("Downloads")

    /** Whether the watch has tried to schedule the work again in this process. */
    private val tried = AtomicBoolean(false)

    /** Whether a failed check was logged, so a broken JobScheduler logs once. */
    private val failureLogged = AtomicBoolean(false)

    /**
     * Watches the run of work [workId] for its first [JOB_WATCH_FOR], asking every
     * [JOB_CHECK_EVERY], and after [JOB_MISSES] misses in a row asks the scheduler to replace the
     * run. A replace, or a launch that fails, ends the watch and every later one in the process.
     * While no run is RUNNING it goes on watching. DownloadWorker cancels it when its run ends. The
     * window starts with the worker, not with RUNNING: in the new process where the race happens,
     * no other run holds the run lock and the stop check reads one exit record, so the run is
     * RUNNING within moments, long before the window ends.
     */
    override suspend fun watch(workId: UUID) = watch(workId, Build.VERSION.SDK_INT)

    /** [watch] on Android [sdk], which the tests set. */
    suspend fun watch(workId: UUID, sdk: Int) {
        if (!watchesJobs(sdk)) return
        var checksLeft = (JOB_WATCH_FOR / JOB_CHECK_EVERY).toInt()
        var misses = 0
        while (checksLeft > 0 && !tried.get()) {
            delay(JOB_CHECK_EVERY)
            checksLeft--
            misses = if (hasJob(workId)) 0 else misses + 1
            if (misses >= JOB_MISSES && tried.compareAndSet(false, true)) relaunch()
        }
    }

    /** Asks the scheduler to replace the run, and gives the try back while no run is RUNNING. */
    private suspend fun relaunch() {
        when (scheduler.replaceJoblessRun()) {
            Relaunch.REPLACED -> log.info("Download work had no job, scheduled again")
            Relaunch.REFUSED -> log.warn("Download work had no job, not scheduled")
            Relaunch.NOT_RUNNING -> tried.set(false)
        }
    }

    /** Asks for the job, and counts a check that throws, such as a binder failure, as a job. */
    @Suppress("TooGenericExceptionCaught")
    private fun hasJob(workId: UUID): Boolean =
        try {
            jobs.hasJob(workId)
        } catch (e: Exception) {
            if (failureLogged.compareAndSet(false, true)) {
                log.warn("Download job check failed", error = e)
            }
            true
        }
}
