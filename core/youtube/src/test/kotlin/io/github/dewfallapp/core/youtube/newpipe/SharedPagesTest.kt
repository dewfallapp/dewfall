package io.github.dewfallapp.core.youtube.newpipe

import io.github.dewfallapp.core.model.VideoId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private val VIDEO = VideoId("aaaaaaaaaaa")
private val OTHER_VIDEO = VideoId("bbbbbbbbbbb")
private const val COUNTRY = "GB"
private const val OTHER_COUNTRY = "DE"
private const val PAGE = "page"
private const val OTHER_PAGE = "other page"

@OptIn(ExperimentalCoroutinesApi::class)
class SharedPagesTest {
    private fun TestScope.pages() =
        SharedPages<String>(
            backgroundScope,
            setOf(YouTubeCall.VIDEO_DETAILS, YouTubeCall.STREAM_LINKS),
            timeSource = testScheduler.timeSource,
        )

    @Test
    fun `the other call reads a kept page once`() = runTest {
        val pages = pages()
        pages.keep(VIDEO, COUNTRY, YouTubeCall.VIDEO_DETAILS, PAGE)

        assertEquals(PAGE, pages.take(VIDEO, COUNTRY, YouTubeCall.STREAM_LINKS))
        assertNull(pages.take(VIDEO, COUNTRY, YouTubeCall.STREAM_LINKS))
    }

    @Test
    fun `the call that fetched a page doesn't read it again`() = runTest {
        val pages = pages()
        pages.keep(VIDEO, COUNTRY, YouTubeCall.STREAM_LINKS, PAGE)

        assertNull(pages.take(VIDEO, COUNTRY, YouTubeCall.STREAM_LINKS))
        // A second links request came between, so the page answers no one after it.
        assertFalse(pages.keepsPage)
        assertNull(pages.take(VIDEO, COUNTRY, YouTubeCall.VIDEO_DETAILS))
    }

    @Test
    fun `a page is dropped once every sharing call read it`() = runTest {
        val pages = pages()
        pages.keep(VIDEO, COUNTRY, YouTubeCall.VIDEO_DETAILS, PAGE)
        pages.take(VIDEO, COUNTRY, YouTubeCall.STREAM_LINKS)

        assertFalse(pages.keepsPage)
    }

    @Test
    fun `a call that doesn't share pages reads none`() = runTest {
        val pages = pages()
        pages.keep(VIDEO, COUNTRY, YouTubeCall.VIDEO_DETAILS, PAGE)

        assertNull(pages.take(VIDEO, COUNTRY, YouTubeCall.SUBTITLE_TRACKS))
        // It is no request for details or links, so the sharing goes on.
        assertEquals(PAGE, pages.take(VIDEO, COUNTRY, YouTubeCall.STREAM_LINKS))
    }

    @Test
    fun `a request for another video ends the sharing, even if its fetch then fails`() = runTest {
        val pages = pages()
        pages.keep(VIDEO, COUNTRY, YouTubeCall.VIDEO_DETAILS, PAGE)

        // The other video's request misses; whether its fetch then works or fails, it came
        // between, so the kept page answers no later request.
        assertNull(pages.take(OTHER_VIDEO, COUNTRY, YouTubeCall.STREAM_LINKS))
        assertNull(pages.take(VIDEO, COUNTRY, YouTubeCall.STREAM_LINKS))
    }

    @Test
    fun `a request for another country ends the sharing`() = runTest {
        val pages = pages()
        pages.keep(VIDEO, COUNTRY, YouTubeCall.VIDEO_DETAILS, PAGE)

        assertNull(pages.take(VIDEO, OTHER_COUNTRY, YouTubeCall.STREAM_LINKS))
        assertNull(pages.take(VIDEO, COUNTRY, YouTubeCall.STREAM_LINKS))
    }

    @Test
    fun `a page stays until its minute is up`() = runTest {
        val pages = pages()
        pages.keep(VIDEO, COUNTRY, YouTubeCall.VIDEO_DETAILS, PAGE)

        advanceTimeBy(SHARED_PAGE_LIFETIME - 1.milliseconds)
        runCurrent()
        assertTrue(pages.keepsPage)
        assertEquals(PAGE, pages.take(VIDEO, COUNTRY, YouTubeCall.STREAM_LINKS))
    }

    @Test
    fun `a page that nobody reads is dropped after a minute`() = runTest {
        val pages = pages()
        pages.keep(VIDEO, COUNTRY, YouTubeCall.VIDEO_DETAILS, PAGE)

        advanceTimeBy(SHARED_PAGE_LIFETIME + 1.milliseconds)
        assertFalse(pages.keepsPage)
        assertNull(pages.take(VIDEO, COUNTRY, YouTubeCall.STREAM_LINKS))
    }

    @Test
    fun `keeping another page replaces the last one`() = runTest {
        val pages = pages()
        pages.keep(VIDEO, COUNTRY, YouTubeCall.VIDEO_DETAILS, PAGE)
        pages.keep(OTHER_VIDEO, COUNTRY, YouTubeCall.STREAM_LINKS, OTHER_PAGE)

        // Only the new page is kept: it answers the next request for its own video.
        assertEquals(OTHER_PAGE, pages.take(OTHER_VIDEO, COUNTRY, YouTubeCall.VIDEO_DETAILS))
    }

    @Test
    fun `the replaced page is gone`() = runTest {
        val pages = pages()
        pages.keep(VIDEO, COUNTRY, YouTubeCall.VIDEO_DETAILS, PAGE)
        pages.keep(OTHER_VIDEO, COUNTRY, YouTubeCall.STREAM_LINKS, OTHER_PAGE)

        assertNull(pages.take(VIDEO, COUNTRY, YouTubeCall.STREAM_LINKS))
    }

    @Test
    fun `a new page gets its own minute`() = runTest {
        val pages = pages()
        pages.keep(VIDEO, COUNTRY, YouTubeCall.VIDEO_DETAILS, PAGE)
        advanceTimeBy(30.seconds)
        pages.keep(VIDEO, COUNTRY, YouTubeCall.VIDEO_DETAILS, OTHER_PAGE)

        // The first page's timer would have gone off here.
        advanceTimeBy(45.seconds)
        assertEquals(OTHER_PAGE, pages.take(VIDEO, COUNTRY, YouTubeCall.STREAM_LINKS))
    }

    @Test
    fun `a page a minute old is gone even when its timer never ran`() {
        val time = TestTimeSource()
        // A cancelled scope never runs the timer, so only the page's age can drop it.
        val pages =
            SharedPages<String>(
                CoroutineScope(Job().apply { cancel() }),
                setOf(YouTubeCall.VIDEO_DETAILS, YouTubeCall.STREAM_LINKS),
                timeSource = time,
            )
        pages.keep(VIDEO, COUNTRY, YouTubeCall.VIDEO_DETAILS, PAGE)

        time += SHARED_PAGE_LIFETIME
        assertNull(pages.take(VIDEO, COUNTRY, YouTubeCall.STREAM_LINKS))
        assertFalse(pages.keepsPage)
    }

    @Test
    fun `a page just under a minute old is still read when its timer never ran`() {
        val time = TestTimeSource()
        val pages =
            SharedPages<String>(
                CoroutineScope(Job().apply { cancel() }),
                setOf(YouTubeCall.VIDEO_DETAILS, YouTubeCall.STREAM_LINKS),
                timeSource = time,
            )
        pages.keep(VIDEO, COUNTRY, YouTubeCall.VIDEO_DETAILS, PAGE)

        time += SHARED_PAGE_LIFETIME - 1.milliseconds
        assertEquals(PAGE, pages.take(VIDEO, COUNTRY, YouTubeCall.STREAM_LINKS))
    }

    @Test
    fun `a timer that starts late still drops the page a minute after it was kept`() = runTest {
        val time = TestTimeSource()
        val pages =
            SharedPages<String>(
                backgroundScope,
                setOf(YouTubeCall.VIDEO_DETAILS, YouTubeCall.STREAM_LINKS),
                timeSource = time,
            )
        pages.keep(VIDEO, COUNTRY, YouTubeCall.VIDEO_DETAILS, PAGE)
        // The page's clock runs 50 s before the timer's coroutine gets to run, as after a sleep.
        time += 50.seconds

        advanceTimeBy(10.seconds + 1.milliseconds)
        assertFalse(pages.keepsPage)
    }
}
