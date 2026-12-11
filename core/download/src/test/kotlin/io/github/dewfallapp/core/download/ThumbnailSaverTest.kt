package io.github.dewfallapp.core.download

import io.github.dewfallapp.core.data.download.DownloadFiles
import io.github.dewfallapp.core.data.download.QueuedDownload
import io.github.dewfallapp.core.logging.LogLevel
import io.github.dewfallapp.core.logging.LogWriter
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.Thumbnail
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

class ThumbnailSaverTest {
    private val root = Files.createTempDirectory("downloads").toFile()
    private val files = DownloadFiles(root)
    private val lines = mutableListOf<String>()
    private val logger = Logger(LogWriter { _, _, text -> lines += text }, LogLevel.DEBUG)

    private fun saver(images: FakeImages, density: Float = 2.625f) =
        ThumbnailSaver(files, images.calls, { density }, Dispatchers.IO, logger)

    private fun download(thumbnails: List<Thumbnail> = THUMBNAILS) =
        QueuedDownload(FIRST, "folder-1", chosen = null, 0, 0, thumbnails)

    private val saved = files.thumbnail("folder-1")
    private val part = files.thumbnailPart("folder-1")

    @Test
    fun `it saves the size for the row's box at twice the font size`() = runTest {
        val images = FakeImages()

        assertTrue(saver(images).save(download()))

        // 72dp at 2x on 2.625 pixels per dp is 378 pixels, so the 480-pixel size.
        assertEquals(listOf(LARGE_THUMBNAIL), images.requests)
        assertContentEquals(IMAGE, saved.readBytes())
        assertFalse(part.exists())
    }

    @Test
    fun `a small screen picks the smaller size that is wide enough`() = runTest {
        val images = FakeImages()
        val sizes =
            listOf(
                Thumbnail(SMALL_THUMBNAIL, width = 168, height = 94),
                Thumbnail(LARGE_THUMBNAIL, width = 480, height = 360),
            )

        // 72dp at 2x on 1 pixel per dp is 144 pixels.
        assertTrue(saver(images, density = 1f).save(download(sizes)))

        assertEquals(listOf(SMALL_THUMBNAIL), images.requests)
    }

    @Test
    fun `a download with no thumbnail links asks for nothing`() = runTest {
        val images = FakeImages()

        assertFalse(saver(images).save(download(emptyList())))

        assertEquals(emptyList(), images.requests)
        assertFalse(saved.exists())
    }

    @Test
    fun `a link that isn't a YouTube thumbnail link asks for nothing`() = runTest {
        val links =
            listOf(
                "https://yt3.ggpht.com/aaaaaaaaaaa=s88",
                "https://yt3.googleusercontent.com/aaaaaaaaaaa=s88",
                "http://i.ytimg.com/vi/aaaaaaaaaaa/hqdefault.jpg",
                "https://images.example.invalid/hqdefault.jpg",
                "https://i.ytimg.com.example.invalid/hqdefault.jpg",
                "file:///data/thumbnail",
            )
        for (link in links) {
            val images = FakeImages()

            assertFalse(saver(images).save(download(listOf(Thumbnail(link, 480, 360)))))

            assertEquals(emptyList(), images.requests)
            assertFalse(saved.exists())
        }
    }

    @Test
    fun `an answer that isn't a 200 image keeps nothing`() = runTest {
        val answers =
            listOf(
                "STATUS" to FakeImages { _, chain -> imageAnswer(chain, code = 404) },
                "STATUS" to FakeImages { _, chain -> imageAnswer(chain, code = 302) },
                "NOT_IMAGE" to FakeImages { _, chain -> imageAnswer(chain, type = "text/html") },
            )
        for ((reason, images) in answers) {
            lines.clear()

            assertFalse(saver(images).save(download()))

            assertFalse(saved.exists())
            assertFalse(part.exists())
            assertTrue(lines.single().contains("reason=$reason"), lines.single())
        }
    }

    @Test
    fun `an answer over 1 MiB keeps nothing, with a length or without`() = runTest {
        val tooLarge = (MAX_IMAGE_BYTES + 1).toInt()
        val answers =
            listOf(
                FakeImages { _, chain -> imageAnswer(chain, body = ByteArray(tooLarge)) },
                FakeImages { _, chain -> unsizedImage(chain, tooLarge) },
            )
        for (images in answers) {
            lines.clear()

            assertFalse(saver(images).save(download()))

            assertFalse(saved.exists())
            assertFalse(part.exists())
            assertTrue(lines.single().contains("reason=TOO_LARGE"), lines.single())
        }
    }

    @Test
    fun `an answer of exactly 1 MiB is saved`() = runTest {
        val size = MAX_IMAGE_BYTES.toInt()
        val images = FakeImages { _, chain -> unsizedImage(chain, size) }

        assertTrue(saver(images).save(download()))

        assertEquals(MAX_IMAGE_BYTES, saved.length())
    }

    @Test
    fun `a connection lost in the middle keeps nothing`() = runTest {
        val images = FakeImages { _, chain -> brokenImage(chain, first = 1_000) }

        assertFalse(saver(images).save(download()))

        assertFalse(saved.exists())
        assertFalse(part.exists())
        assertTrue(lines.single().contains("reason=IO"), lines.single())
    }

    @Test
    fun `a thumbnail already saved asks for nothing`() = runTest {
        saved.parentFile?.mkdirs()
        saved.writeBytes(IMAGE)
        val images = FakeImages()

        assertTrue(saver(images).save(download()))

        assertEquals(emptyList(), images.requests)
    }

    @Test
    fun `a cancellation cancels the request, deletes the part file and goes on to the caller`() =
        runTest {
            val reading = CompletableDeferred<Unit>()
            val cancelled = CompletableDeferred<Boolean>()
            val images = FakeImages { _, chain -> stalledImage(chain, reading, cancelled) }

            // Real time, so a request that is never cancelled fails the test instead of hanging it.
            withContext(Dispatchers.Default) {
                withTimeout(10.seconds) {
                    val save = async { saver(images).save(download()) }
                    reading.await()
                    // The stalled answer is being read, so the part file is open.
                    assertTrue(part.exists())
                    save.cancel()
                    val thrown = runCatching { save.await() }.exceptionOrNull()

                    assertTrue(thrown is CancellationException)
                    assertTrue(cancelled.await())
                }
            }
            assertFalse(saved.exists())
            assertFalse(part.exists())
            assertTrue(lines.none { it.contains("Thumbnail not saved") })
        }

    @Test
    fun `no log line holds a link or a path`() = runTest {
        val images = FakeImages { _, chain -> imageAnswer(chain, code = 404) }

        saver(images).save(download())

        assertTrue(lines.isNotEmpty())
        for (line in lines) {
            assertFalse(line.contains("ytimg"), line)
            assertFalse(line.contains("folder-1"), line)
        }
    }
}
