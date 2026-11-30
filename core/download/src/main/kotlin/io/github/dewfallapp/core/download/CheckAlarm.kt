package io.github.dewfallapp.core.download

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
