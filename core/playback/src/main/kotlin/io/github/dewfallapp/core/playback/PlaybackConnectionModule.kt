package io.github.dewfallapp.core.playback

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.dewfallapp.core.data.cleanup.HeldVideo
import kotlinx.coroutines.Dispatchers

/** Provides [PlaybackDispatchers], the [PlaybackConnection] and the [HeldVideo]. */
@Module
@InstallIn(SingletonComponent::class)
internal interface PlaybackConnectionModule {
    @Binds fun bindConnection(connection: MediaControllerConnection): PlaybackConnection

    @Binds fun bindHeldVideo(progress: WatchProgress): HeldVideo

    companion object {
        @Provides
        fun providePlaybackDispatchers(): PlaybackDispatchers =
            PlaybackDispatchers(main = Dispatchers.Main.immediate, decoders = Dispatchers.Default)
    }
}
