package io.github.dewfallapp.core.data.keep

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent

/** Binds the repository of the videos the user keeps. */
@Module
@InstallIn(SingletonComponent::class)
internal interface KeepModule {
    @Binds fun bindKeptVideos(repository: RoomKeptVideosRepository): KeptVideosRepository
}
