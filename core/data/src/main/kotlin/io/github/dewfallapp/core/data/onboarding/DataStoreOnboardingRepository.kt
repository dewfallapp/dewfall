package io.github.dewfallapp.core.data.onboarding

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import io.github.dewfallapp.core.data.database.ApplicationScope
import io.github.dewfallapp.core.data.settings.SettingsStore
import io.github.dewfallapp.core.logging.Logger
import java.io.IOException
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** The settings store's key for whether onboarding ended. */
internal val ONBOARDING_ENDED = booleanPreferencesKey("onboarding_ended")

/** [OnboardingRepository] in the settings store. See ADR 0013. */
internal class DataStoreOnboardingRepository
@Inject
constructor(
    @SettingsStore private val store: DataStore<Preferences>,
    @ApplicationScope private val externalScope: CoroutineScope,
    logger: Logger,
) : OnboardingRepository {
    private val log = logger.withTag("Onboarding")

    override val ended: Flow<Boolean> =
        store.data
            .catch { error ->
                if (error !is IOException) throw error
                log.warn("Settings unreadable, onboarding counts as not ended", error = error)
                emit(emptyPreferences())
            }
            .map { it[ONBOARDING_ENDED] == true }
            .distinctUntilChanged()

    override suspend fun end() {
        externalScope
            .async {
                try {
                    store.edit { it[ONBOARDING_ENDED] = true }
                    log.info("Onboarding ended")
                } catch (error: IOException) {
                    log.warn("Onboarding end not saved", error = error)
                }
            }
            .await()
    }
}
