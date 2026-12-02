package io.github.dewfallapp.core.download

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * Binds the overnight worker's parts: the app's own downloads, which it queues and runs after its
 * check, and the time of its last check. See ADR 0012 and its note for #60.
 */
@Module
@InstallIn(SingletonComponent::class)
internal interface OvernightModule {
    @Binds fun bindAppDownloads(downloads: QueueAppDownloads): AppDownloads

    @Binds fun bindCheckEnded(checkEnded: FileCheckEnded): CheckEnded
}
