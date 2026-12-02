package io.github.dewfallapp.core.data.storage

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Binds the repository of the storage limit. */
@Module
@InstallIn(SingletonComponent::class)
internal interface StorageLimitModule {
    @Binds fun bindStorageLimit(repository: DataStoreStorageLimitRepository): StorageLimitRepository
}
