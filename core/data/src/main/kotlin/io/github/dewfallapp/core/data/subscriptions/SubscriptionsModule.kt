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
 * Binds the repository of the subscribed channels, subscribing with uploads, and the check, and
 * provides the check's progress file and the dispatcher it is read and written on.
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

    companion object {
        @Provides
        @CheckProgressDispatcher
        fun provideProgressDispatcher(): CoroutineDispatcher = Dispatchers.IO

        @Provides
        @Singleton
        fun provideProgress(
            @ApplicationContext context: Context,
            @CheckProgressDispatcher dispatcher: CoroutineDispatcher,
        ): CheckProgress =
            FileCheckProgress(File(context.noBackupFilesDir, CHECK_PROGRESS_FILE), dispatcher)
    }
}
