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
import io.github.dewfallapp.core.data.database.ApplicationScope
import io.github.dewfallapp.core.data.subscriptions.UploadsChecker
import io.github.dewfallapp.core.logging.LogField
import io.github.dewfallapp.core.logging.Logger
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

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

/**
 * The overnight work's WorkManager worker. It runs the check for new videos for the background, and
 * WorkManager stops it when the phone is unplugged or leaves the unmetered network, which cancels
 * the check. It is a plain job, with no foreground service and no notification. See ADR 0012.
 */
internal class OvernightWorker(
    context: Context,
    params: WorkerParameters,
    private val checker: UploadsChecker,
    logger: Logger,
) : CoroutineWorker(context, params) {
    private val log = logger.withTag("Overnight")

    override suspend fun doWork(): Result = overnightRun(checker, log)
}

/**
 * Runs the check, and logs how it ended. Every end is a success, so a check that failed waits for
 * the next period, as the background-sync spec says, until #61 adds retries. A cancel, when
 * WorkManager stops the worker, is thrown on, so WorkManager runs the work again once its
 * constraints hold. Nothing else escapes it.
 */
@Suppress("TooGenericExceptionCaught")
internal suspend fun overnightRun(checker: UploadsChecker, log: Logger): ListenableWorker.Result {
    log.info("Background check started")
    try {
        val outcome = checker.runInBackground()
        log.info("Background check ended", LogField.state("outcome", outcome))
    } catch (e: CancellationException) {
        log.info("Background check stopped")
        throw e
    } catch (e: Exception) {
        log.warn("Background check failed", error = e)
    }
    return ListenableWorker.Result.success()
}
