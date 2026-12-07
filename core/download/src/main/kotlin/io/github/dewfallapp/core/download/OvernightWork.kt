package io.github.dewfallapp.core.download

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.dewfallapp.core.data.cleanup.Cleanup
import io.github.dewfallapp.core.data.database.ApplicationScope
import io.github.dewfallapp.core.data.download.AppDownloadQueue
import io.github.dewfallapp.core.data.subscriptions.CheckOutcome
import io.github.dewfallapp.core.data.subscriptions.UploadsChecker
import io.github.dewfallapp.core.logging.LogField
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.CleanupRun
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The unique name of the overnight work in WorkManager. A later version that drops it cancels it.
 */
internal const val OVERNIGHT_WORK_NAME = "overnight"

/** How long the overnight work waits after a run that ended before it may run again. */
internal val OVERNIGHT_INTERVAL: Duration = 12.hours

/**
 * How long the first run waits after the work is scheduled, since a periodic work's first run is
 * otherwise at once, and opening the app sends no request.
 */
internal val OVERNIGHT_FIRST_DELAY: Duration = 1.hours

/**
 * The overnight work's request: every [OVERNIGHT_INTERVAL], with no flex, first after
 * [OVERNIGHT_FIRST_DELAY], and only on an unmetered network while the phone charges, as AGENTS.md
 * asks of work the app starts by itself. See ADR 0012.
 */
internal fun overnightRequest(): PeriodicWorkRequest =
    PeriodicWorkRequest.Builder(
            OvernightWorker::class.java,
            OVERNIGHT_INTERVAL.inWholeMilliseconds,
            TimeUnit.MILLISECONDS,
        )
        .setInitialDelay(OVERNIGHT_FIRST_DELAY.inWholeMilliseconds, TimeUnit.MILLISECONDS)
        .setConstraints(
            Constraints.Builder()
                .setRequiredNetworkType(NetworkType.UNMETERED)
                .setRequiresCharging(true)
                .build(),
        )
        .build()

/**
 * Enqueues a unique periodic work, and says whether WorkManager did. A seam, so the schedule's
 * tests see the name, the policy and the request.
 */
internal fun interface PeriodicEnqueue {
    suspend fun enqueue(
        name: String,
        policy: ExistingPeriodicWorkPolicy,
        request: PeriodicWorkRequest,
    ): Boolean
}

/** [PeriodicEnqueue] through WorkManager. */
internal class WorkManagerPeriodicEnqueue
@Inject
constructor(@ApplicationContext private val context: Context) : PeriodicEnqueue {
    override suspend fun enqueue(
        name: String,
        policy: ExistingPeriodicWorkPolicy,
        request: PeriodicWorkRequest,
    ): Boolean =
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(name, policy, request).enqueued()
}

/**
 * Schedules the overnight work. DewfallApplication calls [schedule] as the process starts. KEEP
 * leaves a schedule that exists as it is, so starting the app never moves the next run, and a
 * change of the request must use UPDATE once. It runs in the app-wide scope, so WorkManager starts
 * off the main thread. See ADR 0012.
 */
class OvernightSchedule
@Inject
internal constructor(
    private val enqueue: PeriodicEnqueue,
    @ApplicationScope private val scope: CoroutineScope,
    logger: Logger,
) {
    private val log = logger.withTag("Overnight")

    fun schedule() {
        scope.launch {
            val request = overnightRequest()
            if (!enqueue.enqueue(OVERNIGHT_WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)) {
                log.warn("Overnight work not scheduled")
            }
        }
    }
}

/** The app's own downloads, as the overnight work runs them. A seam for the worker's tests. */
internal interface AppDownloads {
    /** Queues the inbox's videos that never had a download, and returns how many. */
    suspend fun queue(): Int

    /** Runs the app's own downloads, as [DownloadRunner.runForApp] does. */
    suspend fun run(): RunOutcome
}

/** [AppDownloads] over the queue and the runner. */
internal class QueueAppDownloads
@Inject
constructor(private val queue: AppDownloadQueue, private val runner: DownloadRunner) :
    AppDownloads {
    override suspend fun queue(): Int = queue.queueForApp()

    override suspend fun run(): RunOutcome = runner.runForApp()
}

/**
 * When the overnight work's own check last ended and queued its videos, so a run that Android ended
 * during the downloads goes straight back to them. A seam for the worker's tests.
 */
internal interface CheckEnded {
    /** Whether the work's check ended less than [OVERNIGHT_INTERVAL] ago, and not in the future. */
    suspend fun isRecent(): Boolean

    /** Records that the work's check and its queueing ended now. */
    suspend fun mark()
}

/**
 * [CheckEnded] as the time in milliseconds in the file `overnight-check-ended` in noBackupFilesDir,
 * which backups and transfers leave out. A file that can't be read or written counts as no check,
 * which costs one more check and queueing, and queues no video twice. It holds no user data.
 */
internal class FileCheckEnded
@Inject
constructor(
    @ApplicationContext context: Context,
    private val clock: Clock,
    @DownloadDispatcher private val dispatcher: CoroutineDispatcher,
    logger: Logger,
) : CheckEnded {
    private val file = File(context.noBackupFilesDir, "overnight-check-ended")
    private val log = logger.withTag("Overnight")

    override suspend fun isRecent(): Boolean =
        withContext(dispatcher) {
            val ended =
                try {
                    if (file.exists()) file.readText().trim().toLongOrNull() else null
                } catch (_: IOException) {
                    log.warn("Overnight check time not read")
                    null
                }
            ended != null && isRecentCheck(ended, clock.now().toEpochMilliseconds())
        }

    override suspend fun mark() {
        withContext(dispatcher) {
            try {
                file.writeText(clock.now().toEpochMilliseconds().toString())
            } catch (_: IOException) {
                log.warn("Overnight check time not written")
            }
        }
    }
}

/**
 * Whether a check that ended at [endedMillis] belongs to the period of [nowMillis]: less than
 * [OVERNIGHT_INTERVAL] before it. A new period starts 12 hours or more after a run that succeeded,
 * which came after its check. A time after [nowMillis], after a change of the clock, counts as no
 * check.
 */
internal fun isRecentCheck(endedMillis: Long, nowMillis: Long): Boolean =
    endedMillis <= nowMillis && nowMillis - endedMillis < OVERNIGHT_INTERVAL.inWholeMilliseconds

/**
 * The overnight work's WorkManager worker. It runs the check for new videos for the background,
 * queues the inbox's videos that never had a download, deletes the downloads that cleanup says are
 * due, and downloads, and WorkManager stops it when the phone is unplugged or leaves the unmetered
 * network, which cancels what runs. It is a plain job, with no foreground service and no
 * notification. See ADR 0012.
 */
internal class OvernightWorker(
    context: Context,
    params: WorkerParameters,
    private val checker: UploadsChecker,
    private val downloads: AppDownloads,
    private val checkEnded: CheckEnded,
    private val cleanup: Cleanup,
    private val clock: Clock,
    logger: Logger,
) : CoroutineWorker(context, params) {
    private val log = logger.withTag("Overnight")

    override suspend fun doWork(): Result =
        overnightRun(checker, downloads, checkEnded, cleanup, clock.now(), log)
}

/**
 * Records when the night began for cleanup, first of all, so a run stopped during its check still
 * marks it. Then it runs the check, unless the work's own check already ended in this period,
 * queues the inbox's videos that never had a download, only after a check that ran and ended,
 * deletes the downloads that cleanup says are due, counting from [runStart] or the night's first
 * run, and runs the app's own downloads. Every end is a success, so the next period starts 12 hours
 * later, as the background-sync spec says, until #61 adds retries. A cancel, when WorkManager stops
 * the worker, is thrown on, so WorkManager runs the work again once its constraints hold, and that
 * run goes straight to cleanup and the downloads. Nothing else escapes it. See the background-sync
 * and cleanup specs.
 */
internal suspend fun overnightRun(
    checker: UploadsChecker,
    downloads: AppDownloads,
    checkEnded: CheckEnded,
    cleanup: Cleanup,
    runStart: Instant,
    log: Logger,
): ListenableWorker.Result {
    val night = startNight(cleanup, runStart, log)
    if (!checkEnded.isRecent()) {
        checkThenQueue(checker, downloads, checkEnded, log)
    }
    runCleanup(cleanup, night, log)
    runDownloads(downloads, log)
    return ListenableWorker.Result.success()
}

/** The run's start for cleanup, or null, so cleanup deletes nothing, when it can't be had. */
@Suppress("TooGenericExceptionCaught")
private suspend fun startNight(
    cleanup: Cleanup,
    runStart: Instant,
    log: Logger,
): CleanupRun.Overnight? =
    try {
        cleanup.startNight(runStart)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log.warn("Cleanup night failed", error = e)
        null
    }

/** Deletes what cleanup says is due. A failure is logged, and the downloads still run. */
@Suppress("TooGenericExceptionCaught")
private suspend fun runCleanup(cleanup: Cleanup, night: CleanupRun.Overnight?, log: Logger) {
    try {
        cleanup.runOvernight(night)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log.warn("Cleanup failed", error = e)
    }
}

/**
 * Runs the check, and when it ended, however it ended, but not by a stop, queues the inbox's videos
 * and records the time, both under NonCancellable, so a stop can't fall between them.
 */
@Suppress("TooGenericExceptionCaught")
private suspend fun checkThenQueue(
    checker: UploadsChecker,
    downloads: AppDownloads,
    checkEnded: CheckEnded,
    log: Logger,
) {
    log.info("Background check started")
    val ended =
        try {
            val outcome = checker.runInBackground()
            log.info("Background check ended", LogField.state("outcome", outcome))
            // A check that was stopped didn't end, so it queues nothing; its caller's cancel is
            // thrown on here, and a stop while the run goes on leaves the queueing to the next run.
            if (outcome == CheckOutcome.STOPPED) currentCoroutineContext().ensureActive()
            outcome != CheckOutcome.STOPPED
        } catch (e: CancellationException) {
            log.info("Background check stopped")
            throw e
        } catch (e: Exception) {
            log.warn("Background check failed", error = e)
            true
        }
    if (!ended) return
    withContext(NonCancellable) {
        try {
            val queued = downloads.queue()
            log.info("App downloads queued", LogField.count("queued", queued))
        } catch (e: Exception) {
            log.warn("App downloads not queued", error = e)
        }
        checkEnded.mark()
    }
}

/** Runs the app's own downloads, and logs how they ended. */
@Suppress("TooGenericExceptionCaught")
private suspend fun runDownloads(downloads: AppDownloads, log: Logger) {
    try {
        val outcome = downloads.run()
        log.info("App downloads ended", LogField.flag("done", outcome == RunOutcome.DONE))
    } catch (e: CancellationException) {
        log.info("App downloads stopped")
        throw e
    } catch (e: Exception) {
        log.warn("App downloads failed", error = e)
    }
}
