package io.github.dewfallapp.core.data.storage

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import io.github.dewfallapp.core.data.database.ApplicationScope
import io.github.dewfallapp.core.data.settings.SettingsStore
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.StorageLimit
import java.io.IOException
import javax.inject.Inject
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.retryWhen

/** The settings store's key for the storage limit, the chosen limit's gigabytes. */
internal val STORAGE_LIMIT_GB = intPreferencesKey("storage_limit_gb")

/** How long a read of the settings waits before it tries again after a failure. */
internal val READ_RETRY: Duration = 30.seconds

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
                try {
                    store.edit { it[STORAGE_LIMIT_GB] = limit.gigabytes }
                    log.info("Storage limit changed")
                } catch (error: IOException) {
                    log.warn("Storage limit not saved", error = error)
                }
            }
            .await()
    }

    /**
     * The stored limit, and [whileUnreadable] while the settings can't be read, after which it
     * reads again every [READ_RETRY]. Each collector logs the first failure of each run of
     * failures, and none while they go on.
     */
    private fun reads(whileUnreadable: StorageLimit?): Flow<StorageLimit?> = flow {
        var failing = false
        emitAll(
            store.data
                .map { preferences ->
                    preferences[STORAGE_LIMIT_GB]?.let(StorageLimit::ofGigabytes)
                        ?: StorageLimit.DEFAULT
                }
                .onEach { failing = false }
                .retryWhen { error, _ ->
                    if (error !is IOException) return@retryWhen false
                    if (!failing) {
                        failing = true
                        log.warn(
                            "Settings unreadable, storage limit read again later",
                            error = error,
                        )
                    }
                    emit(whileUnreadable)
                    delay(READ_RETRY)
                    true
                },
        )
    }
        .distinctUntilChanged()
}
