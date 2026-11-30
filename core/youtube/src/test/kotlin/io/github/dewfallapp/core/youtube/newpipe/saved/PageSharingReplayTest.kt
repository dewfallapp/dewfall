package io.github.dewfallapp.core.youtube.newpipe.saved

import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.core.model.YouTubeError
import io.github.dewfallapp.core.model.YouTubeResult
import io.github.dewfallapp.core.youtube.newpipe.SHARED_PAGE_LIFETIME
import io.github.dewfallapp.core.youtube.newpipe.SharedPages
import io.github.dewfallapp.core.youtube.newpipe.YouTubeCall
import io.github.dewfallapp.core.youtube.newpipe.recordingLogger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runTest
import org.schabi.newpipe.extractor.stream.StreamExtractor

private val VIDEO = VideoId(BIG_BUCK_BUNNY_ID)

/**
 * Tests that the video details call and the stream links call share one fetch of a video's page, as
 * NewPipeYouTube builds them, against the saved set that both read. The requests are counted as the
 * replaying client answers them. See docs/architecture.md#how-a-call-runs.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class PageSharingReplayTest {
    private val lines = mutableListOf<String>()

    /** The requests of one fetch of Big Buck Bunny's page, sw.js_data included. */
    private val onePage = SavedSet.VIDEO_BIG_BUCK_BUNNY.requests

    @Test
    fun `the links call reads the page that the details call fetched`() = runTest {
        val youTube = sharingYouTube()

        val details = youTube.call { videoDetails(VIDEO) }.valueOrFail()
        val links = youTube.call { streamLinks(VIDEO) }.valueOrFail()

        assertEquals(onePage, youTube.sentRequests)
        assertEquals(separateYouTube().call { videoDetails(VIDEO) }.valueOrFail(), details)
        assertEquals(separateYouTube().call { streamLinks(VIDEO) }.valueOrFail(), links)
        assertEquals(listOf(SHARED_LINE), lines)
    }

    @Test
    fun `the details call reads the page that the links call fetched`() = runTest {
        val youTube = sharingYouTube()

        val links = youTube.call { streamLinks(VIDEO) }.valueOrFail()
        val details = youTube.call { videoDetails(VIDEO) }.valueOrFail()

        assertEquals(onePage, youTube.sentRequests)
        assertEquals(separateYouTube().call { videoDetails(VIDEO) }.valueOrFail(), details)
        assertEquals(separateYouTube().call { streamLinks(VIDEO) }.valueOrFail(), links)
        assertEquals(listOf(SHARED_DETAILS_LINE), lines)
    }

    @Test
    fun `asking again for links after both calls read the page fetches it again`() = runTest {
        val youTube = sharingYouTube()
        youTube.call { videoDetails(VIDEO) }.valueOrFail()
        youTube.call { streamLinks(VIDEO) }.valueOrFail()

        youTube.prepareNextFetch()
        youTube.call { streamLinks(VIDEO) }.valueOrFail()

        assertEquals(onePage + onePage, youTube.sentRequests)
    }

    @Test
    fun `the same call never reads its own page again`() = runTest {
        val youTube = sharingYouTube()
        youTube.call { streamLinks(VIDEO) }.valueOrFail()

        youTube.prepareNextFetch()
        youTube.call { streamLinks(VIDEO) }.valueOrFail()

        assertEquals(onePage + onePage, youTube.sentRequests)
    }

    @Test
    fun `a links call more than a minute later fetches the page again`() = runTest {
        val youTube = sharingYouTube()
        youTube.call { videoDetails(VIDEO) }.valueOrFail()

        advanceTimeBy(SHARED_PAGE_LIFETIME + 1.milliseconds)
        youTube.prepareNextFetch()
        youTube.call { streamLinks(VIDEO) }.valueOrFail()

        assertEquals(onePage + onePage, youTube.sentRequests)
    }

    @Test
    fun `a page whose fetch failed is kept for nobody`() = runTest {
        val youTube = sharingYouTube(SavedSet.VIDEO_PRIVATE)
        val privateVideo = VideoId(PRIVATE_VIDEO_ID)

        val details = youTube.call { videoDetails(privateVideo) }
        youTube.prepareNextFetch()
        val links = youTube.call { streamLinks(privateVideo) }

        assertEquals(YouTubeResult.Failure(YouTubeError.PRIVATE), details)
        assertEquals(YouTubeResult.Failure(YouTubeError.PRIVATE), links)
        val onePrivatePage = SavedSet.VIDEO_PRIVATE.requests
        assertEquals(onePrivatePage + onePrivatePage, youTube.sentRequests)
    }

    @Test
    fun `without shared pages each call fetches the page`() = runTest {
        val youTube = separateYouTube(lines)
        youTube.call { videoDetails(VIDEO) }.valueOrFail()

        youTube.prepareNextFetch()
        youTube.call { streamLinks(VIDEO) }.valueOrFail()

        assertEquals(onePage + onePage, youTube.sentRequests)
        assertEquals(emptyList(), lines)
    }

    private fun TestScope.sharingYouTube(set: SavedSet = SavedSet.VIDEO_BIG_BUCK_BUNNY) =
        SavedYouTube(
            set,
            recordingLogger(lines),
            StandardTestDispatcher(testScheduler),
            SharedPages<StreamExtractor>(
                backgroundScope,
                setOf(YouTubeCall.VIDEO_DETAILS, YouTubeCall.STREAM_LINKS),
                timeSource = testScheduler.timeSource,
            ),
        )

    /** The layer without shared pages, which logs to [logLines]. */
    private fun TestScope.separateYouTube(logLines: MutableList<String> = mutableListOf()) =
        SavedYouTube(
            SavedSet.VIDEO_BIG_BUCK_BUNNY,
            recordingLogger(logLines),
            StandardTestDispatcher(testScheduler),
        )

    private companion object {
        /** The line that a call logs when it reads a page that the other call fetched. */
        const val SHARED_LINE = "DEBUG Dewfall.YouTube Video page shared call=STREAM_LINKS"

        /**
         * The line that the details call logs when it reads the page that the links call fetched.
         */
        const val SHARED_DETAILS_LINE = "DEBUG Dewfall.YouTube Video page shared call=VIDEO_DETAILS"
    }
}
