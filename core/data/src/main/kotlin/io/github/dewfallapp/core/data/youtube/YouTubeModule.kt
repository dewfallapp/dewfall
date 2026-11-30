package io.github.dewfallapp.core.data.youtube

import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import io.github.dewfallapp.core.data.database.ApplicationScope
import io.github.dewfallapp.core.data.media.LiveMediaCalls
import io.github.dewfallapp.core.data.media.ProgressiveMediaCalls
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.youtube.ChannelUploadsRemoteDataSource
import io.github.dewfallapp.core.youtube.NewPipeYouTube
import io.github.dewfallapp.core.youtube.SearchRemoteDataSource
import io.github.dewfallapp.core.youtube.StreamLinksRemoteDataSource
import io.github.dewfallapp.core.youtube.SubtitlesRemoteDataSource
import io.github.dewfallapp.core.youtube.VideoDetailsRemoteDataSource
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import okhttp3.Call

/**
 * Provides the YouTube layer: one [NewPipeYouTube] for the whole app, each of its interfaces from
 * that one instance, and the clients of its media requests for the player. See
 * docs/architecture.md#the-youtube-layer.
 *
 * It is public only so that the emulator tests in `:app` can replace it with fakes through Hilt's
 * `@TestInstallIn`, which names the module it replaces. Nothing else should name it. See
 * docs/testing.md#emulator-tests.
 */
@Module
@InstallIn(SingletonComponent::class)
interface YouTubeModule {
    @Binds fun bindSearch(youTube: NewPipeYouTube): SearchRemoteDataSource

    @Binds fun bindVideoDetails(youTube: NewPipeYouTube): VideoDetailsRemoteDataSource

    @Binds fun bindChannelUploads(youTube: NewPipeYouTube): ChannelUploadsRemoteDataSource

    @Binds fun bindStreamLinks(youTube: NewPipeYouTube): StreamLinksRemoteDataSource

    @Binds fun bindSubtitles(youTube: NewPipeYouTube): SubtitlesRemoteDataSource

    companion object {
        /**
         * The layer, with the app's scope for the timer that drops a video page that the details
         * and stream links calls share, and [ElapsedRealtime], which measures the page's age while
         * the phone sleeps too.
         */
        @Provides
        @Singleton
        fun provideNewPipeYouTube(
            logger: Logger,
            @ApplicationScope scope: CoroutineScope,
        ): NewPipeYouTube = NewPipeYouTube(logger, Dispatchers.IO, scope, ElapsedRealtime)

        /**
         * A new client for one progressive format. The player's data source asks for one per media
         * source. Only `:core:data` sees the YouTube layer, so it hands out OkHttp's type.
         */
        @Provides
        @ProgressiveMediaCalls
        fun provideProgressiveMediaCalls(youTube: NewPipeYouTube): Call.Factory =
            youTube.mediaRequests.progressive()

        /** The client for live streams' HLS. */
        @Provides
        @Singleton
        @LiveMediaCalls
        fun provideLiveMediaCalls(youTube: NewPipeYouTube): Call.Factory =
            youTube.mediaRequests.live()
    }
}
