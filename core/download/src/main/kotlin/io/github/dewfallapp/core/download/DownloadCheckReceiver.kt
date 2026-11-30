package io.github.dewfallapp.core.download

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import io.github.dewfallapp.core.data.database.ApplicationScope
import io.github.dewfallapp.core.data.download.DownloadQueue
import io.github.dewfallapp.core.data.download.hasQueued
import io.github.dewfallapp.core.logging.LogField
import io.github.dewfallapp.core.logging.Logger
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock

/**
 * Gets the check alarm that a run of the queue's jobs arms when it asks to run again, on Android 14
 * and later, and runs [checkBackoffs]. JobScheduler sets no alarm for a rescheduled job's backoff,
 * and on Android 17 another app's job can replace one that it set, so the app's own alarm makes it
 * start the job once its backoff has passed. It reads the queue, and sends nothing and writes no
 * file or row itself; the coordinating session accepted it for the maintainer on December 1, 2026,
 * as ADR 0010's note on #299 records. Only AlarmManager sends to it, through the app's own
 * PendingIntent, because it isn't exported.
 */
class DownloadCheckReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val parts = EntryPointAccessors.fromApplication(context, CheckParts::class.java)
        val step = intent.getIntExtra(CHECK_STEP, 0)
        val generation = intent.getLongExtra(CHECK_GENERATION, -1L)
        // goAsync keeps the process for the check, which reads the database.
        val pending = goAsync()
        parts.scope().launch {
            try {
                val runState = parts.runState()
                val backups = parts.backups()
                checkBackoffs(
                    backups,
                    step,
                    waits = { parts.queue().hasQueued() },
                    armNext = {
                        val running = runState.mutex.withLock { runState.phase == RunPhase.RUNNING }
                        if (running) null else armNextCheck(backups, runState, step, generation)
                    },
                    logger = parts.logger(),
                )
            } finally {
                pending.finish()
            }
        }
    }
}

/**
 * Check [step] of the check alarm. While a download [waits] and job 54 or a backup is scheduled, it
 * arms the next check with [armNext], which arms nothing and says null while a run is running or
 * registered, whose own end arms or cancels the check, or when a newer arm replaced this check's
 * alarm. Then it nudges JobScheduler, which starts every job whose delay has passed. It arms first
 * because the nudge can start job 54 at once, and that run's own arm must win. When the check of
 * the queue fails, it arms the next check anyway, so the download isn't left waiting.
 */
@Suppress("TooGenericExceptionCaught")
internal suspend fun checkBackoffs(
    backups: BackupJobs,
    step: Int,
    waits: suspend () -> Boolean,
    armNext: suspend () -> Boolean?,
    logger: Logger,
) {
    val log = logger.withTag("Downloads")
    log.info("Download check ran", LogField.count("step", step))
    val again =
        try {
            (backups.queueJobScheduled() || backups.anyScheduled()) && waits()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.warn("Download check failed", error = e)
            true
        }
    if (again && armNext() == false) log.warn("Download check not armed")
    if (!backups.nudge()) log.warn("Download nudge failed")
}

/** What DownloadCheckReceiver needs, which Android makes without Hilt's help. */
@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface CheckParts {
    fun backups(): BackupJobs

    fun queue(): DownloadQueue

    fun runState(): DownloadRunState

    @ApplicationScope fun scope(): CoroutineScope

    fun logger(): Logger
}
