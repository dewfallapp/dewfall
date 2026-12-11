package io.github.dewfallapp.core.data.download

import io.github.dewfallapp.core.data.storage.StorageLimitRepository
import io.github.dewfallapp.core.logging.LogLevel
import io.github.dewfallapp.core.logging.LogWriter
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.Download
import io.github.dewfallapp.core.model.DownloadStatus
import io.github.dewfallapp.core.model.SpaceWait
import io.github.dewfallapp.core.model.StorageLimit
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.core.model.VideoSummary
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val GB = 1_000_000_000L

/** Only the space that downloads take, which the space under the limit reads. */
private class SpaceOnly(private val bytes: Flow<Long>) : DownloadsRepository {
    override fun bytesInUse(): Flow<Long> = bytes

    override fun statuses(): Flow<Map<VideoId, DownloadStatus>> = error("Not used")

    override fun status(videoId: VideoId): Flow<DownloadStatus> = error("Not used")

    override suspend fun download(video: VideoSummary) = error("Not used")

    override suspend fun pause(videoId: VideoId) = error("Not used")

    override fun savedVideo(videoId: VideoId): Flow<VideoSummary?> = error("Not used")

    override fun downloads(): Flow<List<Download>> = error("Not used")

    override suspend fun remove(videoId: VideoId) = error("Not used")

    override fun spaceWait(): Flow<SpaceWait?> = error("Not used")
}

/** The limit for downloads, which a test changes, or null while it can't be read. */
internal class Limits(initial: StorageLimit?) : StorageLimitRepository {
    val forDownloads = MutableStateFlow(initial)

    override val limit: Flow<StorageLimit> = forDownloads.map { it ?: StorageLimit.DEFAULT }

    override val limitForDownloads: Flow<StorageLimit?> = forDownloads

    override suspend fun set(limit: StorageLimit) {
        forDownloads.value = limit
    }
}

// runCurrent is still marked experimental.
@OptIn(ExperimentalCoroutinesApi::class)
class LimitedDownloadSpaceTest {
    private val video = VideoId("aaaaaaaaaaa")
    private val lines = mutableListOf<String>()
    private val logger = Logger(LogWriter { _, _, text -> lines += text }, LogLevel.DEBUG)

    @Test
    fun `the budget is the limit less the other downloads and the reserve`() = runTest {
        val dao = FakeDownloadDao(rows = listOf(row(downloadedBytes = 2 * GB)))
        val space =
            LimitedDownloadSpace(
                SpaceOnly(MutableStateFlow(9 * GB)),
                dao,
                Limits(StorageLimit.GB_10),
                backgroundScope,
                logger,
            )

        // 9 GB in all, 2 GB of them this video's own, so the others take 7 GB.
        assertEquals(3 * GB - 500, space.budgetFor(video, reserve = 500).left())
    }

    @Test
    fun `a video with no row counts nothing of its own`() = runTest {
        val space =
            LimitedDownloadSpace(
                SpaceOnly(MutableStateFlow(4 * GB)),
                FakeDownloadDao(),
                Limits(StorageLimit.GB_5),
                backgroundScope,
                logger,
            )

        assertEquals(1 * GB, space.budgetFor(video, reserve = 0).left())
    }

    @Test
    fun `at and above the limit the budget is nothing or less`() = runTest {
        val space =
            LimitedDownloadSpace(
                SpaceOnly(MutableStateFlow(5 * GB)),
                FakeDownloadDao(),
                Limits(StorageLimit.GB_5),
                backgroundScope,
                logger,
            )

        assertEquals(0, space.budgetFor(video, reserve = 0).left())
        assertEquals(-1, space.budgetFor(video, reserve = 1).left())
    }

    @Test
    fun `a budget follows a limit changed after it was made`() = runTest {
        val limits = Limits(StorageLimit.GB_10)
        val space =
            LimitedDownloadSpace(
                SpaceOnly(MutableStateFlow(4 * GB)),
                FakeDownloadDao(),
                limits,
                backgroundScope,
                logger,
            )
        val budget = space.budgetFor(video, reserve = 0)

        assertNull(budget.limitRead())
        assertEquals(6 * GB, budget.left())
        assertEquals(StorageLimit.GB_10, budget.limitRead())

        limits.set(StorageLimit.GB_5)
        runCurrent()

        assertEquals(1 * GB, budget.left())
        // It names the limit that its last left() compared.
        assertEquals(StorageLimit.GB_5, budget.limitRead())
    }

    @Test
    fun `an unreadable limit leaves less than no room, and the stored limit comes back`() =
        runTest {
            val limits = Limits(null)
            val space =
                LimitedDownloadSpace(
                    SpaceOnly(MutableStateFlow(1 * GB)),
                    FakeDownloadDao(),
                    limits,
                    backgroundScope,
                    logger,
                )
            val budget = space.budgetFor(video, reserve = 0)

            assertEquals(-1, budget.left())
            assertNull(budget.limitRead())
            limits.forDownloads.value = StorageLimit.GB_5
            runCurrent()
            assertEquals(4 * GB, budget.left())
            assertEquals(StorageLimit.GB_5, budget.limitRead())
        }

    @Test
    fun `a space that can't be read leaves less than no room and is logged`() = runTest {
        val space =
            LimitedDownloadSpace(
                SpaceOnly(flow { throw IOException("unreadable") }),
                FakeDownloadDao(),
                Limits(StorageLimit.GB_50),
                backgroundScope,
                logger,
            )

        val budget = space.budgetFor(video, reserve = 0)
        assertEquals(-1, budget.left())
        assertEquals(1, lines.size)
        assertTrue(lines.single().startsWith("Download space unreadable"))
        // The limit itself could be read, so the budget still names it.
        assertEquals(StorageLimit.GB_50, budget.limitRead())
    }

    @Test
    fun `a row that can't be read leaves less than no room`() = runTest {
        val space =
            LimitedDownloadSpace(
                SpaceOnly(MutableStateFlow(1 * GB)),
                FakeDownloadDao(rowError = IllegalStateException("damaged")),
                Limits(StorageLimit.GB_50),
                backgroundScope,
                logger,
            )

        assertEquals(-1, space.budgetFor(video, reserve = 0).left())
    }
}
