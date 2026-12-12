package io.github.dewfallapp.core.data.storage

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import io.github.dewfallapp.core.data.database.ApplicationScope
import io.github.dewfallapp.core.data.settings.SETTINGS_READ_RETRY
import io.github.dewfallapp.core.data.settings.SettingsStore
import io.github.dewfallapp.core.data.settings.readsWithRetry
import io.github.dewfallapp.core.database.DownloadDao
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.StorageLimit
import java.io.IOException
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** The settings store's key for the storage limit, the chosen limit's gigabytes. */
internal val STORAGE_LIMIT_GB = intPreferencesKey("storage_limit_gb")

/** How long a read of the storage limit waits before it tries again after a failure. */
internal val READ_RETRY: Duration = SETTINGS_READ_RETRY

/**
 * [StorageLimitRepository] in the settings store, under [STORAGE_LIMIT_GB]. A missing key, or a
 * number that matches no choice, is the default. A read that fails is tried again every
 * [READ_RETRY], so neither Flow ends at an error, and a warning is logged once for each run of
 * failures. See ADR 0013.
 */
internal class DataStoreStorageLimitRepository
@Inject
constructor(
    @SettingsStore private val store: DataStore<Preferences>,
    @ApplicationScope private val externalScope: CoroutineScope,
    private val downloadDao: DownloadDao,
    logger: Logger,
) : StorageLimitRepository {
    private val log = logger.withTag("Settings")

    override val limit: Flow<StorageLimit> =
        reads(whileUnreadable = StorageLimit.DEFAULT).map {
            it ?: StorageLimit.DEFAULT
        }

    override val limitForDownloads: Flow<StorageLimit?> = reads(whileUnreadable = null)

    override suspend fun set(limit: StorageLimit) {
        externalScope
            .async {
                var raised = false
                try {
                    store.edit {
                        val before =
                            it[STORAGE_LIMIT_GB]?.let(StorageLimit::ofGigabytes)
                                ?: StorageLimit.DEFAULT
                        raised = limit.bytes > before.bytes
                        it[STORAGE_LIMIT_GB] = limit.gigabytes
                    }
                    log.info("Storage limit changed")
                } catch (error: IOException) {
                    log.warn("Storage limit not saved", error = error)
                    return@async
                }
                if (raised) endSpaceWait(limit)
            }
            .await()
    }

    /**
     * Ends the wait for space after a higher limit, which may make room, when the wait's downloads
     * met a lower one or none they could read. Unlike the write above, which can fail only with
     * IOException, this catches any Exception but cancellation, because a database error must not
     * escape [set], which throws nothing but its caller's cancellation. When this fails, a wait
     * whose downloads met a limit they could read no longer holds under the new limit, so
     * SpaceWaitNotice ends it later, with no second raise. A wait whose downloads met no limit they
     * could read goes on until the downloads spec's other events end it.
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

    /** The stored limit, and [whileUnreadable] while the settings can't be read. */
    private fun reads(whileUnreadable: StorageLimit?): Flow<StorageLimit?> =
        store.readsWithRetry(
            log,
            "Settings unreadable, storage limit read again later",
            whileUnreadable,
        ) { preferences ->
            preferences[STORAGE_LIMIT_GB]?.let(StorageLimit::ofGigabytes) ?: StorageLimit.DEFAULT
        }
}
