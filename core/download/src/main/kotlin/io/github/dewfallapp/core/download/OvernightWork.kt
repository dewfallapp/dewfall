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
import io.github.dewfallapp.core.data.subtitles.OldSubtitles
import io.github.dewfallapp.core.data.subtitles.SubtitleSaves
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
import kotlin.time.Duration.Companion.minutes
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

/** How long the overnight work waits before its first try after a run that asks for one. */
internal val OVERNIGHT_FIRST_WAIT: Duration = 15.minutes

/** The overnight work's tries in a row, before it waits for its next period. */
internal const val OVERNIGHT_TRIES = 5

/**
 * The wait before try [number], from 1 to [OVERNIGHT_TRIES]: [OVERNIGHT_FIRST_WAIT], doubled at
 * each next try, so 15 minutes, 30 minutes, 1 hour, 2 hours and 4 hours.
 */
internal fun tryWait(number: Int): Duration = OVERNIGHT_FIRST_WAIT * (1 shl (number - 1))

/**
 * The overnight work's request: every [OVERNIGHT_INTERVAL], with no flex, first after
 * [OVERNIGHT_FIRST_DELAY], and only on an unmetered network while the phone charges, as AGENTS.md
 * asks of work the app starts by itself. See ADR 0012.
 */
internal fun overnightRequest(): PeriodicWorkRequest = overnightRequestBuilder().build()

/**
 * The overnight work's request with its next run at [atMillis], since the epoch, for a try. An
 * UPDATE with it keeps the work's interval, constraints and period, and the override wins over both
 * the interval and the backoff once, as PeriodicWorkRequest.Builder.setNextScheduleTimeOverride
 * says. After the work's first period WorkManager runs it no earlier than 15 minutes after the
 * period started. See ADR 0012's note for #61.
 */
internal fun tryRequest(atMillis: Long): PeriodicWorkRequest =
    overnightRequestBuilder().setNextScheduleTimeOverride(atMillis).build()

private fun overnightRequestBuilder(): PeriodicWorkRequest.Builder =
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
    suspend fun run(): AppRunOutcome

    /** The count of subtitle saves that [SubtitleSaves.youTubeFailures] gives. */
    fun subtitleFailures(): Int

    /**
     * Tries the waiting subtitle saves again, as [SubtitleSaves.retryWaiting] does, for the run
     * that started when [subtitleFailures] was [failuresAtStart].
     */
    suspend fun retrySubtitles(failuresAtStart: Int)

    /**
     * Deletes the subtitles that are old for the run that started at [runStart], as
     * [OldSubtitles.deleteOld] does, and returns how many videos' records it deleted.
     */
    suspend fun deleteOldSubtitles(runStart: Instant): Int
}

/**
 * [AppDownloads] over the queue, the runner, the subtitle saves and the deletion of old subtitles.
 * Each run gets a new progress notice, so a swipe in one run never hides the next run's
 * notification.
 */
internal class QueueAppDownloads
@Inject
constructor(
    private val queue: AppDownloadQueue,
    private val runner: DownloadRunner,
    private val progress: OvernightProgressFactory,
    private val subtitles: SubtitleSaves,
    private val oldSubtitles: OldSubtitles,
) : AppDownloads {
    override suspend fun queue(): Int = queue.queueForApp()

    override suspend fun run(): AppRunOutcome = runner.runForApp(progress.create())

    override fun subtitleFailures(): Int = subtitles.youTubeFailures()

    override suspend fun retrySubtitles(failuresAtStart: Int) =
        subtitles.retryWaiting(failuresAtStart)

    override suspend fun deleteOldSubtitles(runStart: Instant): Int =
        oldSubtitles.deleteOld(runStart)
}

/**
 * When the overnight work's own check last went through every channel without failing and queued
 * its videos, so a run that Android ended during the downloads, or a try, goes straight back to
 * them. A seam for the worker's tests.
 */
internal interface CheckEnded {
    /** Whether the work's check ended less than [OVERNIGHT_INTERVAL] ago, and not in the future. */
    suspend fun isRecent(): Boolean

    /** Records that the work's check finished and its queueing ended now. */
    suspend fun mark()
}

/**
 * [CheckEnded] as the time in milliseconds in the file `overnight-check-ended` in noBackupFilesDir,
 * which backups and transfers leave out. A file that can't be read or written counts as no check,
 * which costs one more check and queueing at the next run or try, so up to [OVERNIGHT_TRIES] more
 * in a period, and queues no video twice. It holds no user data.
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

/** The overnight work's tries in a row so far. A seam for the worker's tests. */
internal interface OvernightTries {
    /** The tries in a row so far, from 0 to [OVERNIGHT_TRIES], or null when it can't be read. */
    suspend fun read(): Int?

    /** Records [count] tries in a row, and says whether it could. */
    suspend fun write(count: Int): Boolean
}

/**
 * [OvernightTries] as a number in the file `overnight-tries` in noBackupFilesDir, which backups and
 * transfers leave out. No file is 0. A file that can't be read, or holds anything but a count from
 * 0 to [OVERNIGHT_TRIES], is null. It holds no user data.
 */
internal class FileOvernightTries(
    private val file: File,
    private val dispatcher: CoroutineDispatcher,
) : OvernightTries {
    @Inject
    constructor(
        @ApplicationContext context: Context,
        @DownloadDispatcher dispatcher: CoroutineDispatcher,
    ) : this(File(context.noBackupFilesDir, "overnight-tries"), dispatcher)

    override suspend fun read(): Int? =
        withContext(dispatcher) {
            try {
                if (file.exists()) {
                    file.readText().trim().toIntOrNull()?.takeIf { it in 0..OVERNIGHT_TRIES }
                } else {
                    0
                }
            } catch (_: IOException) {
                null
            }
        }

    override suspend fun write(count: Int): Boolean =
        withContext(dispatcher) {
            try {
                file.writeText(count.toString())
                true
            } catch (_: IOException) {
                false
            }
        }
}

/** Sets the overnight work's next run. A seam for the worker's tests. */
internal fun interface TrySchedule {
    /** Sets the overnight work's next run [wait] from now, and says whether WorkManager did. */
    suspend fun set(wait: Duration): Boolean
}

/**
 * [TrySchedule] through WorkManager: an UPDATE of the unique work [OVERNIGHT_WORK_NAME] with
 * [tryRequest]. On the running work, WorkManager keeps its state, run count and period, and the new
 * time applies after the run ends. It also starts a new generation, so the work's JobScheduler job
 * gets a new ID. See ADR 0012's note for #61.
 */
internal class WorkManagerTrySchedule
@Inject
constructor(private val enqueue: PeriodicEnqueue, private val clock: Clock) : TrySchedule {
    override suspend fun set(wait: Duration): Boolean {
        val at = clock.now().toEpochMilliseconds() + wait.inWholeMilliseconds
        return enqueue.enqueue(
            OVERNIGHT_WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            tryRequest(at),
        )
    }
}

/** How the run's check went, for the decision on a try. */
internal enum class CheckStep {
    /** The check went through every channel without failing. */
    FINISHED,

    /** The check failed, so it doesn't count, and a try goes on with it. */
    FAILED,

    /** The check stopped while the run went on, so it neither counts nor asks for a try. */
    STOPPED,

    /** The work's own check already finished in this period. */
    SKIPPED,
}

/**
 * Decides, at the end of a run, whether the overnight work tries again, as the background-sync
 * spec's "The app's overnight work tries again with a growing wait" and "The app's tries stop after
 * five in a row" say, and sets the try.
 */
internal class NextTry
@Inject
constructor(private val tries: OvernightTries, private val schedule: TrySchedule) {
    /**
     * Settles a run whose check went as [check] and whose downloads ended as [downloads], or threw
     * when null. A download that found no room or that YouTube blocked ends the night, even after a
     * failed check. Otherwise a failed check, a waiting download or a run that threw asks for a
     * try, and anything else starts the count again.
     */
    suspend fun settle(check: CheckStep, downloads: AppRunOutcome?, log: Logger) {
        val endsNight = downloads == AppRunOutcome.NO_ROOM || downloads == AppRunOutcome.YOUTUBE
        val asks =
            check == CheckStep.FAILED || downloads == AppRunOutcome.WAITING || downloads == null
        val number = if (endsNight || !asks) null else nextNumber(log)
        if (number == null) startAgain(log) else setTry(number, log)
    }

    /** The next try's number, or null when the tries are used up. */
    private suspend fun nextNumber(log: Logger): Int? {
        val done = tries.read()
        if (done == null) log.warn("Overnight tries not read")
        // A count that can't be read counts as the limit, so a broken file never tries forever.
        return if (done == null || done >= OVERNIGHT_TRIES) {
            log.info("Overnight tries used up")
            null
        } else {
            done + 1
        }
    }

    /**
     * Records try [number] and sets it. The count is written first, so a try never runs with a
     * count that didn't grow. A try that WorkManager doesn't set, or whose UPDATE throws, leaves
     * the work's period as it was, so the count starts again.
     */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun setTry(number: Int, log: Logger) {
        if (!tries.write(number)) {
            log.warn("Overnight tries not written")
            return
        }
        val wait = tryWait(number)
        var failure: Exception? = null
        val set =
            try {
                schedule.set(wait)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failure = e
                false
            }
        if (set) {
            log.info(
                "Overnight try set",
                LogField.count("try", number),
                LogField.count("minutes", wait.inWholeMinutes),
            )
        } else {
            log.warn("Overnight try not set", error = failure)
            startAgain(log)
        }
    }

    private suspend fun startAgain(log: Logger) {
        if (!tries.write(0)) log.warn("Overnight tries not written")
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
 * due and the subtitles that are old, and downloads, and WorkManager stops it when the phone is
 * unplugged or leaves the unmetered network, which cancels what runs. It is a plain job, with no
 * foreground service and no notification. [jobWatch] ends a run that has no JobScheduler job, after
 * WorkManager's race at a new process's start. See ADR 0012 and its note for #288.
 */
internal class OvernightWorker(
    context: Context,
    params: WorkerParameters,
    private val checker: UploadsChecker,
    private val downloads: AppDownloads,
    private val checkEnded: CheckEnded,
    private val cleanup: Cleanup,
    private val clock: Clock,
    private val nextTry: NextTry,
    private val jobWatch: OvernightJobWatch,
    logger: Logger,
) : CoroutineWorker(context, params) {
    private val log = logger.withTag("Overnight")

    override suspend fun doWork(): Result =
        runWatched(id, jobWatch) { end ->
            overnightRun(checker, downloads, checkEnded, cleanup, clock.now(), nextTry, log, end)
        }
}

/**
 * Reads the count of failed subtitle saves, first of all, so the step at the end sees each save
 * that failed during the run. Records when the night began for cleanup, before the check, so a run
 * stopped during its check still marks it. Then it runs the check, unless the work's own check
 * already finished in this period, queues the inbox's videos that never had a download, only after
 * a check that ran and ended, deletes the downloads that cleanup says are due, counting from
 * [runStart] or the night's first run, deletes the subtitles that are old for [runStart], whose
 * failure is only logged, runs the app's own downloads, and tries the waiting subtitle saves again,
 * unless YouTube blocked the downloads, [end] went to the relaunch, or a subtitle save failed
 * during the run because nothing from YouTube loads; that step counts toward no try, and its
 * failure is only logged. Then [nextTry] decides whether the work tries again soon; a cleanup that
 * fails asks for no try, and so does a run whose [end] went to the #288 relaunch, which already set
 * the next run. Every end is a success, so WorkManager's own backoff never counts, and a try moves
 * the next run instead. A cancel, when WorkManager stops the worker, is thrown on and asks for no
 * try, so WorkManager runs the work again once its constraints hold, and that run goes on where
 * this one stopped. Nothing else escapes it. See the background-sync and cleanup specs and ADR
 * 0012's note for #61.
 */
internal suspend fun overnightRun(
    checker: UploadsChecker,
    downloads: AppDownloads,
    checkEnded: CheckEnded,
    cleanup: Cleanup,
    runStart: Instant,
    nextTry: NextTry,
    log: Logger,
    end: RunEnd = RunEnd(),
): ListenableWorker.Result {
    val failuresAtStart = downloads.subtitleFailures()
    val night = startNight(cleanup, runStart, log)
    val check =
        if (checkEnded.isRecent()) {
            CheckStep.SKIPPED
        } else {
            checkThenQueue(checker, downloads, checkEnded, log)
        }
    runCleanup(cleanup, night, log)
    deleteOldSubtitles(downloads, runStart, log)
    val outcome = runDownloads(downloads, log)
    // A stop that came after the downloads ended is thrown on too, and asks for nothing.
    currentCoroutineContext().ensureActive()
    // A YouTube block ends the night, and a run that the watch relaunches ends, so neither sends a
    // subtitle save's requests. The step itself sends nothing after a subtitle save that failed
    // during the run because nothing from YouTube loads.
    if (outcome != AppRunOutcome.YOUTUBE && !end.relaunched()) {
        retrySubtitles(downloads, failuresAtStart, log)
    }
    settleTries(nextTry, check, outcome, end, log)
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
 * Settles the run's try in NonCancellable, so nothing that throws there fails the work, unless
 * [end] went to the relaunch.
 */
@Suppress("TooGenericExceptionCaught")
private suspend fun settleTries(
    nextTry: NextTry,
    check: CheckStep,
    outcome: AppRunOutcome?,
    end: RunEnd,
    log: Logger,
) {
    withContext(NonCancellable) {
        if (!end.settle()) return@withContext
        try {
            nextTry.settle(check, outcome, log)
        } catch (e: Exception) {
            log.warn("Overnight try failed", error = e)
        }
    }
}

/**
 * Runs the check, and when it ended, however it ended, but not by a stop, queues the inbox's
 * videos, under NonCancellable, so a stop can't fall between the check's end and the queueing. Only
 * a check that finished records the time, so a failed one goes on at the next try.
 */
@Suppress("TooGenericExceptionCaught")
private suspend fun checkThenQueue(
    checker: UploadsChecker,
    downloads: AppDownloads,
    checkEnded: CheckEnded,
    log: Logger,
): CheckStep {
    log.info("Background check started")
    val step =
        try {
            val outcome = checker.runInBackground()
            log.info("Background check ended", LogField.state("outcome", outcome))
            // A check that was stopped didn't end, so it queues nothing; its caller's cancel is
            // thrown on here, and a stop while the run goes on leaves the queueing to the next run.
            if (outcome == CheckOutcome.STOPPED) currentCoroutineContext().ensureActive()
            when (outcome) {
                CheckOutcome.FINISHED -> CheckStep.FINISHED
                CheckOutcome.STOPPED -> CheckStep.STOPPED
                CheckOutcome.CANT_REACH_YOUTUBE,
                CheckOutcome.YOUTUBE_NOT_LOADING,
                CheckOutcome.PHONE_FAILED -> CheckStep.FAILED
            }
        } catch (e: CancellationException) {
            log.info("Background check stopped")
            throw e
        } catch (e: Exception) {
            log.warn("Background check failed", error = e)
            CheckStep.FAILED
        }
    if (step == CheckStep.STOPPED) return step
    withContext(NonCancellable) {
        try {
            val queued = downloads.queue()
            log.info("App downloads queued", LogField.count("queued", queued))
        } catch (e: Exception) {
            log.warn("App downloads not queued", error = e)
        }
        if (step == CheckStep.FINISHED) checkEnded.mark()
    }
    return step
}

/** Runs the app's own downloads, logs how they ended, and returns it, or null when they threw. */
@Suppress("TooGenericExceptionCaught")
private suspend fun runDownloads(downloads: AppDownloads, log: Logger): AppRunOutcome? =
    try {
        val outcome = downloads.run()
        log.info("App downloads ended", LogField.state("outcome", outcome))
        outcome
    } catch (e: CancellationException) {
        log.info("App downloads stopped")
        throw e
    } catch (e: Exception) {
        log.warn("App downloads failed", error = e)
        null
    }
