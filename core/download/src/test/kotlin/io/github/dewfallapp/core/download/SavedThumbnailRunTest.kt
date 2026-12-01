package io.github.dewfallapp.core.download

import io.github.dewfallapp.core.data.download.DownloadFileKind
import io.github.dewfallapp.core.data.download.QueueState
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/** How a run saves a download's thumbnail before the download finishes. */
internal class SavedThumbnailRunTest : RunnerFixture() {
    private val mediaBytes
        get() = (video.size + audio.size).toLong()

    @Test
    fun `a finished download keeps its thumbnail, and records only its media bytes`() = runTest {
        waiting(FIRST, thumbnails = THUMBNAILS)

        assertEquals(RunOutcome.DONE, run())

        assertEquals(QueueState.DOWNLOADED, queue.row(FIRST).state)
        assertContentEquals(IMAGE, thumbnail(FIRST).readBytes())
        // RoomPlayableDownloads checks that the media files add up to the recorded bytes.
        assertEquals(mediaBytes, queue.row(FIRST).downloadedBytes)
        assertEquals(listOf(LARGE_THUMBNAIL), images.requests)
    }

    @Test
    fun `a thumbnail that can't be saved doesn't hold the download back`() = runTest {
        images = FakeImages { _, chain -> imageAnswer(chain, code = 404) }
        waiting(FIRST, thumbnails = THUMBNAILS)

        assertEquals(RunOutcome.DONE, run())

        assertEquals(QueueState.DOWNLOADED, queue.row(FIRST).state)
        assertFalse(thumbnail(FIRST).exists())
        assertEquals(mediaBytes, queue.row(FIRST).downloadedBytes)
    }

    @Test
    fun `a download with no thumbnail links finishes without asking for one`() = runTest {
        waiting(FIRST)

        assertEquals(RunOutcome.DONE, run())

        assertEquals(QueueState.DOWNLOADED, queue.row(FIRST).state)
        assertEquals(emptyList(), images.requests)
    }

    @Test
    fun `a stop during the save leaves the download unfinished, and the next run saves it`() =
        runTest {
            val videoMedia = FakeMedia(video)
            routed = media(1, video = videoMedia)
            val reading = CompletableDeferred<Unit>()
            images = FakeImages { n, chain ->
                if (n == 0) stalledImage(chain, reading) else null
            }
            waiting(FIRST, thumbnails = THUMBNAILS)

            // Real time, so a request that is never cancelled fails the test instead of hanging.
            withContext(Dispatchers.Default) {
                withTimeout(10.seconds) {
                    val first = launch { runner().run {} }
                    reading.await()
                    first.cancel()
                    first.join()
                }
            }

            // The stopped run put the download back, unfinished.
            assertEquals(QueueState.WAITING, queue.row(FIRST).state)
            assertTrue(complete(FIRST, DownloadFileKind.VIDEO, "video/mp4").exists())
            assertFalse(thumbnail(FIRST).exists())
            val videoRequests = videoMedia.ranges.size

            assertEquals(RunOutcome.DONE, run())

            assertEquals(QueueState.DOWNLOADED, queue.row(FIRST).state)
            assertContentEquals(IMAGE, thumbnail(FIRST).readBytes())
            assertEquals(mediaBytes, queue.row(FIRST).downloadedBytes)
            // The complete media files weren't asked for again.
            assertEquals(videoRequests, videoMedia.ranges.size)
            assertEquals(2, images.requests.size)
        }
}
