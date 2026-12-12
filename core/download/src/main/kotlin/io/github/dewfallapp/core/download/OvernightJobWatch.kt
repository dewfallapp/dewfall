package io.github.dewfallapp.core.download

import androidx.work.ListenableWorker
import io.github.dewfallapp.core.logging.LogField
import io.github.dewfallapp.core.logging.Logger
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * How often the overnight watch asks for the work's job: more often than JoblessWorkCheck, so it
 * acts about 4 seconds after the job goes, because a run with no job runs in a cached process,
 * which Android may end or freeze at any time.
 */
internal val OVERNIGHT_JOB_CHECK_EVERY: Duration = 2.seconds

/**
 * When the relaunch sets the work's next run. After the work's first period WorkManager runs it no
 * earlier than 15 minutes after the run's end anyway, so a shorter wait would change nothing.
 */
internal val RELAUNCH_WAIT: Duration = 15.minutes

/**
 * Finds an overnight run that has no JobScheduler job behind it, and sets the work's next run
 * [RELAUNCH_WAIT] from now, once per process. As WorkManager 2.12 starts in a new process, it
 * schedules jobs again, which races the job that started the process, so the work can run with no
 * job at all. Then nothing stops the run when the phone is unplugged or leaves the unmetered
 * network, and if the process ends again, nothing starts the work until the next start of the
 * process. [runWatched] ends such a run, and WorkManager then schedules the work's own job, with
 * its charging and unmetered constraints. See ADR 0012's note for #288.
 */
@Singleton
internal class OvernightJobWatch
@Inject
constructor(
    private val jobs: WorkJobs,
    private val schedule: TrySchedule,
    logger: Logger,
) {
    private val log = logger.withTag("Overnight")

    /** Whether the watch has acted in this process, whether or not the relaunch was set. */
    private val acted = AtomicBoolean(false)

    /** Whether a failed check was logged, so a broken JobScheduler logs once. */
    private val failureLogged = AtomicBoolean(false)

    /**
     * Watches the run of work [workId] for its first [window], asking every [every], and after
     * [JOB_MISSES] misses in a row sets the relaunch, unless the run already settles its try, as
     * [end] decides. Returns whether it set one, so the run must end. It acts at most once per
     * process, so a check that a later WorkManager breaks costs one run's [RELAUNCH_WAIT] per
     * process. It never sets a try's count: the relaunch is no try.
     */
    suspend fun relaunchSet(
        workId: UUID,
        end: RunEnd = RunEnd(),
        window: Duration = JOB_WATCH_FOR,
        every: Duration = OVERNIGHT_JOB_CHECK_EVERY,
    ): Boolean {
        var checksLeft = (window / every).toInt()
        var misses = 0
        while (checksLeft > 0 && !acted.get()) {
            delay(every)
            checksLeft--
            misses = if (hasJob(workId)) 0 else misses + 1
            if (misses >= JOB_MISSES) {
                return end.relaunch { acted.compareAndSet(false, true) && relaunch() }
            }
        }
        return false
    }

    /** Sets the work's next run, and says whether WorkManager applied it. */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun relaunch(): Boolean {
        var failure: Exception? = null
        val set =
            try {
                schedule.set(RELAUNCH_WAIT)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                failure = e
                false
            }
        if (set) {
            log.info(
                "Overnight work had no job, relaunch set",
                LogField.count("minutes", RELAUNCH_WAIT.inWholeMinutes),
            )
        } else {
            log.warn("Overnight work had no job, relaunch not set", error = failure)
        }
        return set
    }

    /** Asks for the job, and counts a check that throws, such as a binder failure, as a job. */
    @Suppress("TooGenericExceptionCaught")
    private fun hasJob(workId: UUID): Boolean =
        try {
            jobs.hasJob(workId)
        } catch (e: Exception) {
            if (failureLogged.compareAndSet(false, true)) {
                log.warn("Overnight job check failed", error = e)
            }
            true
        }
}

/**
 * The one end of an overnight run: the run's own settlement of its try, or the watch's relaunch,
 * whichever comes first, so a run that ends while the relaunch is set neither counts a try nor
 * moves the relaunch's time. A relaunch that wasn't set leaves the settlement to the run.
 */
internal class RunEnd {
    private val lock = Mutex()
    private var settling = false
    private var relaunched = false

    /** Runs [relaunch] unless the run already settles its try, and keeps whether it was set. */
    suspend fun relaunch(relaunch: suspend () -> Boolean): Boolean = lock.withLock {
        if (settling) false else relaunch().also { relaunched = it }
    }

    /** Whether the watch set a relaunch, so the run ends without its later steps. */
    suspend fun relaunched(): Boolean = lock.withLock { relaunched }

    /** Whether the run may settle its try: not once the watch set a relaunch. */
    suspend fun settle(): Boolean = lock.withLock {
        if (!relaunched) settling = true
        !relaunched
    }
}

/**
 * Runs [steps], the overnight run of work [workId], beside [watch]. When the watch sets a relaunch,
 * it cancels the steps, which end as they do at a stop by Android: the check keeps its progress, a
 * download its bytes, and no try is settled. It then returns success, so WorkManager sets the work
 * ENQUEUED and schedules its job for the relaunch's time. Steps that ended before the cancel keep
 * their own result. The steps settle their try only when [RunEnd.settle] lets them, and steps that
 * settle first keep the watch from acting. A stop of the worker itself is thrown on. The watch ends
 * with the steps. [window] and [every] are the watch's, which tests set.
 */
internal suspend fun runWatched(
    workId: UUID,
    watch: OvernightJobWatch,
    window: Duration = JOB_WATCH_FOR,
    every: Duration = OVERNIGHT_JOB_CHECK_EVERY,
    steps: suspend (RunEnd) -> ListenableWorker.Result,
): ListenableWorker.Result = coroutineScope {
    val end = RunEnd()
    val run = async { steps(end) }
    val relaunched = AtomicBoolean(false)
    val watching = launch {
        if (watch.relaunchSet(workId, end, window, every)) {
            relaunched.set(true)
            run.cancel()
        }
    }
    try {
        run.await()
    } catch (e: CancellationException) {
        // A stop of the worker cancels this scope too, so coroutineScope throws it on whatever
        // this returns.
        if (!relaunched.get()) throw e
        ListenableWorker.Result.success()
    } finally {
        watching.cancel()
    }
}
