package io.github.dewfallapp.core.download

import io.github.dewfallapp.core.data.subscriptions.PictureSave
import io.github.dewfallapp.core.logging.LogLevel
import io.github.dewfallapp.core.logging.LogWriter
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.Thumbnail
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/** Made-up picture links on YouTube's hosts for channel pictures. Never a real channel's. */
private const val AVATAR_72 = "https://yt3.ggpht.com/made-up-avatar=s72"
private const val AVATAR_120 = "https://yt3.ggpht.com/made-up-avatar=s120"
private const val AVATAR_160 = "https://yt3.googleusercontent.com/made-up-avatar=s160"

/** The sizes a check's answer gives, as the saved response uploads-nasa/02-browse.json does. */
private val AVATARS =
    listOf(
        Thumbnail(AVATAR_72, width = 72, height = 72),
        Thumbnail(AVATAR_120, width = 120, height = 120),
        Thumbnail(AVATAR_160, width = 160, height = 160),
    )

class FetchChannelPictureSaverTest {
    private val root = Files.createTempDirectory("pictures").toFile()
    private val part = root.resolve("picture.part")
    private val target = root.resolve("picture")
    private val lines = mutableListOf<String>()
    private val logger = Logger(LogWriter { _, _, text -> lines += text }, LogLevel.DEBUG)

    private fun saver(images: FakeImages = FakeImages(), density: Float = 2.625f) =
        FetchChannelPictureSaver(images.calls, { density }, Dispatchers.IO, logger)

    @Test
    fun `the link is the size for a card's emblem at twice the font size`() {
        // 40dp at 2x on 2.625 pixels per dp is 210 pixels, wider than every size, so the widest.
        assertEquals(AVATAR_160, saver().linkToSave(AVATARS))
        // On 1.5 pixels per dp it is 120 pixels.
        assertEquals(AVATAR_120, saver(density = 1.5f).linkToSave(AVATARS))
        assertNull(saver().linkToSave(emptyList()))
    }

    @Test
    fun `a link on another host has no link to save, and is never asked for`() = runTest {
        val links =
            listOf(
                "https://i.ytimg.com/vi/aaaaaaaaaaa/hqdefault.jpg",
                "http://yt3.ggpht.com/made-up-avatar=s160",
                "https://images.example.invalid/a.jpg",
                "file:///data/picture",
            )
        for (link in links) {
            val images = FakeImages()

            assertNull(saver(images).linkToSave(listOf(Thumbnail(link, 160, 160))))
            assertEquals(PictureSave.REFUSED, saver(images).save(link, part, target))

            assertEquals(emptyList(), images.requests)
            assertFalse(target.exists())
        }
    }

    @Test
    fun `a 200 image is saved at the target`() = runTest {
        val images = FakeImages()

        assertEquals(PictureSave.SAVED, saver(images).save(AVATAR_160, part, target))

        assertEquals(listOf(AVATAR_160), images.requests)
        assertContentEquals(IMAGE, target.readBytes())
        assertFalse(part.exists())
        assertEquals(emptyList(), lines)
    }

    @Test
    fun `an answer that isn't kept is refused, with its reason logged`() = runTest {
        val tooLarge = (MAX_IMAGE_BYTES + 1).toInt()
        val answers =
            listOf(
                "STATUS" to FakeImages { _, chain -> imageAnswer(chain, code = 404) },
                "NOT_IMAGE" to FakeImages { _, chain -> imageAnswer(chain, type = "text/html") },
                "TOO_LARGE" to FakeImages { _, chain -> unsizedImage(chain, tooLarge) },
            )
        for ((reason, images) in answers) {
            lines.clear()

            assertEquals(PictureSave.REFUSED, saver(images).save(AVATAR_160, part, target))

            assertFalse(target.exists())
            assertFalse(part.exists())
            assertEquals(listOf("Channel picture not saved reason=$reason"), lines)
        }
    }

    @Test
    fun `a failed connection is unreachable`() = runTest {
        val images = FakeImages { _, chain -> brokenImage(chain, first = 100) }

        assertEquals(PictureSave.UNREACHABLE, saver(images).save(AVATAR_160, part, target))

        assertFalse(target.exists())
        assertFalse(part.exists())
        assertEquals(listOf("Channel picture not saved reason=IO"), lines)
    }

    @Test
    fun `a file that can't be written is refused, so the check goes on`() = runTest {
        // A plain file where the folder should be, so the part can't be created.
        val blocked = root.resolve("not-a-folder").apply { writeText("x") }
        val images = FakeImages()

        assertEquals(
            PictureSave.REFUSED,
            saver(images).save(AVATAR_160, blocked.resolve("p.part"), blocked.resolve("p")),
        )

        assertEquals(listOf(AVATAR_160), images.requests)
        assertEquals(listOf("Channel picture not saved reason=FILE"), lines)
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
                    val save = async { saver(images).save(AVATAR_160, part, target) }
                    reading.await()
                    // The stalled answer is being read, so the part file is open.
                    assertTrue(part.exists())
                    save.cancel()
                    val thrown = runCatching { save.await() }.exceptionOrNull()

                    assertTrue(thrown is CancellationException)
                    assertTrue(cancelled.await())
                }
            }
            assertFalse(target.exists())
            assertFalse(part.exists())
            assertEquals(emptyList(), lines)
        }

    @Test
    fun `no log line holds a link or a path`() = runTest {
        saver(FakeImages { _, chain -> imageAnswer(chain, code = 404) })
            .save(AVATAR_160, part, target)

        assertTrue(lines.isNotEmpty())
        for (line in lines) {
            assertFalse(line.contains("yt3"), line)
            assertFalse(line.contains(root.path), line)
        }
    }
}
