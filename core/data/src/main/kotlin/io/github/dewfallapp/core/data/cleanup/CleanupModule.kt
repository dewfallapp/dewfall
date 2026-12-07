package io.github.dewfallapp.core.data.cleanup

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Binds the repository of the cleanup settings. */
@Module
@InstallIn(SingletonComponent::class)
internal interface CleanupModule {
    @Binds
    fun bindCleanupSettings(
        repository: DataStoreCleanupSettingsRepository,
    ): CleanupSettingsRepository
}
