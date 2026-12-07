package io.github.dewfallapp.core.data.cleanup

import android.content.Context
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import io.github.dewfallapp.core.database.CleanupDao
import io.github.dewfallapp.core.database.DewfallDatabase
import java.io.File
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers

/** The name of the file, in noBackupFilesDir, that keeps the night's first night run. */
private const val CLEANUP_NIGHT_FILE = "cleanup-night"

/**
 * Binds the repository of the cleanup settings and cleanup itself, and provides cleanup's DAO, the
 * file of the night's reference and the phone's time zone. The DAO comes from whichever database
 * Hilt provides, so the emulator tests' in-memory one replaces it too.
 */
@Module
@InstallIn(SingletonComponent::class)
internal interface CleanupModule {
    @Binds
    fun bindCleanupSettings(
        repository: DataStoreCleanupSettingsRepository,
    ): CleanupSettingsRepository

    @Binds fun bindCleanup(cleanup: RoomCleanup): Cleanup

    companion object {
        @Provides
        fun provideCleanupDao(database: DewfallDatabase): CleanupDao = database.cleanupDao()

        @Provides fun provideCurrentZone(): CurrentZone = CurrentZone(ZoneId::systemDefault)

        @Provides
        fun provideCleanupNight(@ApplicationContext context: Context): CleanupNight =
            FileCleanupNight(File(context.noBackupFilesDir, CLEANUP_NIGHT_FILE), Dispatchers.IO)
    }
}
