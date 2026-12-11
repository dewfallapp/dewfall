package io.github.dewfallapp.core.download

import io.github.dewfallapp.core.data.download.ChosenFormat
import io.github.dewfallapp.core.data.download.ChosenFormats
import io.github.dewfallapp.core.data.download.DownloadFileKind
import io.github.dewfallapp.core.data.download.QueueState
import io.github.dewfallapp.core.model.DownloadFailure
import io.github.dewfallapp.core.model.StorageLimit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest

/** The range a runner test writes in, as RunnerFixture's writer has it. */
private const val RANGE = 100L * 1024

/**
 * How the storage limit stops the downloads the app starts by itself, and never the user's, as the
 * downloads spec's "The storage limit stops the app's own downloads" and "A tapped download ignores
 * the limit but counts toward it" say.
 */
internal class StorageLimitRunTest : RunnerFixture() {
    private val videoBytes
        get() = video.size.toLong()

    private val audioBytes
        get() = audio.size.toLong()

    /** The room a download needs, its files and the thumbnail that finish may save. */
    private val whole
        get() = videoBytes + audioBytes + MAX_IMAGE_BYTES

    private fun videoPart() = part(FIRST, DownloadFileKind.VIDEO)

    private fun videoFile() = complete(FIRST, DownloadFileKind.VIDEO, "video/mp4")

    private fun audioFile() = complete(FIRST, DownloadFileKind.AUDIO, "audio/webm")

    @Test
    fun `the app's own download that fits downloads`() = runTest {
        room = whole
        waiting(FIRST, byApp = true)

        assertEquals(AppRunOutcome.DONE, runApp())

        assertEquals(QueueState.DOWNLOADED, queue.row(FIRST).state)
    }

    @Test
    fun `the app's own download that doesn't fit writes nothing, waits, and ends the run`() =
        runTest {
            room = whole - 1
            limit = StorageLimit.GB_20
            waiting(FIRST, byApp = true)
            waiting(SECOND, byApp = true)

            // The app's run ends at a download that waits for space, and the work tries again.
            assertEquals(AppRunOutcome.WAITING, runApp())

            assertEquals(QueueState.WAITING, queue.row(FIRST).state)
            assertEquals(0, queue.row(FIRST).youtubeTries)
            assertFalse(videoPart().exists())
            // The run ended at the first that waits, so the next wasn't asked for its links.
            assertEquals(QueueState.WAITING, queue.row(SECOND).state)
            assertEquals(1, linkCalls)
            assertTrue("Download waits for space" in lines)
            // The queue records the wait for space, which the screens and the notice read, with
            // the limit that the stop before the file met.
            assertEquals(listOf(FIRST), queue.spaceWaits)
            assertEquals(listOf<StorageLimit?>(StorageLimit.GB_20), queue.spaceWaitLimits)
        }

    @Test
    fun `a tapped download runs past the limit and never asks for a budget`() = runTest {
        room = 0
        waiting(FIRST)

        assertEquals(RunOutcome.DONE, run())

        assertEquals(QueueState.DOWNLOADED, queue.row(FIRST).state)
        assertEquals(emptyList(), reserves)
    }

    @Test
    fun `the thumbnail's cap is reserved`() = runTest {
        room = videoBytes + audioBytes + MAX_IMAGE_BYTES - 1
        waiting(FIRST, byApp = true)

        runApp()

        assertEquals(QueueState.WAITING, queue.row(FIRST).state)
        assertEquals(listOf(audioBytes + MAX_IMAGE_BYTES), reserves)
    }

    @Test
    fun `a limit lowered after the video file stops the audio file`() = runTest {
        room = whole
        waiting(FIRST, byApp = true)

        runApp { progress ->
            if (progress.downloadedBytes >= videoBytes) room = videoBytes
        }

        assertEquals(QueueState.WAITING, queue.row(FIRST).state)
        assertTrue(videoFile().exists())
        assertFalse(audioFile().exists())
        assertFalse(part(FIRST, DownloadFileKind.AUDIO).exists())
    }

    @Test
    fun `a limit lowered during a file stops it before its next range, keeping the part`() =
        runTest {
            room = whole
            waiting(FIRST, byApp = true)

            runApp { progress ->
                if (progress.downloadedBytes >= RANGE) room = 0
            }

            assertEquals(QueueState.WAITING, queue.row(FIRST).state)
            assertEquals(RANGE, videoPart().length())
        }

    @Test
    fun `a file of unknown size stops before a range that could pass the limit`() = runTest {
        sizesKnown = false
        // Room for the audio, the thumbnail and one and a half ranges of the video.
        room = audioBytes + MAX_IMAGE_BYTES + RANGE + RANGE / 2
        limit = StorageLimit.GB_5
        waiting(FIRST, byApp = true)

        runApp()

        assertEquals(QueueState.WAITING, queue.row(FIRST).state)
        assertEquals(RANGE, videoPart().length())
        assertTrue("Download waits for space" in lines)
        assertEquals(listOf(FIRST), queue.spaceWaits)
        // The stop during the file passes the limit that the writer's budget met.
        assertEquals(listOf<StorageLimit?>(StorageLimit.GB_5), queue.spaceWaitLimits)
    }

    @Test
    fun `a resumed download is counted by its files on the phone, not its last record`() = runTest {
        val chosen =
            ChosenFormats(
                ChosenFormat(136, "video/mp4", videoBytes),
                ChosenFormat(251, "audio/webm", audioBytes),
            )
        queue.add(
            FakeRow(
                FIRST,
                FIRST.value + "-folder",
                chosen = chosen,
                downloadedBytes = RANGE / 2,
                byApp = true,
            ),
        )
        videoPart().parentFile?.mkdirs()
        videoPart().writeBytes(video.copyOf(RANGE.toInt()))
        room = whole

        runApp()

        assertEquals(RANGE + audioBytes + MAX_IMAGE_BYTES, reserves.first())
        assertEquals(QueueState.DOWNLOADED, queue.row(FIRST).state)
    }

    @Test
    fun `a wait keeps the download's tries`() = runTest {
        queue.add(FakeRow(FIRST, FIRST.value + "-folder", youtubeTries = 2, byApp = true))
        room = whole - 1

        runApp()

        assertEquals(QueueState.WAITING, queue.row(FIRST).state)
        assertEquals(2, queue.row(FIRST).youtubeTries)
    }

    @Test
    fun `the next run goes on from the part a wait kept`() = runTest {
        val media = FakeMedia(video)
        routed = media(1, video = media)
        room = whole
        waiting(FIRST, byApp = true)
        runApp { progress ->
            if (progress.downloadedBytes >= RANGE) room = 0
        }
        assertEquals(RANGE, videoPart().length())

        room = whole
        assertEquals(AppRunOutcome.DONE, runApp())

        assertEquals(QueueState.DOWNLOADED, queue.row(FIRST).state)
        assertEquals("bytes=$RANGE-${2 * RANGE - 1}", media.ranges[1])
    }

    @Test
    fun `with the limit unreadable, a download with all its files saves no thumbnail`() = runTest {
        // As an attempt that a stop ended after its last file and before its thumbnail
        // leaves it.
        val chosen =
            ChosenFormats(
                ChosenFormat(136, "video/mp4", videoBytes),
                ChosenFormat(251, "audio/webm", audioBytes),
            )
        queue.add(
            FakeRow(
                FIRST,
                FIRST.value + "-folder",
                chosen = chosen,
                downloadedBytes = videoBytes + audioBytes,
                thumbnails = THUMBNAILS,
                byApp = true,
            ),
        )
        videoFile().parentFile?.mkdirs()
        videoFile().writeBytes(video)
        audioFile().writeBytes(audio)
        unreadable = true

        runApp()

        assertEquals(QueueState.WAITING, queue.row(FIRST).state)
        assertFalse(thumbnail(FIRST).exists())
        assertEquals(emptyList(), images.requests)
    }

    @Test
    fun `a stop during a whole-file answer records the bytes on the phone`() = runTest {
        // A video of unknown size, so only the ranges' budget meets it, answered whole.
        sizesKnown = false
        routed = media(1, video = FakeMedia(video) { _, chain -> status(chain, 200, video) })
        // Room for the audio, the thumbnail and one and a half ranges of the video.
        room = audioBytes + MAX_IMAGE_BYTES + RANGE + RANGE / 2
        waiting(FIRST, byApp = true)

        runApp()

        assertEquals(QueueState.WAITING, queue.row(FIRST).state)
        assertEquals(RANGE + RANGE / 2, videoPart().length())
        assertEquals(videoPart().length(), queue.row(FIRST).downloadedBytes)
    }

    @Test
    fun `a limit lowered during the last file leaves no room for the thumbnail, so it waits`() =
        runTest {
            room = whole
            waiting(FIRST, thumbnails = THUMBNAILS, byApp = true)

            runApp { progress ->
                // The user lowers the limit to the files alone as the last range ends.
                if (progress.downloadedBytes >= videoBytes + audioBytes) {
                    room = videoBytes + audioBytes
                    limit = StorageLimit.GB_5
                }
            }

            assertEquals(QueueState.WAITING, queue.row(FIRST).state)
            // The check before finish passes the lowered limit it met.
            assertEquals(listOf<StorageLimit?>(StorageLimit.GB_5), queue.spaceWaitLimits)
            assertTrue(videoFile().exists())
            assertTrue(audioFile().exists())
            assertFalse(thumbnail(FIRST).exists())
            assertEquals(emptyList(), images.requests)
        }

    @Test
    fun `the check before finish records the bytes on the phone before it waits`() = runTest {
        // As a run that ended between the audio's last bytes and their progress write leaves it:
        // both files complete, the row still at the video's bytes.
        val chosen =
            ChosenFormats(
                ChosenFormat(136, "video/mp4", videoBytes),
                ChosenFormat(251, "audio/webm", audioBytes),
            )
        queue.add(
            FakeRow(
                FIRST,
                FIRST.value + "-folder",
                chosen = chosen,
                downloadedBytes = videoBytes,
                thumbnails = THUMBNAILS,
                byApp = true,
            ),
        )
        videoFile().parentFile?.mkdirs()
        videoFile().writeBytes(video)
        audioFile().writeBytes(audio)
        room = whole
        // The two files' checks pass; the user lowers the limit before the check before finish,
        // the third budget, which then leaves no room for the thumbnail.
        onBudget = { asked -> if (asked == 3) room = videoBytes + audioBytes }

        runApp()

        assertEquals(3, reserves.size)
        assertEquals(QueueState.WAITING, queue.row(FIRST).state)
        assertEquals(listOf(FIRST), queue.spaceWaits)
        assertEquals(listOf(videoBytes + audioBytes), queue.spaceWaitBytes)
        assertEquals(videoBytes + audioBytes, queue.row(FIRST).downloadedBytes)
        assertFalse(thumbnail(FIRST).exists())
    }

    @Test
    fun `a limit that becomes unreadable during the last file saves no thumbnail`() = runTest {
        room = whole
        waiting(FIRST, thumbnails = THUMBNAILS, byApp = true)

        runApp { progress ->
            if (progress.downloadedBytes >= videoBytes + audioBytes) unreadable = true
        }

        assertEquals(QueueState.WAITING, queue.row(FIRST).state)
        // A limit that couldn't be read is none.
        assertEquals(listOf<StorageLimit?>(null), queue.spaceWaitLimits)
        assertFalse(thumbnail(FIRST).exists())
    }

    @Test
    fun `with room for the thumbnail, the app's own download finishes and keeps it`() = runTest {
        room = whole
        waiting(FIRST, thumbnails = THUMBNAILS, byApp = true)

        runApp()

        assertEquals(QueueState.DOWNLOADED, queue.row(FIRST).state)
        assertTrue(thumbnail(FIRST).exists())
    }

    @Test
    fun `a full phone over the limit waits for space and never asks for room`() = runTest {
        room = whole - 1
        free = 0
        waiting(FIRST, byApp = true)

        assertEquals(AppRunOutcome.WAITING, runApp())

        // The limit is checked first, so the download waits rather than failing for space.
        assertEquals(QueueState.WAITING, queue.row(FIRST).state)
        assertNull(queue.row(FIRST).failure)
        assertTrue("Download waits for space" in lines)
        assertEquals(emptyList(), roomAsked)
    }

    @Test
    fun `the app's own download over the limit never asks for room`() = runTest {
        room = whole - 1
        waiting(FIRST, byApp = true)

        runApp()

        assertEquals(QueueState.WAITING, queue.row(FIRST).state)
        assertEquals(emptyList(), roomAsked)
    }

    @Test
    fun `a file of unknown size with less than a range left never asks for room`() = runTest {
        sizesKnown = false
        room = audioBytes + MAX_IMAGE_BYTES + RANGE - 1
        waiting(FIRST, byApp = true)

        runApp()

        assertEquals(QueueState.WAITING, queue.row(FIRST).state)
        assertFalse(videoPart().exists())
        assertEquals(emptyList(), roomAsked)
    }

    @Test
    fun `a file of unknown size with exactly a range left writes that range`() = runTest {
        sizesKnown = false
        room = audioBytes + MAX_IMAGE_BYTES + RANGE
        waiting(FIRST, byApp = true)

        runApp()

        // The step lets the file start when the writer's first range fits, as the writer does.
        assertEquals(QueueState.WAITING, queue.row(FIRST).state)
        assertEquals(RANGE, videoPart().length())
        assertEquals(1, roomAsked.size)
    }

    @Test
    fun `a complete file of unknown size needs no room under the limit`() = runTest {
        sizesKnown = false
        val chosen =
            ChosenFormats(
                ChosenFormat(136, "video/mp4", null),
                ChosenFormat(251, "audio/webm", audioBytes),
            )
        queue.add(FakeRow(FIRST, FIRST.value + "-folder", chosen = chosen, byApp = true))
        videoFile().parentFile?.mkdirs()
        videoFile().writeBytes(video)
        // Room for the files and the thumbnail, so no range of the video would fit.
        room = whole

        assertEquals(AppRunOutcome.DONE, runApp())

        assertEquals(QueueState.DOWNLOADED, queue.row(FIRST).state)
        assertTrue(audioFile().exists())
    }

    @Test
    fun `a wait before a file records the bytes on the phone`() = runTest {
        // As a run that a stop ended mid-range leaves it: the row lags the part on the phone.
        sizesKnown = false
        val chosen =
            ChosenFormats(
                ChosenFormat(136, "video/mp4", null),
                ChosenFormat(251, "audio/webm", audioBytes),
            )
        queue.add(
            FakeRow(
                FIRST,
                FIRST.value + "-folder",
                chosen = chosen,
                downloadedBytes = RANGE / 2,
                byApp = true,
            ),
        )
        videoPart().parentFile?.mkdirs()
        videoPart().writeBytes(video.copyOf(RANGE.toInt()))
        // Half a range left beside the part, the audio and the thumbnail.
        room = RANGE + audioBytes + MAX_IMAGE_BYTES + RANGE / 2

        runApp()

        assertEquals(QueueState.WAITING, queue.row(FIRST).state)
        assertEquals(RANGE, videoPart().length())
        assertEquals(RANGE, queue.row(FIRST).downloadedBytes)
        assertEquals(emptyList(), roomAsked)
    }

    @Test
    fun `a full phone under the limit asks for room and fails for space, keeping its bytes`() =
        runTest {
            val chosen =
                ChosenFormats(
                    ChosenFormat(136, "video/mp4", videoBytes),
                    ChosenFormat(251, "audio/webm", audioBytes),
                )
            queue.add(
                FakeRow(
                    FIRST,
                    FIRST.value + "-folder",
                    chosen = chosen,
                    downloadedBytes = RANGE,
                    byApp = true,
                ),
            )
            videoPart().parentFile?.mkdirs()
            videoPart().writeBytes(video.copyOf(RANGE.toInt()))
            room = whole
            free = 0

            assertEquals(AppRunOutcome.NO_ROOM, runApp())

            assertEquals(QueueState.FAILED, queue.row(FIRST).state)
            assertEquals(DownloadFailure.NO_SPACE, queue.row(FIRST).failure)
            assertEquals(RANGE, videoPart().length())
            assertEquals(1, roomAsked.size)
        }
}
