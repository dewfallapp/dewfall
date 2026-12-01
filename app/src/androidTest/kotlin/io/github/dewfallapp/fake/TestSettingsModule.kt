package io.github.dewfallapp.fake

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import dagger.Module
import dagger.Provides
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import io.github.dewfallapp.core.data.settings.SettingsDispatcher
import io.github.dewfallapp.core.data.settings.SettingsModule
import io.github.dewfallapp.core.data.settings.SettingsStore
import java.io.File
import java.util.UUID
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking

/**
 * The settings store's key for whether onboarding ended, as `:core:data` names it. A test that
 * starts before onboarding ended writes false to it, as OnboardingTest does.
 */
val OnboardingEndedKey = booleanPreferencesKey("onboarding_ended")

/**
 * Replaces SettingsModule in every emulator test with a store in a file of each test's own, in the
 * cache folder, where onboarding has already ended, so the tests start on the inbox as before. Hilt
 * makes new singletons for each test, and DataStore refuses two stores on one file in a process, so
 * each store gets a new file. See docs/testing.md#emulator-tests.
 */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [SettingsModule::class])
object TestSettingsModule {
    @Provides
    @SettingsDispatcher
    fun provideSettingsDispatcher(): CoroutineDispatcher = Dispatchers.IO

    @Provides
    @Singleton
    @SettingsStore
    fun provideSettingsStore(
        @ApplicationContext context: Context,
        @SettingsDispatcher dispatcher: CoroutineDispatcher,
    ): DataStore<Preferences> {
        val file = File(context.cacheDir, "settings-test-${UUID.randomUUID()}.preferences_pb")
        val store =
            PreferenceDataStoreFactory.create(
                scope = CoroutineScope(dispatcher + SupervisorJob()),
                produceFile = { file },
            )
        // Before the store is handed out, so no screen reads it first. The write runs on the
        // store's own dispatcher, so blocking the caller, even on the main thread, can't deadlock.
        runBlocking { store.edit { it[OnboardingEndedKey] = true } }
        return store
    }
}
