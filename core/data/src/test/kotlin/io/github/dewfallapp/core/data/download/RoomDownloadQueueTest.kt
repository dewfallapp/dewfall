package io.github.dewfallapp.core.data.download

import io.github.dewfallapp.core.data.database.FixedClock
import io.github.dewfallapp.core.database.AppDownloadDao
import io.github.dewfallapp.core.database.DownloadEntity
import io.github.dewfallapp.core.database.DownloadHistoryEntity
import io.github.dewfallapp.core.database.DownloadQueueDao
import io.github.dewfallapp.core.database.DownloadState
import io.github.dewfallapp.core.database.SpaceWaitEntity
import io.github.dewfallapp.core.database.VideoEntity
import io.github.dewfallapp.core.model.DownloadFailure
import io.github.dewfallapp.core.model.StorageLimit
import io.github.dewfallapp.core.model.Thumbnail
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.core.model.VideoKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.test.runTest

private val NOW = Instant.parse("2026-11-26T12:00:00Z")

/** Names folders folder-1, folder-2 and on, as the random names would be. */
private class Folders : FolderNames {
    private var count = 0

    override fun next() = "folder-${++count}"
}

/** A saved video of the inbox, published at [published]. */
private fun video(id: String, published: Instant?) =
    VideoEntity(
        id = id,
        channelId = "UCaaaaaaaaaaaaaaaaaaaaaa",
        channelName = "Kettle and Crumb",
        title = "A video",
        durationMs = 600_000,
        publishedAt = published,
        publishedApproximate = false,
        kind = VideoKind.VIDEO,
        thumbnails = THUMBNAILS,
        firstSeenAt = NOW,
        listingNumber = 1,
        listPosition = 0,
    )

/** Made-up thumbnail links, never real ones. */
private val THUMBNAILS =
    listOf(
        Thumbnail("https://i.ytimg.com/vi/aaaaaaaaaaa/default.jpg", width = 120, height = 90),
        Thumbnail("https://i.ytimg.com/vi/aaaaaaaaaaa/hqdefault.jpg", width = 480, height = 360),
    )

/** Answers claimNext with [next] and queuedStates with [states], and records the writes. */
private class FakeDownloadQueueDao(
    private val next: DownloadEntity? = null,
    private val states: List<DownloadState> = emptyList(),
) : DownloadQueueDao() {
    val calls = mutableListOf<String>()

    override suspend fun queuedStates() = states

    override suspend fun claimNext(now: Instant) = next

    override suspend fun setFormats(
        videoId: String,
        videoItag: Int,
        videoMime: String,
        videoBytes: Long?,
        audioItag: Int?,
        audioMime: String?,
        audioBytes: Long?,
        audioTrack: String?,
        now: Instant,
    ): Int {
        calls +=
            "formats $videoId $videoItag $videoMime $videoBytes $audioItag $audioMime " +
                "$audioBytes $audioTrack $now"
        return 1
    }

    override suspend fun markFailed(
        videoId: String,
        failure: DownloadFailure,
        keepBytes: Boolean,
        now: Instant,
    ) = error("Not used")

    override suspend fun fail(
        videoId: String,
        failure: DownloadFailure,
        keepBytes: Boolean,
        now: Instant,
    ): Int {
        calls += "fail $videoId $failure $keepBytes $now"
        return 0
    }

    override suspend fun resetDownloading(now: Instant) = error("Not used")

    override suspend fun nextWaiting() = error("Not used")

    override suspend fun markDownloading(videoId: String, now: Instant) = error("Not used")

    override suspend fun forgetFormats(videoId: String, now: Instant) = error("Not used")

    override suspend fun clearFormats(videoId: String, now: Instant) = error("Not used")

    override suspend fun setProgress(videoId: String, bytes: Long, now: Instant) = error("Not used")

    override suspend fun backToWaiting(videoId: String, youtubeTries: Int, now: Instant) =
        error("Not used")

    override suspend fun finish(videoId: String, bytes: Long, now: Instant) = error("Not used")

    override suspend fun waitForSpace(
        videoId: String,
        youtubeTries: Int,
        limitBytes: Long?,
        now: Instant,
    ): Int {
        calls += "waitForSpace $videoId $youtubeTries $limitBytes $now"
        return 1
    }

    override suspend fun markDownloaded(videoId: String, bytes: Long, now: Instant) =
        error("Not used")

    override suspend fun byApp(videoId: String) = error("Not used")

    override suspend fun queueRow(videoId: String) = error("Not used")

    override suspend fun spaceWaitExists() = error("Not used")

    override suspend fun spaceWaitHolds() = error("Not used")

    override suspend fun insertSpaceWait(wait: SpaceWaitEntity) = error("Not used")

    override suspend fun deleteSpaceWait() = error("Not used")

    override suspend fun clearSpaceWaitBytes() = error("Not used")

    override suspend fun recordSpaceWaitBytes(videoId: String) = error("Not used")

    override suspend fun spaceWaitUnderLimit(limitBytes: Long?) = error("Not used")

    override suspend fun recordSpaceWaitLimit(limitBytes: Long?) = error("Not used")
}

/**
 * Answers claimNextForApp with [next], appCandidates with [candidates] and failureOf with
 * [failure], and records the writes.
 */
private class FakeAppDownloadDao(
    private val next: DownloadEntity? = null,
    private val candidates: List<VideoEntity> = emptyList(),
    private val failure: DownloadFailure? = null,
) : AppDownloadDao() {
    val calls = mutableListOf<String>()
    var queued: List<DownloadEntity> = emptyList()

    override suspend fun claimNextForApp(now: Instant) = next

    override suspend fun appCandidates(video: VideoKind): List<VideoEntity> {
        calls += "candidates $video"
        return candidates
    }

    override suspend fun queueForApp(rows: List<DownloadEntity>): Int {
        queued = rows
        return rows.size
    }

    override suspend fun removeLeftInbox(video: VideoKind): Int {
        calls += "removeLeftInbox $video"
        return 2
    }

    override suspend fun failureOf(videoId: String) = failure

    override suspend fun countAppQueued(): Int {
        calls += "countAppQueued"
        return 4
    }

    override suspend fun resetUserDownloading(now: Instant): Int {
        calls += "resetUser $now"
        return 1
    }

    override suspend fun pauseQueued(now: Instant): Int {
        calls += "pauseQueued $now"
        return 1
    }

    override suspend fun nextAppWaiting() = error("Not used")

    override suspend fun markAppDownloading(videoId: String, now: Instant) = error("Not used")

    override suspend fun insertAppRows(rows: List<DownloadEntity>) = error("Not used")

    override suspend fun insertHistory(rows: List<DownloadHistoryEntity>) = error("Not used")

    override suspend fun spaceWaitIsOver() = error("Not used")

    override suspend fun deleteSpaceWait() = error("Not used")

    override suspend fun clearSpaceWaitBytes() = error("Not used")

    override suspend fun leftInboxHoldsBytes(video: VideoKind) = error("Not used")

    override suspend fun deleteLeftInbox(video: VideoKind) = error("Not used")
}

class RoomDownloadQueueTest {
    private fun queue(dao: FakeDownloadQueueDao, scope: CoroutineScope) =
        RoomDownloadQueue(dao, FakeDownloadDao(), FakeAppDownloadDao(), FixedClock(NOW), scope)

    private fun appQueue(dao: FakeAppDownloadDao, scope: CoroutineScope) =
        RoomAppDownloadQueue(dao, FixedClock(NOW), Folders(), scope)

    @Test
    fun `a claimed row with a video and an audio format keeps both, with the track`() = runTest {
        val row =
            row(
                    state = DownloadState.DOWNLOADING,
                    videoItag = 136,
                    videoBytes = 800,
                    audioItag = 251,
                    audioBytes = 200,
                    downloadedBytes = 300,
                )
                .copy(audioTrack = "en.4", youtubeTries = 2, thumbnails = THUMBNAILS)

        val claimed = queue(FakeDownloadQueueDao(next = row), backgroundScope).claimNext()!!

        assertEquals(VideoId("aaaaaaaaaaa"), claimed.videoId)
        assertEquals("folder-1", claimed.folder)
        assertEquals(
            ChosenFormats(
                ChosenFormat(136, "video/mp4", 800),
                ChosenFormat(251, "audio/webm", 200, track = "en.4"),
            ),
            claimed.chosen,
        )
        assertEquals(300, claimed.downloadedBytes)
        assertEquals(2, claimed.youtubeTries)
        assertEquals(THUMBNAILS, claimed.thumbnails)
    }

    @Test
    fun `a claimed row with one format that has both keeps no audio`() = runTest {
        val row = row(state = DownloadState.DOWNLOADING, videoItag = 18, videoBytes = 500)

        val claimed = queue(FakeDownloadQueueDao(next = row), backgroundScope).claimNext()!!

        assertEquals(
            ChosenFormats(ChosenFormat(18, "video/mp4", 500), audio = null),
            claimed.chosen,
        )
    }

    @Test
    fun `a claimed row with no formats yet has none`() = runTest {
        val claimed =
            queue(
                    FakeDownloadQueueDao(next = row(state = DownloadState.DOWNLOADING)),
                    backgroundScope,
                )
                .claimNext()!!

        assertNull(claimed.chosen)
    }

    @Test
    fun `a wait for space is written with the clock's time`() = runTest {
        val dao = FakeDownloadQueueDao()

        assertEquals(
            true,
            queue(dao, backgroundScope)
                .waitForSpace(VideoId("aaaaaaaaaaa"), youtubeTries = 2, StorageLimit.GB_5),
        )

        assertEquals(listOf("waitForSpace aaaaaaaaaaa 2 5000000000 $NOW"), dao.calls)
    }

    @Test
    fun `no waiting row claims nothing`() = runTest {
        assertNull(queue(FakeDownloadQueueDao(), backgroundScope).claimNext())
    }

    @Test
    fun `formats are written with the audio track, and a write says whether it changed a row`() =
        runTest {
            val dao = FakeDownloadQueueDao()
            val queue = queue(dao, backgroundScope)
            val chosen =
                ChosenFormats(
                    ChosenFormat(136, "video/mp4", 800),
                    ChosenFormat(251, "audio/webm", null, track = "en.4"),
                )

            assertEquals(true, queue.setFormats(VideoId("aaaaaaaaaaa"), chosen))
            assertEquals(
                false,
                queue.fail(VideoId("aaaaaaaaaaa"), DownloadFailure.NO_SPACE, keepBytes = true),
            )

            assertEquals(
                listOf(
                    "formats aaaaaaaaaaa 136 video/mp4 800 251 audio/webm null en.4 $NOW",
                    "fail aaaaaaaaaaa NO_SPACE true $NOW",
                ),
                dao.calls,
            )
        }

    @Test
    fun `queued states come through, and the checks read them`() = runTest {
        val queue =
            queue(
                FakeDownloadQueueDao(
                    states = listOf(DownloadState.WAITING, DownloadState.DOWNLOADING),
                ),
                backgroundScope,
            )

        assertEquals(listOf(QueueState.WAITING, QueueState.DOWNLOADING), queue.queuedStates())
        assertEquals(true, queue.hasQueued())
        assertEquals(true, queue.hasDownloading())
        val idle = queue(FakeDownloadQueueDao(states = emptyList()), backgroundScope)
        assertEquals(false, idle.hasQueued())
        assertEquals(false, idle.hasDownloading())
    }

    @Test
    fun `the app's queueing builds waiting rows of its own, each with a new folder`() = runTest {
        val published = Instant.parse("2026-11-25T08:00:00Z")
        val dao =
            FakeAppDownloadDao(
                candidates = listOf(video("bbbbbbbbbbb", published), video("ccccccccccc", null)),
            )

        val queued = appQueue(dao, backgroundScope).queueForApp()

        assertEquals(2, queued)
        assertEquals(listOf("candidates VIDEO"), dao.calls)
        val (first, second) = dao.queued
        assertEquals("bbbbbbbbbbb", first.videoId)
        assertEquals("folder-1", first.folder)
        assertEquals("ccccccccccc", second.videoId)
        assertEquals("folder-2", second.folder)
        for (row in dao.queued) {
            assertTrue(row.byApp)
            assertEquals(DownloadState.WAITING, row.state)
            assertEquals(NOW, row.requestedAt)
            assertEquals(THUMBNAILS, row.thumbnails)
            assertEquals("Kettle and Crumb", row.channelName)
            assertEquals(0, row.downloadedBytes)
        }
        assertEquals(published, first.publishedAt)
    }

    @Test
    fun `with nothing new the app's queueing writes nothing`() = runTest {
        val dao = FakeAppDownloadDao()

        assertEquals(0, appQueue(dao, backgroundScope).queueForApp())
        assertEquals(emptyList(), dao.queued)
    }

    @Test
    fun `the app's claim keeps the mark, and the reads come through`() = runTest {
        val dao =
            FakeAppDownloadDao(
                next = row(state = DownloadState.DOWNLOADING).copy(byApp = true),
                failure = DownloadFailure.NO_SPACE,
            )
        val queue = appQueue(dao, backgroundScope)

        assertTrue(queue.claimNextForApp()!!.byApp)
        assertEquals(2, queue.removeLeftInbox())
        assertEquals(DownloadFailure.NO_SPACE, queue.failure(VideoId("aaaaaaaaaaa")))
        assertEquals(4, queue.countForApp())
        assertEquals(listOf("removeLeftInbox VIDEO", "countAppQueued"), dao.calls)
    }

    @Test
    fun `the reset leaves the app's rows when asked, and a Stop pauses only the user's`() =
        runTest {
            val appDao = FakeAppDownloadDao()
            val queue =
                RoomDownloadQueue(
                    FakeDownloadQueueDao(),
                    FakeDownloadDao(),
                    appDao,
                    FixedClock(NOW),
                    backgroundScope,
                )

            queue.resetDownloading(appRows = false)
            queue.pauseQueued()

            assertEquals(listOf("resetUser $NOW", "pauseQueued $NOW"), appDao.calls)
        }
}
