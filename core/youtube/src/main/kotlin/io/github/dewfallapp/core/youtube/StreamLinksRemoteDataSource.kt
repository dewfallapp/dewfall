package io.github.dewfallapp.core.youtube

import io.github.dewfallapp.core.model.StreamLinks
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.core.model.YouTubeResult

/**
 * Reads the links that play or download a video.
 *
 * Main-safe: call it from any thread, including the main thread. The implementation moves blocking
 * work to an injected dispatcher. Any problem with YouTube or the network comes back as a
 * [YouTubeResult.Failure], never as an exception. Cancelling the calling coroutine cancels the
 * request, and the function then throws CancellationException, the only exception it throws.
 */
fun interface StreamLinksRemoteDataSource {
    /**
     * The links for the video with [videoId]. They stop working after some time, so fetch them just
     * before use. See [StreamLinks].
     *
     * When the video details call fetched the video's page less than a minute ago, for the same
     * country, no other page was kept since, and no call has read links from that page yet, the
     * links come from it, with no request, so they are at most a minute older than new ones. Asking
     * again never reads the page that answered the last call, so call it again for new links after
     * a link stopped working. See docs/architecture.md#how-a-call-runs.
     */
    suspend fun streamLinks(videoId: VideoId): YouTubeResult<StreamLinks>
}
