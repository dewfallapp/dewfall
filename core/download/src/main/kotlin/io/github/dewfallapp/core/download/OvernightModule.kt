package io.github.dewfallapp.core.download

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/**
 * Binds the overnight worker's parts: the app's own downloads, which it queues and runs after its
 * check, the time of its last check, and its tries in a row and their schedule. See ADR 0012 and
 * its notes for #60 and #61.
 */
@Module
@InstallIn(SingletonComponent::class)
internal interface OvernightModule {
    @Binds fun bindAppDownloads(downloads: QueueAppDownloads): AppDownloads

    @Binds fun bindCheckEnded(checkEnded: FileCheckEnded): CheckEnded

    @Binds fun bindOvernightTries(tries: FileOvernightTries): OvernightTries

    @Binds fun bindTrySchedule(schedule: WorkManagerTrySchedule): TrySchedule
}
