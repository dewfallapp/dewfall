package io.github.dewfallapp.core.data.subscriptions

import android.content.Context
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.io.File
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/**
 * Binds the repository of the subscribed channels, subscribing with uploads, the check and the
 * channel pictures' keeper, and provides the check's progress file, the pictures' folder and the
 * dispatchers they are read and written on. ChannelPictureSaver is bound in `:core:download`, where
 * the image request lives.
 */
@Module
@InstallIn(SingletonComponent::class)
internal interface SubscriptionsModule {
    @Binds fun bindSubscriptions(repository: RoomSubscriptionsRepository): SubscriptionsRepository

    @Binds
    fun bindSubscribeWithUploads(
        subscribe: RepositoriesSubscribeWithUploads,
    ): SubscribeWithUploads

    @Binds fun bindUploadsChecker(checker: RepositoriesUploadsChecker): UploadsChecker

    @Binds fun bindChannelPictures(pictures: RoomChannelPictures): ChannelPictures

    companion object {
        @Provides
        @CheckProgressDispatcher
        fun provideProgressDispatcher(): CoroutineDispatcher = Dispatchers.IO

        @Provides
        @ChannelPicturesDispatcher
        fun providePicturesDispatcher(): CoroutineDispatcher = Dispatchers.IO

        @Provides
        @Singleton
        fun provideChannelPictureFiles(@ApplicationContext context: Context): ChannelPictureFiles =
            channelPictureFiles(context)

        @Provides
        @Singleton
        fun provideProgress(
            @ApplicationContext context: Context,
            @CheckProgressDispatcher dispatcher: CoroutineDispatcher,
        ): CheckProgress =
            FileCheckProgress(File(context.noBackupFilesDir, CHECK_PROGRESS_FILE), dispatcher)
    }
}
