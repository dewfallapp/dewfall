package io.github.dewfallapp.core.data.download

import io.github.dewfallapp.core.data.database.FixedClock
import io.github.dewfallapp.core.database.DownloadState
import io.github.dewfallapp.core.model.ChannelId
import io.github.dewfallapp.core.model.DownloadFailure
import io.github.dewfallapp.core.model.DownloadProgress
import io.github.dewfallapp.core.model.DownloadStatus
import io.github.dewfallapp.core.model.PublishedTime
import io.github.dewfallapp.core.model.Thumbnail
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.core.model.VideoKind
import io.github.dewfallapp.core.model.VideoSummary
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private val NOW = Instant.parse("2026-11-26T12:00:00Z")
private val PUBLISHED = Instant.parse("2026-11-20T12:00:00Z")

private val VIDEO =
    VideoSummary(
        id = VideoId("aaaaaaaaaaa"),
        title = "Wild yeasts and the first week of a sourdough starter",
        channelId = ChannelId("UCaaaaaaaaaaaaaaaaaaaaaa"),
        channelName = "Kettle and Crumb",
        duration = 54.minutes,
        published = PublishedTime(PUBLISHED, isApproximate = true),
        thumbnails = listOf(Thumbnail("https://i.example.invalid/vi/a/hq.jpg", 480, 360)),
        kind = VideoKind.VIDEO,
    )

/** Counts its starts. */
private class CountingScheduler : DownloadScheduler {
    var starts = 0

    override fun start() {
        starts++
    }
}

// runCurrent is still marked experimental.
@OptIn(ExperimentalCoroutinesApi::class)
class RoomDownloadsRepositoryTest {
    private val scheduler = CountingScheduler()

    private val root = Files.createTempDirectory("downloads").toFile()
    private val files = DownloadFiles(root)

    private fun repository(dao: FakeDownloadDao, scope: CoroutineScope) =
        RoomDownloadsRepository(
            dao,
            dao,
            scheduler,
            FixedClock(NOW),
            { "folder-1" },
            files,
            scope,
            UnconfinedTestDispatcher(),
        )

    /** The absolute path of the thumbnail of the download in [folder]. */
    private fun thumbnailPath(folder: String): String = File(root, "$folder/thumbnail").absolutePath

    /** Saves a thumbnail of [size] bytes in the download's [folder]. */
    private fun saveThumbnail(folder: String, size: Int) {
        File(root, folder).mkdirs()
        File(root, "$folder/thumbnail").writeBytes(ByteArray(size))
    }

    /** Makes the folder [name] with a file in it. */
    private fun folderWithFile(name: String): File =
        File(root, name).also {
            it.mkdirs()
            File(it, "video.part").writeText("bytes")
        }

    @Test
    fun `a download keeps the whole summary in a waiting row, then starts a run`() = runTest {
        val dao = FakeDownloadDao()

        repository(dao, backgroundScope).download(VIDEO)

        val row = dao.requestedRow!!
        assertEquals("aaaaaaaaaaa", row.videoId)
        assertEquals("folder-1", row.folder)
        assertEquals(VIDEO.title, row.title)
        assertEquals("UCaaaaaaaaaaaaaaaaaaaaaa", row.channelId)
        assertEquals("Kettle and Crumb", row.channelName)
        assertEquals(54 * 60_000L, row.durationMs)
        assertEquals(PUBLISHED, row.publishedAt)
        assertEquals(true, row.publishedApproximate)
        assertEquals(VideoKind.VIDEO, row.kind)
        assertEquals(VIDEO.thumbnails, row.thumbnails)
        assertEquals(DownloadState.WAITING, row.state)
        assertEquals(NOW, row.requestedAt)
        assertEquals(0, row.downloadedBytes)
        assertEquals(1, scheduler.starts)
    }

    @Test
    fun `asking again for a video that already waits still starts a run`() = runTest {
        val dao = FakeDownloadDao(requested = false)

        repository(dao, backgroundScope).download(VIDEO)

        assertEquals(1, scheduler.starts)
    }

    @Test
    fun `pausing passes the ID and the clock's time`() = runTest {
        val dao = FakeDownloadDao()

        repository(dao, backgroundScope).pause(VIDEO.id)

        assertEquals(listOf("pause aaaaaaaaaaa $NOW"), dao.calls)
        assertEquals(0, scheduler.starts)
    }

    @Test
    fun `a write finishes after its caller is cancelled`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val dao = FakeDownloadDao(gate = gate)
        val repository = repository(dao, backgroundScope)

        val caller = launch { repository.download(VIDEO) }
        runCurrent()
        caller.cancel()
        gate.complete(Unit)
        runCurrent()

        assertEquals(listOf("request aaaaaaaaaaa"), dao.calls)
        assertEquals(1, scheduler.starts)
    }

    @Test
    fun `a video with no row isn't downloaded`() = runTest {
        val repository = repository(FakeDownloadDao(), backgroundScope)

        assertEquals(DownloadStatus.NotDownloaded, repository.status(VIDEO.id).first())
        assertEquals(emptyMap(), repository.statuses().first())
    }

    @Test
    fun `each state becomes its status`() = runTest {
        val separate = { state: DownloadState ->
            row(state = state, videoItag = 136, videoBytes = 800, audioItag = 251, audioBytes = 200)
                .copy(downloadedBytes = 420)
        }
        val progress = DownloadProgress(420, 1_000)
        val expected =
            mapOf(
                DownloadState.WAITING to DownloadStatus.Waiting(progress),
                DownloadState.DOWNLOADING to DownloadStatus.Downloading(progress),
                DownloadState.PAUSED to DownloadStatus.Paused(progress),
                DownloadState.DOWNLOADED to
                    DownloadStatus.Downloaded(420, thumbnailPath("folder-1")),
            )

        for ((state, status) in expected) {
            val repository = repository(FakeDownloadDao(listOf(separate(state))), backgroundScope)
            assertEquals(status, repository.status(VIDEO.id).first())
        }
        val failed = row(state = DownloadState.FAILED, failure = DownloadFailure.NO_SPACE)
        assertEquals(
            DownloadStatus.Failed(DownloadFailure.NO_SPACE),
            repository(FakeDownloadDao(listOf(failed)), backgroundScope).status(VIDEO.id).first(),
        )
    }

    @Test
    fun `the total is known only when every chosen file's size is`() = runTest {
        val cases =
            listOf(
                row(videoItag = 18, videoBytes = 500) to 500L,
                row(videoItag = 136, videoBytes = 800, audioItag = 251, audioBytes = 200) to 1_000L,
                row(videoItag = 136, videoBytes = 800, audioItag = 251, audioBytes = null) to null,
                row(videoItag = 136, videoBytes = null) to null,
                row() to null,
            )

        for ((download, total) in cases) {
            val status =
                repository(FakeDownloadDao(listOf(download)), backgroundScope)
                    .status(VIDEO.id)
                    .first()
            assertEquals(DownloadStatus.Waiting(DownloadProgress(0, total)), status)
        }
    }

    @Test
    fun `statuses map every row by its video`() = runTest {
        val rows =
            listOf(
                row("aaaaaaaaaaa", DownloadState.WAITING),
                row("bbbbbbbbbbb", DownloadState.DOWNLOADED, downloadedBytes = 9, folder = "f-b"),
            )

        assertEquals(
            mapOf(
                VideoId("aaaaaaaaaaa") to DownloadStatus.Waiting(DownloadProgress(0, null)),
                VideoId("bbbbbbbbbbb") to DownloadStatus.Downloaded(9, thumbnailPath("f-b")),
            ),
            repository(FakeDownloadDao(rows), backgroundScope).statuses().first(),
        )
    }

    @Test
    fun `downloads list every row with its summary and status, in the DAO's order`() = runTest {
        val finished = Instant.parse("2026-11-26T11:00:00Z")
        val rows =
            listOf(
                row("aaaaaaaaaaa", DownloadState.WAITING),
                row("bbbbbbbbbbb", DownloadState.DOWNLOADED, downloadedBytes = 9, folder = "f-b")
                    .copy(
                        updatedAt = finished,
                        publishedAt = PUBLISHED,
                        publishedApproximate = true,
                    ),
            )

        val downloads = repository(FakeDownloadDao(rows), backgroundScope).downloads().first()

        assertEquals(listOf("aaaaaaaaaaa", "bbbbbbbbbbb"), downloads.map { it.video.id.value })
        val waiting = downloads[0]
        assertEquals(DownloadStatus.Waiting(DownloadProgress(0, null)), waiting.status)
        assertEquals(Instant.parse("2026-11-26T09:00:00Z"), waiting.requestedAt)
        assertNull(waiting.finishedAt)
        assertEquals(
            VideoSummary(
                id = VideoId("aaaaaaaaaaa"),
                title = "A video",
                channelId = ChannelId("UCaaaaaaaaaaaaaaaaaaaaaa"),
                channelName = "Kettle and Crumb",
                duration = 10.minutes,
                published = null,
                thumbnails = emptyList(),
                kind = VideoKind.VIDEO,
            ),
            waiting.video,
        )
        val done = downloads[1]
        assertEquals(DownloadStatus.Downloaded(9, thumbnailPath("f-b")), done.status)
        assertEquals(finished, done.finishedAt)
        assertEquals(PublishedTime(PUBLISHED, isApproximate = true), done.video.published)
    }

    @Test
    fun `the saved video is the row's summary in every state`() = runTest {
        val summary =
            VideoSummary(
                id = VideoId("aaaaaaaaaaa"),
                title = "A video",
                channelId = ChannelId("UCaaaaaaaaaaaaaaaaaaaaaa"),
                channelName = "Kettle and Crumb",
                duration = 10.minutes,
                published = PublishedTime(PUBLISHED, isApproximate = true),
                thumbnails = emptyList(),
                kind = VideoKind.VIDEO,
            )
        for (state in DownloadState.entries) {
            val failure = if (state == DownloadState.FAILED) DownloadFailure.NO_SPACE else null
            val download =
                row(state = state, failure = failure)
                    .copy(publishedAt = PUBLISHED, publishedApproximate = true)
            val saved =
                repository(FakeDownloadDao(listOf(download)), backgroundScope)
                    .savedVideo(VIDEO.id)
                    .first()
            assertEquals(summary, saved, "$state")
        }
    }

    @Test
    fun `a video with no row has no saved video`() = runTest {
        val rows = listOf(row("bbbbbbbbbbb"))

        assertNull(repository(FakeDownloadDao(rows), backgroundScope).savedVideo(VIDEO.id).first())
    }

    @Test
    fun `the saved video follows the row and skips writes that leave the summary as it was`() =
        runTest {
            val waiting = row()
            val running = row(state = DownloadState.DOWNLOADING, downloadedBytes = 420)
            val renamed = running.copy(title = "A video, renamed")
            val dao = FakeDownloadDao(downloadFlow = flowOf(null, waiting, running, renamed, null))

            val saved = repository(dao, backgroundScope).savedVideo(VIDEO.id).toList()

            assertEquals(
                listOf(null, "A video", "A video, renamed", null),
                saved.map { it?.title },
            )
        }

    @Test
    fun `only a finished download has a finish time`() = runTest {
        for (state in DownloadState.entries) {
            val failure = if (state == DownloadState.FAILED) DownloadFailure.YOUTUBE else null
            val download =
                repository(
                        FakeDownloadDao(listOf(row(state = state, failure = failure))),
                        backgroundScope,
                    )
                    .downloads()
                    .first()
                    .single()
            assertEquals(state == DownloadState.DOWNLOADED, download.finishedAt != null, "$state")
        }
    }

    @Test
    fun `removing a download that no writer uses deletes its folder`() = runTest {
        for (state in DownloadState.entries - DownloadState.DOWNLOADING) {
            val folder = folderWithFile("folder-$state")
            val dao = FakeDownloadDao(listOf(row(state = state, folder = folder.name)))

            repository(dao, backgroundScope).remove(VIDEO.id)

            assertEquals(listOf("remove aaaaaaaaaaa"), dao.calls)
            assertFalse(folder.exists(), "$state")
        }
    }

    @Test
    fun `removing a running download leaves its folder to the job`() = runTest {
        val folder = folderWithFile("folder-1")
        val dao = FakeDownloadDao(listOf(row(state = DownloadState.DOWNLOADING)))

        repository(dao, backgroundScope).remove(VIDEO.id)

        assertEquals(listOf("remove aaaaaaaaaaa"), dao.calls)
        assertTrue(folder.exists())
    }

    @Test
    fun `removing a video with no download deletes nothing`() = runTest {
        val folder = folderWithFile("folder-1")
        val dao = FakeDownloadDao()

        repository(dao, backgroundScope).remove(VIDEO.id)

        assertEquals(listOf("remove aaaaaaaaaaa"), dao.calls)
        assertTrue(folder.exists())
        assertEquals(0, scheduler.starts)
    }

    @Test
    fun `a remove finishes after its caller is cancelled`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val folder = folderWithFile("folder-1")
        val dao = FakeDownloadDao(listOf(row(state = DownloadState.PAUSED)), gate = gate)
        val repository = repository(dao, backgroundScope)

        val caller = launch { repository.remove(VIDEO.id) }
        runCurrent()
        caller.cancel()
        gate.complete(Unit)
        runCurrent()

        assertEquals(listOf("remove aaaaaaaaaaa"), dao.calls)
        assertFalse(folder.exists())
    }

    @Test
    fun `the bytes in use are the database's sum`() = runTest {
        val rows =
            listOf(
                row("aaaaaaaaaaa", DownloadState.DOWNLOADED, downloadedBytes = 2_500),
                row("bbbbbbbbbbb", DownloadState.PAUSED, downloadedBytes = 1_100),
            )

        assertEquals(
            3_600L,
            repository(FakeDownloadDao(rows), backgroundScope).bytesInUse().first(),
        )
    }

    @Test
    fun `the bytes in use skip a sum that didn't change`() = runTest {
        val dao = FakeDownloadDao(bytesInUse = flowOf(0L, 420L, 420L, 1_000L, 1_000L, 0L))

        assertEquals(
            listOf(0L, 420L, 1_000L, 0L),
            repository(dao, backgroundScope).bytesInUse().toList(),
        )
    }

    @Test
    fun `the bytes in use add the saved thumbnails of finished downloads`() = runTest {
        val rows =
            listOf(
                row("aaaaaaaaaaa", DownloadState.DOWNLOADED, downloadedBytes = 2_500, folder = "a"),
                row("bbbbbbbbbbb", DownloadState.DOWNLOADED, downloadedBytes = 1_000, folder = "b"),
                row("ccccccccccc", DownloadState.PAUSED, downloadedBytes = 1_100, folder = "c"),
            )
        saveThumbnail("a", size = 30)
        // A paused download's folder holds no saved thumbnail, and the DAO doesn't list it.
        saveThumbnail("c", size = 7)

        // b's save failed, so it has no file and adds nothing.
        assertEquals(
            4_630L,
            repository(FakeDownloadDao(rows), backgroundScope).bytesInUse().first(),
        )
    }

    @Test
    fun `the thumbnails are read only when the finished folders change`() = runTest {
        val recorded = MutableStateFlow(1_000L)
        val folders = MutableStateFlow(listOf("a"))
        // Room sends the same list again after every write to the table, as a progress write.
        val resent = MutableSharedFlow<List<String>>(replay = 1)
        backgroundScope.launch { folders.collect { resent.emit(it) } }
        saveThumbnail("a", size = 30)
        val dao = FakeDownloadDao(bytesInUse = recorded, finishedFolders = resent)
        val sums = mutableListOf<Long>()
        backgroundScope.launch { repository(dao, backgroundScope).bytesInUse().toList(sums) }
        runCurrent()
        assertEquals(listOf(1_030L), sums)

        // The file changes, then a progress write sends the same folders again with a new sum.
        saveThumbnail("a", size = 50)
        recorded.value = 1_200L
        resent.emit(listOf("a"))
        runCurrent()
        assertEquals(listOf(1_030L, 1_230L), sums)

        // A download finishes: the list changes, so the files are read again.
        saveThumbnail("b", size = 5)
        folders.value = listOf("a", "b")
        runCurrent()
        assertEquals(listOf(1_030L, 1_230L, 1_255L), sums)

        // Both are removed.
        recorded.value = 0L
        folders.value = emptyList()
        runCurrent()
        assertEquals(0L, sums.last())
    }
}
