package io.github.dewfallapp.core.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.preferencesDataStoreFile
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/** The settings store: one Preferences DataStore for the app's small settings. See ADR 0013. */
@Qualifier @Retention(AnnotationRetention.BINARY) annotation class SettingsStore

/** The dispatcher that the settings store reads and writes its file on. Tests replace it. */
@Qualifier @Retention(AnnotationRetention.BINARY) annotation class SettingsDispatcher

/** The name of the settings store's file, under filesDir/datastore/. */
private const val SETTINGS_FILE = "settings"

/**
 * Provides the settings store, one for the whole app, as DataStore requires: two stores on one file
 * in one process throw. A file that can't be parsed is replaced with empty settings, so the worst
 * case is onboarding once more. See ADR 0013.
 *
 * It is public so that the emulator tests can replace it with a store in a file of their own
 * through Hilt's `@TestInstallIn`, as TestDatabaseModule does with DatabaseModule.
 */
@Module
@InstallIn(SingletonComponent::class)
object SettingsModule {
    @Provides
    @SettingsDispatcher
    fun provideSettingsDispatcher(): CoroutineDispatcher = Dispatchers.IO

    @Provides
    @Singleton
    @SettingsStore
    fun provideSettingsStore(
        @ApplicationContext context: Context,
        @SettingsDispatcher dispatcher: CoroutineDispatcher,
    ): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
            scope = CoroutineScope(dispatcher + SupervisorJob()),
            produceFile = { context.preferencesDataStoreFile(SETTINGS_FILE) },
        )
}
