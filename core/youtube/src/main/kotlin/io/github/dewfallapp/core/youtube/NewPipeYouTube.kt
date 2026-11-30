package io.github.dewfallapp.core.youtube

import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.youtube.newpipe.MediaUserAgents
import io.github.dewfallapp.core.youtube.newpipe.NewPipeCalls
import io.github.dewfallapp.core.youtube.newpipe.NewPipeChannelUploads
import io.github.dewfallapp.core.youtube.newpipe.NewPipeDownloader
import io.github.dewfallapp.core.youtube.newpipe.NewPipeSearch
import io.github.dewfallapp.core.youtube.newpipe.NewPipeStreamLinks
import io.github.dewfallapp.core.youtube.newpipe.NewPipeSubtitles
import io.github.dewfallapp.core.youtube.newpipe.NewPipeVideoDetails
import io.github.dewfallapp.core.youtube.newpipe.SharedPages
import io.github.dewfallapp.core.youtube.newpipe.YouTubeCall
import io.github.dewfallapp.core.youtube.newpipe.mediaHttpClient
import io.github.dewfallapp.core.youtube.newpipe.youTubeHttpClient
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import org.schabi.newpipe.extractor.stream.StreamExtractor

/**
 * The YouTube layer, built on NewPipeExtractor: search, video details, a channel's latest uploads,
 * stream links and subtitles, and the media requests that fetch a video's bytes. See
 * docs/architecture.md#the-youtube-layer.
 *
 * Create one per process, such as a singleton in the app's dependency graph, because
 * NewPipeExtractor's setup is global. It sends its requests with its own HTTP client, only to
 * YouTube, logs through [logger], and runs its blocking work on [ioDispatcher]. The video details
 * call and the stream links call share a video's page for up to a minute, so opening a video
 * fetches it once; [scope] runs the timer that drops it, and [timeSource] measures its age, so pass
 * one that counts sleep. See docs/architecture.md#how-a-call-runs.
 */
class NewPipeYouTube
private constructor(
    calls: NewPipeCalls,
    logger: Logger,
    userAgents: MediaUserAgents,
    pages: SharedPages<StreamExtractor>,
) :
    SearchRemoteDataSource by NewPipeSearch(calls, logger),
    VideoDetailsRemoteDataSource by NewPipeVideoDetails(calls, logger, pages),
    ChannelUploadsRemoteDataSource by NewPipeChannelUploads(calls, logger),
    StreamLinksRemoteDataSource by NewPipeStreamLinks(calls, logger, userAgents, pages),
    SubtitlesRemoteDataSource by NewPipeSubtitles(calls, logger) {
    constructor(
        logger: Logger,
        ioDispatcher: CoroutineDispatcher,
        scope: CoroutineScope,
        timeSource: TimeSource,
    ) : this(
        NewPipeCalls(NewPipeDownloader(youTubeHttpClient()), logger, ioDispatcher),
        logger,
        MediaUserAgents(),
        SharedPages(
            scope,
            setOf(YouTubeCall.VIDEO_DETAILS, YouTubeCall.STREAM_LINKS),
            timeSource = timeSource,
        ),
    )

    /**
     * The clients that fetch a video's bytes from googlevideo.com for the player. They use the
     * User-Agent that the latest stream links call read. See [MediaRequests].
     */
    val mediaRequests: MediaRequests = MediaRequests(mediaHttpClient(), userAgents)
}
