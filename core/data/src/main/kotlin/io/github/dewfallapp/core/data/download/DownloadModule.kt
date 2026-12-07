package io.github.dewfallapp.core.data.download

import android.content.Context
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/**
 * The dispatcher that the repository deletes a removed download's files on, and that
 * PlayableDownloads checks a finished download's files on, because both block. Tests replace it.
 */
@Qualifier @Retention(AnnotationRetention.BINARY) internal annotation class DownloadFilesDispatcher

/**
 * Binds the downloads' repository, queue, folders, playable files' lookup, room under the storage
 * limit and record of the wait for space, and provides where their files live and the dispatcher
 * that deletes and checks them. DownloadScheduler is bound in `:core:download`, which runs the
 * queue.
 */
@Module
@InstallIn(SingletonComponent::class)
internal interface DownloadModule {
    @Binds fun bindDownloads(repository: RoomDownloadsRepository): DownloadsRepository

    @Binds fun bindQueue(queue: RoomDownloadQueue): DownloadQueue

    @Binds fun bindAppQueue(queue: RoomAppDownloadQueue): AppDownloadQueue

    @Binds fun bindFolders(folders: RoomDownloadFolders): DownloadFolders

    @Binds fun bindFolderNames(names: RandomFolderNames): FolderNames

    @Binds fun bindPlayable(playable: RoomPlayableDownloads): PlayableDownloads

    @Binds fun bindSpace(space: LimitedDownloadSpace): DownloadSpace

    @Binds fun bindSpaceWait(record: RoomSpaceWaitRecord): SpaceWaitRecord

    companion object {
        @Provides
        @DownloadFilesDispatcher
        fun provideFilesDispatcher(): CoroutineDispatcher = Dispatchers.IO

        @Provides
        @Singleton
        fun provideDownloadFiles(@ApplicationContext context: Context): DownloadFiles =
            downloadFiles(context)
    }
}
