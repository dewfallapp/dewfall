package io.github.dewfallapp.core.download

import android.app.job.JobParameters
import android.os.Build
import androidx.annotation.RequiresApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext

// The changes of the check alarm, each under DownloadRunState.checkLock, so that a run's own arm
// or cancel and a check's next arm never undo a newer one, as ADR 0010's note on #299 explains.

/**
 * The check alarm's generation now, which a run reads as it starts, on the main thread, without the
 * lock, which another thread may hold across a call to AlarmManager.
 */
internal fun DownloadRunState.checkGenerationNow(): Long = checkGeneration

/**
 * After a run that asked to run again, arms check 0 as a new generation, which replaces any alarm
 * that waits, and says whether AlarmManager took it.
 */
internal fun armCheckAfterRun(backups: BackupJobs, runState: DownloadRunState): Boolean =
    synchronized(runState.checkLock) {
        runState.checkGeneration++
        runState.checkArmedHere = true
        backups.armCheck(0, runState.checkGeneration)
    }

/**
 * After a run that finished the queue, cancels the check alarm, unless it changed since [seen], the
 * generation the run read as it started: then a newer run, or a check, armed it, and that one arms
 * or cancels it again itself.
 */
internal fun cancelCheckAfterRun(backups: BackupJobs, runState: DownloadRunState, seen: Long) {
    synchronized(runState.checkLock) {
        if (runState.checkGeneration == seen) {
            backups.cancelCheck()
            runState.checkGeneration++
            runState.checkArmedHere = true
        }
    }
}

/**
 * Arms check [step] + 1 as a new generation, from check [step], whose alarm carried
 * [alarmGeneration]. It arms nothing and says null while a run of the download jobs is registered,
 * whose own end arms or cancels the alarm, or when this process has armed or cancelled the alarm
 * since that alarm was set, so the newer change stands. Otherwise it says whether AlarmManager took
 * the arm. In a process that has armed or cancelled nothing yet, such as one that Android started
 * for the alarm, it arms.
 */
internal fun armNextCheck(
    backups: BackupJobs,
    runState: DownloadRunState,
    step: Int,
    alarmGeneration: Long,
): Boolean? =
    synchronized(runState.checkLock) {
        val replaced = runState.checkArmedHere && runState.checkGeneration != alarmGeneration
        if (runState.jobRunRegistered || replaced) return@synchronized null
        runState.checkGeneration++
        runState.checkArmedHere = true
        backups.armCheck(step + 1, runState.checkGeneration)
    }

/**
 * Whether a stop of a run of the download jobs with [stopReason] arms the check alarm's first
 * check: every stop but the user's, which paused the queue, and the app's own cancel, after which
 * JobScheduler doesn't reschedule the job and the app's other run, whose own end arms or cancels
 * the check, goes on. Any other stop asks JobScheduler to reschedule the job, which sets no alarm
 * for a backoff, and leaves the backup armed, whose delay alarm Android 17 can lose. Reasons that a
 * later Android adds arm it too. See ADR 0010's note on #307.
 */
@RequiresApi(Build.VERSION_CODES.S)
internal fun armsCheckAfterStop(stopReason: Int): Boolean =
    !isStopByUser(stopReason) && stopReason != JobParameters.STOP_REASON_CANCELLED_BY_APP

/**
 * Runs [run], a run of the download jobs. When a stop cancels it and [armsOnCancel] says so, as
 * onStopJob decided with [armsCheckAfterStop], it arms the check alarm's first check as a new
 * generation with [armCheckAfterRun], on [dispatcher] and not cancellable, as JobRuns.finished does
 * after a run that asks to run again, and calls [notArmed] there when AlarmManager refused it. Then
 * the cancellation goes on: the return from [dispatcher] to the cancelled run throws, so nothing
 * runs after it. A run that returns or throws anything else arms nothing here.
 */
internal suspend fun <T> armingCheckOnStop(
    backups: BackupJobs,
    runState: DownloadRunState,
    dispatcher: CoroutineDispatcher,
    armsOnCancel: () -> Boolean,
    notArmed: () -> Unit,
    run: suspend () -> T,
): T =
    try {
        run()
    } catch (e: CancellationException) {
        if (armsOnCancel()) {
            withContext(dispatcher + NonCancellable) {
                if (!armCheckAfterRun(backups, runState)) notArmed()
            }
        }
        throw e
    }
