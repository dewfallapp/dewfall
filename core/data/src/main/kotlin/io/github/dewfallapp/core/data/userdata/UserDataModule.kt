package io.github.dewfallapp.core.data.userdata

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Qualifier
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers

/** The dispatcher that the export's and import's blocking file work runs on. Tests replace it. */
@Qualifier @Retention(AnnotationRetention.BINARY) annotation class UserDataDispatcher

/** Binds the export and import's repository and the creator of picked files. */
@Module
@InstallIn(SingletonComponent::class)
internal interface UserDataModule {
    @Binds fun bindRepository(repository: FileUserDataRepository): UserDataRepository

    @Binds fun bindCreator(creator: ContentResolverDocumentCreator): DocumentCreator

    companion object {
        @Provides @UserDataDispatcher fun provideDispatcher(): CoroutineDispatcher = Dispatchers.IO
    }
}
