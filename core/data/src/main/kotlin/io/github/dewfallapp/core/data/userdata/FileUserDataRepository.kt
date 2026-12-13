package io.github.dewfallapp.core.data.userdata

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import io.github.dewfallapp.core.data.cleanup.CLEAR_UNWATCHED
import io.github.dewfallapp.core.data.cleanup.CleanupLock
import io.github.dewfallapp.core.data.cleanup.CleanupSettingsRepository
import io.github.dewfallapp.core.data.cleanup.CleanupSettingsWrites
import io.github.dewfallapp.core.data.cleanup.DELETE_WATCHED
import io.github.dewfallapp.core.data.cleanup.WATCHED_NAMES
import io.github.dewfallapp.core.data.database.ApplicationScope
import io.github.dewfallapp.core.data.settings.SettingsStore
import io.github.dewfallapp.core.data.storage.STORAGE_LIMIT_GB
import io.github.dewfallapp.core.data.storage.StorageLimitRepository
import io.github.dewfallapp.core.data.subtitles.KEEP_SUBTITLES
import io.github.dewfallapp.core.data.subtitles.RETENTION_NAMES
import io.github.dewfallapp.core.data.subtitles.SubtitleRetentionRepository
import io.github.dewfallapp.core.data.takeout.CancellableStream
import io.github.dewfallapp.core.data.takeout.DocumentOpener
import io.github.dewfallapp.core.database.DownloadDao
import io.github.dewfallapp.core.database.KeptVideoEntity
import io.github.dewfallapp.core.database.SubscriptionRow
import io.github.dewfallapp.core.database.UserDataDao
import io.github.dewfallapp.core.database.UserDataRows
import io.github.dewfallapp.core.database.WatchStateEntity
import io.github.dewfallapp.core.exportfile.ExportFileReader
import io.github.dewfallapp.core.exportfile.ExportFileWriter
import io.github.dewfallapp.core.exportfile.ExportRead
import io.github.dewfallapp.core.exportfile.ExportedChannel
import io.github.dewfallapp.core.exportfile.ExportedKeep
import io.github.dewfallapp.core.exportfile.ExportedSettings
import io.github.dewfallapp.core.exportfile.ExportedWatchState
import io.github.dewfallapp.core.exportfile.UserData
import io.github.dewfallapp.core.logging.LogField
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.ChannelId
import io.github.dewfallapp.core.model.StorageLimit
import io.github.dewfallapp.core.model.VideoId
import java.io.BufferedOutputStream
import java.io.IOException
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext

/**
 * [UserDataRepository] over the database's [UserDataDao], the settings store and the picked file,
 * as docs/architecture.md#the-export-and-import says. The file's reads and writes run on
 * [dispatcher]. The export and the import run in [externalScope], so leaving the screen never cuts
 * one short; reading a picked file runs in the caller's scope, since it changes nothing.
 *
 * The import writes the four settings in one edit of the store, with the keys that
 * StorageLimitRepository, CleanupSettingsRepository and SubtitleRetentionRepository own, so they
 * change together. ADR 0013's notes of December 8 and 13, 2026 record that exception. A version 1
 * file holds no choice of how long subtitles are kept, so its import leaves the phone's. Like a
 * higher limit chosen in Settings, a higher limit from the file ends the wait for space.
 *
 * It logs counts and exception class names only, never a file, an ID, a name or a setting's value.
 * See ADR 0007.
 */
internal class FileUserDataRepository
@Inject
constructor(
    private val dao: UserDataDao,
    private val downloadDao: DownloadDao,
    private val limits: StorageLimitRepository,
    private val cleanup: CleanupSettingsRepository,
    private val retention: SubtitleRetentionRepository,
    private val cleanupLock: CleanupLock,
    private val settingsWrites: CleanupSettingsWrites,
    @SettingsStore private val store: DataStore<Preferences>,
    private val opener: DocumentOpener,
    private val creator: DocumentCreator,
    private val clock: Clock,
    @UserDataDispatcher private val dispatcher: CoroutineDispatcher,
    @ApplicationScope private val externalScope: CoroutineScope,
    logger: Logger,
) : UserDataRepository {
    private val log = logger.withTag("UserData")

    override suspend fun export(file: String): ExportResult =
        externalScope.async { exportNow(file) }.await()

    override suspend fun read(file: String): ImportRead {
        val reading = readOrNull(file) ?: return ImportRead.NotReadable
        return when (reading) {
            is ExportRead.Read -> {
                val data = reading.data
                log.info(
                    "Import file read",
                    LogField.count("channels", data.subscriptions.size),
                    LogField.count("watchStates", data.watchStates.size),
                    LogField.count("kept", data.kept.size),
                    LogField.count("hadDownload", data.hadDownload.size),
                )
                ImportRead.Ready(FilePendingImport(data))
            }
            is ExportRead.Newer -> {
                log.info("Import file is from a newer version")
                ImportRead.Newer
            }
            ExportRead.NotReadable -> {
                log.info("Import file isn't a readable export")
                ImportRead.NotReadable
            }
        }
    }

    override suspend fun import(pending: PendingImport): ImportResult {
        // Only read() makes the pending import that carries the file's data.
        val data = (pending as? FilePendingImport)?.data ?: return ImportResult.FAILED
        return externalScope.async { importNow(data) }.await()
    }

    // A document provider is another app, which may throw any runtime exception, and none must
    // reach the screen.
    @Suppress("TooGenericExceptionCaught")
    private suspend fun exportNow(file: String): ExportResult {
        val data = currentData() ?: return ExportResult.FAILED
        return try {
            withContext(dispatcher) {
                val out = creator.create(file) ?: throw IOException("No stream for the file")
                BufferedOutputStream(out).use { buffered ->
                    ExportFileWriter.write(data, clock.now(), buffered)
                    buffered.flush()
                }
            }
            log.info(
                "Export written",
                LogField.count("channels", data.subscriptions.size),
                LogField.count("watchStates", data.watchStates.size),
                LogField.count("kept", data.kept.size),
                LogField.count("hadDownload", data.hadDownload.size),
            )
            ExportResult.EXPORTED
        } catch (error: CancellationException) {
            // A RuntimeException too, so it is passed on before the catch of those below.
            throw error
        } catch (error: IOException) {
            log.warn("Export couldn't write the file", error = error)
            ExportResult.FAILED
        } catch (error: SecurityException) {
            log.warn("Export couldn't open the file", error = error)
            ExportResult.FAILED
        } catch (error: IllegalArgumentException) {
            log.warn("Export couldn't open the file", error = error)
            ExportResult.FAILED
        } catch (error: RuntimeException) {
            log.warn("Export failed in the file's app", error = error)
            ExportResult.FAILED
        }
    }

    /**
     * The data to export, or null when the settings can't be read, so an export never writes the
     * defaults in place of the user's choices, when the database fails, or when a list is over the
     * reader's entry limit. It runs before the picked file opens, because opening it empties a file
     * that the user picked again.
     */
    private suspend fun currentData(): UserData? {
        val limit = limits.limitForDownloads.first()
        val settings = cleanup.settingsForCleanup.first()
        val keepSubtitles = retention.retentionForDeletion.first()
        if (limit == null || settings == null || keepSubtitles == null) {
            log.warn("Export couldn't read the settings")
            return null
        }
        val exported =
            ExportedSettings(limit, settings.watched, settings.clearUnwatched, keepSubtitles)
        return snapshotOrNull()?.toUserData(exported)?.takeIf { data ->
            ExportFileWriter.fitsEntryLimit(data).also { fits ->
                if (!fits) log.warn("Export has a list over the entry limit")
            }
        }
    }

    /**
     * The database's rows, or null when it fails, such as with a full or damaged disk. A database
     * error must not escape, so this catches anything but cancellation.
     */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun snapshotOrNull(): UserDataRows? =
        try {
            dao.snapshot()
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            log.warn("Export couldn't read the data", error = error)
            null
        }

    /**
     * The file's reading, or null when it couldn't be opened or read. A document provider is
     * another app, which may throw any runtime exception, and none must reach the screen.
     */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun readOrNull(file: String): ExportRead? =
        try {
            withContext(dispatcher) {
                val job = coroutineContext.job
                opener.open(file)?.use { ExportFileReader.read(CancellableStream(it, job)) }
            }
        } catch (error: CancellationException) {
            // A RuntimeException too, so it is passed on before the catch of those below.
            throw error
        } catch (error: IOException) {
            log.warn("Import couldn't read the file", error = error)
            null
        } catch (error: SecurityException) {
            log.warn("Import couldn't open the file", error = error)
            null
        } catch (error: IllegalArgumentException) {
            log.warn("Import couldn't open the file", error = error)
            null
        } catch (error: RuntimeException) {
            log.warn("Import failed in the file's app", error = error)
            null
        }

    /**
     * Writes [data]'s settings, then merges its rows into the database, both under [CleanupLock]. A
     * cleanup run that read the phone's old settings ends before the lock is taken, and a later run
     * reads the file's settings, so cleanup of the imported watched marks always follows the file's
     * choice. The settings write also waits for [CleanupSettingsWrites], so a cleanup choice that
     * the user made before the import is saved first, not over the file's. A failed settings write
     * changes nothing. A failed merge after it keeps the new settings, and importing again finishes
     * the job, because the merge is idempotent.
     */
    private suspend fun importNow(data: UserData): ImportResult {
        val imported = cleanupLock.withLock {
            val raised = settingsWrites.withLock { writeSettings(data.settings) }
            if (raised == true) endSpaceWait(data.settings.storageLimit)
            raised != null && merged(data)
        }
        if (imported) {
            log.info(
                "Import merged",
                LogField.count("channels", data.subscriptions.size),
                LogField.count("watchStates", data.watchStates.size),
                LogField.count("kept", data.kept.size),
                LogField.count("hadDownload", data.hadDownload.size),
            )
        }
        return if (imported) ImportResult.IMPORTED else ImportResult.FAILED
    }

    /**
     * Whether [data] was merged into the database. A database error, such as a full disk, must not
     * escape, so this catches anything but cancellation; the merge's transaction then left no row
     * of the file.
     */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun merged(data: UserData): Boolean =
        try {
            dao.merge(data.toRows())
            true
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            log.warn("Import couldn't save the data", error = error)
            false
        }

    /**
     * Writes [settings] in one edit of the store, the choice of how long subtitles are kept only
     * when the file holds one. Whether the limit is now higher than before, or null when the write
     * failed. A store error must not escape, so this catches anything but cancellation, as [merged]
     * does.
     */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun writeSettings(settings: ExportedSettings): Boolean? =
        try {
            var raised = false
            store.edit {
                val before =
                    it[STORAGE_LIMIT_GB]?.let(StorageLimit::ofGigabytes) ?: StorageLimit.DEFAULT
                raised = settings.storageLimit.bytes > before.bytes
                it[STORAGE_LIMIT_GB] = settings.storageLimit.gigabytes
                it[DELETE_WATCHED] = WATCHED_NAMES.getValue(settings.deleteWatched)
                it[CLEAR_UNWATCHED] = settings.clearUnwatched
                settings.keepSubtitles?.let { keep ->
                    it[KEEP_SUBTITLES] = RETENTION_NAMES.getValue(keep)
                }
            }
            raised
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            log.warn("Import couldn't save the settings", error = error)
            null
        }

    /**
     * Ends the wait for space after a higher limit, as StorageLimitRepository's set does: only a
     * wait whose downloads met a lower limit, or none they could read. The limit is already saved,
     * so a database error is only logged, as there, and SpaceWaitNotice ends the wait later.
     */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun endSpaceWait(limit: StorageLimit) {
        try {
            downloadDao.endSpaceWaitUnder(limit.bytes)
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            log.warn("Wait for space not ended", error = error)
        }
    }
}

/** A read file's data, which only this module can import. */
internal class FilePendingImport(val data: UserData) : PendingImport {
    override val channels: Int = data.subscriptions.size
    override val videos: Int = data.watchStates.size
    override val kept: Int = data.kept.size
}

/**
 * The rows as the file carries them. Every ID in the database was written from a ChannelId or a
 * VideoId, so one that isn't, which only a damaged database could hold, is left out rather than
 * failing the export.
 */
private fun UserDataRows.toUserData(settings: ExportedSettings) =
    UserData(
        subscriptions =
            subscriptions.mapNotNull { row ->
                ChannelId.parseOrNull(row.id)?.let {
                    ExportedChannel(it, row.name, row.subscribedAt)
                }
            },
        watchStates =
            watchStates.mapNotNull { row ->
                VideoId.parseOrNull(row.videoId)?.let {
                    ExportedWatchState(
                        it,
                        row.positionMs.coerceAtLeast(0),
                        row.watchedAt,
                        row.updatedAt,
                    )
                }
            },
        kept =
            kept.mapNotNull { row ->
                VideoId.parseOrNull(row.videoId)?.let { ExportedKeep(it, row.keptAt) }
            },
        hadDownload = hadDownload.mapNotNull(VideoId::parseOrNull),
        settings = settings,
    )

private fun UserData.toRows() =
    UserDataRows(
        subscriptions =
            subscriptions.map { SubscriptionRow(it.id.value, it.name, it.subscribedAt) },
        watchStates =
            watchStates.map {
                WatchStateEntity(it.videoId.value, it.positionMs, it.watchedAt, it.updatedAt)
            },
        kept = kept.map { KeptVideoEntity(it.videoId.value, it.keptAt) },
        hadDownload = hadDownload.map { it.value },
    )
