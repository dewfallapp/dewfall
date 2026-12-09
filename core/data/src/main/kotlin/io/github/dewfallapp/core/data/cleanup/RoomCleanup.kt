package io.github.dewfallapp.core.data.cleanup

import io.github.dewfallapp.core.data.download.DownloadFiles
import io.github.dewfallapp.core.data.download.DownloadFilesDispatcher
import io.github.dewfallapp.core.database.CleanupDao
import io.github.dewfallapp.core.logging.LogField
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.CleanupCutoffs
import io.github.dewfallapp.core.model.CleanupRun
import io.github.dewfallapp.core.model.CleanupSettings
import io.github.dewfallapp.core.model.cleanupCutoffs
import io.github.dewfallapp.core.model.isNightRun
import io.github.dewfallapp.core.model.nightReference
import io.github.dewfallapp.core.model.nightStart
import java.io.IOException
import java.time.LocalDateTime
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** The phone's time zone now. Tests fix it. */
internal fun interface CurrentZone {
    fun now(): ZoneId
}

/**
 * [Cleanup] on the `downloads` table and the downloads' folders. The settings, the held video and
 * the IDs are user data under ADR 0007, so it logs only how many it deleted, and its failures.
 */
@Singleton
internal class RoomCleanup
@Inject
constructor(
    private val settings: CleanupSettingsRepository,
    private val held: HeldVideo,
    private val cleanupDao: CleanupDao,
    private val files: DownloadFiles,
    private val night: CleanupNight,
    private val clock: Clock,
    private val zone: CurrentZone,
    private val lock: CleanupLock,
    @DownloadFilesDispatcher private val filesDispatcher: CoroutineDispatcher,
    logger: Logger,
) : Cleanup {
    private val log = logger.withTag("Cleanup")

    override suspend fun startNight(runStart: Instant): CleanupRun.Overnight? {
        val zone = zone.now()
        val local =
            LocalDateTime.ofInstant(
                java.time.Instant.ofEpochMilli(runStart.toEpochMilliseconds()),
                zone,
            )
        // A day run counts from its own start, so it reads and writes nothing.
        val stored = if (isNightRun(local.toLocalTime())) readNight() else Result.success(null)
        val reference = stored.map { nightReference(it, runStart, zone) }.getOrNull()
        val kept =
            when {
                // An unreadable night deletes nothing this run. The night's earliest start, written
                // here, lets its next runs count again, never deleting more than its first run.
                reference == null -> record(nightStart(runStart, zone))
                reference.recorded -> record(runStart)
                else -> true
            }
        return reference?.takeIf { kept }?.let { CleanupRun.Overnight(it.reference, it.night) }
    }

    /** The night's first night run's start, or a failure when the record can't be read. */
    private suspend fun readNight(): Result<Instant?> =
        try {
            Result.success(night.read())
        } catch (error: IOException) {
            log.warn("Cleanup night not read", error = error)
            Result.failure(error)
        }

    /** Stores [start] as the night's first night run, and says whether it could. */
    private suspend fun record(start: Instant): Boolean =
        try {
            night.write(start)
            true
        } catch (error: IOException) {
            log.warn("Cleanup night not written", error = error)
            false
        }

    override suspend fun runOvernight(night: CleanupRun.Overnight?): Int =
        if (night == null) 0 else deleteDue { cleanupCutoffs(it, night) }

    override suspend fun runRightAway(): Int = deleteDue {
        cleanupCutoffs(it, CleanupRun.RightAway(clock.now()))
    }

    /**
     * Reads the settings, takes [cutoffs] from them, and deletes what is due, under [CleanupLock],
     * so one run at a time, and never while an import writes its settings and merges its marks.
     * Unreadable settings delete nothing.
     */
    private suspend fun deleteDue(
        cutoffs: (CleanupSettings) -> CleanupCutoffs,
    ): Int = lock.withLock {
        val current = settings.settingsForCleanup.first() ?: return@withLock 0
        val due = cutoffs(current)
        if (due.none) return@withLock 0
        // The delete, its folders and the log line finish together, even if the caller is
        // cancelled meanwhile, as "Right away" is by its own delete's change to the table, so no
        // row goes without its folder. A folder left behind after a failed delete or a process
        // that ended goes in the queue runner's sweep.
        withContext(NonCancellable) {
            val removed =
                cleanupDao.removeForCleanup(
                    watchedBefore = due.watchedBefore,
                    unwatchedBefore = due.unwatchedBefore,
                    held = held.video.value?.value,
                )
            if (removed.isNotEmpty()) {
                withContext(filesDispatcher) {
                    for (row in removed) {
                        files.delete(row.folder)
                    }
                }
                log.info("Cleanup deleted downloads", LogField.count("downloads", removed.size))
            }
            removed.size
        }
    }
}
