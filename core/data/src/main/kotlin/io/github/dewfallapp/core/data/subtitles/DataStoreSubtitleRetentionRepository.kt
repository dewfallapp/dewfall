package io.github.dewfallapp.core.data.subtitles

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import io.github.dewfallapp.core.data.cleanup.CleanupSettingsWrites
import io.github.dewfallapp.core.data.database.ApplicationScope
import io.github.dewfallapp.core.data.settings.SettingsStore
import io.github.dewfallapp.core.data.settings.readsWithRetry
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.SubtitleRetention
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow

/** The settings store's key for how long subtitles are kept, one of [RETENTION_NAMES]. */
internal val KEEP_SUBTITLES = stringPreferencesKey("keep_subtitles")

/**
 * The stored name of each choice. These are fixed, not the enum's names, so renaming a choice in
 * code can't change what a stored file means.
 */
internal val RETENTION_NAMES: Map<SubtitleRetention, String> =
    mapOf(
        SubtitleRetention.THREE_MONTHS to "three_months",
        SubtitleRetention.SIX_MONTHS to "six_months",
        SubtitleRetention.ONE_YEAR to "one_year",
        SubtitleRetention.FOREVER to "forever",
    )

/**
 * [SubtitleRetentionRepository] in the settings store, under [KEEP_SUBTITLES]. A read that fails is
 * tried again every 30 seconds, so neither Flow ends at an error, and a warning is logged once for
 * each run of failures. See ADR 0013. Its writes wait on [CleanupSettingsWrites], the lock that an
 * import's write of the settings waits on too, so the last choice is saved last.
 */
@Singleton
internal class DataStoreSubtitleRetentionRepository
@Inject
constructor(
    @SettingsStore private val store: DataStore<Preferences>,
    @ApplicationScope private val externalScope: CoroutineScope,
    logger: Logger,
    private val writes: CleanupSettingsWrites,
) : SubtitleRetentionRepository {
    private val log = logger.withTag("Settings")

    override val retention: Flow<SubtitleRetention> =
        store.readsWithRetry(
            log,
            "Settings unreadable, subtitle setting read again later",
            whileUnreadable = SubtitleRetention.DEFAULT,
        ) { preferences ->
            preferences.retention() ?: SubtitleRetention.DEFAULT
        }

    override val retentionForDeletion: Flow<SubtitleRetention?> =
        store.readsWithRetry(
            log,
            "Settings unreadable, subtitle deletion waits for them",
            whileUnreadable = null,
        ) { preferences ->
            preferences.retention()
        }

    /**
     * Saves [choice] in the app-wide scope and waits for it, logging no value. The write starts in
     * its caller, so it waits for [writes] in the order the calls came, and runs only after the
     * writes asked for before it, an import's included.
     */
    override suspend fun setRetention(choice: SubtitleRetention) {
        externalScope
            .async(start = CoroutineStart.UNDISPATCHED) {
                writes.withLock {
                    try {
                        store.edit { it[KEEP_SUBTITLES] = RETENTION_NAMES.getValue(choice) }
                        log.info("Subtitle setting changed")
                    } catch (error: IOException) {
                        log.warn("Subtitle setting not saved", error = error)
                    }
                }
            }
            .await()
    }
}

/** The stored choice: the default when none is stored, and null for a name of no choice. */
internal fun Preferences.retention(): SubtitleRetention? {
    val name = this[KEEP_SUBTITLES] ?: return SubtitleRetention.DEFAULT
    return retentionOf(name)
}

/** The choice whose stored name is [name], or null for a name of no choice. */
internal fun retentionOf(name: String): SubtitleRetention? =
    RETENTION_NAMES.entries.firstOrNull { it.value == name }?.key
