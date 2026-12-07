package io.github.dewfallapp.core.data.cleanup

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.dewfallapp.core.data.database.ApplicationScope
import io.github.dewfallapp.core.data.settings.SettingsStore
import io.github.dewfallapp.core.data.settings.readsWithRetry
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.CleanupSettings
import io.github.dewfallapp.core.model.WatchedCleanup
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** The settings store's key for when watched downloads are deleted, one of [WATCHED_NAMES]. */
internal val DELETE_WATCHED = stringPreferencesKey("delete_watched")

/** The settings store's key for whether unwatched downloads are cleared after two weeks. */
internal val CLEAR_UNWATCHED = booleanPreferencesKey("clear_unwatched")

/**
 * The stored name of each choice. These are fixed, not the enum's names, so renaming a choice in
 * code can't change what a stored file means.
 */
internal val WATCHED_NAMES: Map<WatchedCleanup, String> =
    mapOf(
        WatchedCleanup.NEXT_NIGHT to "next_night",
        WatchedCleanup.RIGHT_AWAY to "right_away",
        WatchedCleanup.AFTER_A_WEEK to "after_a_week",
        WatchedCleanup.NEVER to "never",
    )

/**
 * [CleanupSettingsRepository] in the settings store, under [DELETE_WATCHED] and [CLEAR_UNWATCHED].
 * A read that fails is tried again every 30 seconds, so neither Flow ends at an error, and a
 * warning is logged once for each run of failures. See ADR 0013. There is one for the app, so every
 * screen's writes wait on the same lock.
 */
@Singleton
internal class DataStoreCleanupSettingsRepository
@Inject
constructor(
    @SettingsStore private val store: DataStore<Preferences>,
    @ApplicationScope private val externalScope: CoroutineScope,
    logger: Logger,
) : CleanupSettingsRepository {
    private val log = logger.withTag("Settings")

    /** Holds each write until the one before it has finished, so the last choice is saved last. */
    private val writes = Mutex()

    override val settings: Flow<CleanupSettings> =
        store.readsWithRetry(
            log,
            "Settings unreadable, cleanup settings read again later",
            whileUnreadable = CleanupSettings.DEFAULT,
        ) { preferences ->
            CleanupSettings(
                watched = preferences.watched() ?: WatchedCleanup.DEFAULT,
                clearUnwatched = preferences.clearUnwatched(),
            )
        }

    override val settingsForCleanup: Flow<CleanupSettings?> =
        store.readsWithRetry(
            log,
            "Settings unreadable, cleanup waits for them",
            whileUnreadable = null,
        ) { preferences ->
            preferences.watched()?.let { watched ->
                CleanupSettings(watched = watched, clearUnwatched = preferences.clearUnwatched())
            }
        }

    override suspend fun setWatched(choice: WatchedCleanup) = write {
        it[DELETE_WATCHED] = WATCHED_NAMES.getValue(choice)
    }

    override suspend fun setClearUnwatched(on: Boolean) = write { it[CLEAR_UNWATCHED] = on }

    /**
     * Runs [change] on the store in the app-wide scope and waits for it, logging no value. The
     * write starts in its caller, so it waits for [writes] in the order the calls came, and runs
     * only after the writes asked for before it.
     */
    private suspend fun write(change: (MutablePreferences) -> Unit) {
        externalScope
            .async(start = CoroutineStart.UNDISPATCHED) {
                writes.withLock {
                    try {
                        store.edit(change)
                        log.info("Cleanup setting changed")
                    } catch (error: IOException) {
                        log.warn("Cleanup setting not saved", error = error)
                    }
                }
            }
            .await()
    }

    /** The stored choice: the default when none is stored, and null for a name of no choice. */
    private fun Preferences.watched(): WatchedCleanup? {
        val name = this[DELETE_WATCHED] ?: return WatchedCleanup.DEFAULT
        return WATCHED_NAMES.entries.firstOrNull { it.value == name }?.key
    }

    private fun Preferences.clearUnwatched(): Boolean = this[CLEAR_UNWATCHED] ?: false
}
