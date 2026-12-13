package io.github.dewfallapp.core.data.subtitles

import io.github.dewfallapp.core.data.database.FixedClock
import io.github.dewfallapp.core.data.download.FakeDownloadDao
import io.github.dewfallapp.core.data.download.row
import io.github.dewfallapp.core.database.ChannelEntity
import io.github.dewfallapp.core.database.SubtitleLineEntity
import io.github.dewfallapp.core.database.SubtitlesDao
import io.github.dewfallapp.core.database.SubtitlesState
import io.github.dewfallapp.core.database.VideoDao
import io.github.dewfallapp.core.database.VideoEntity
import io.github.dewfallapp.core.database.VideoSubtitlesEntity
import io.github.dewfallapp.core.logging.LogLevel
import io.github.dewfallapp.core.logging.LogWriter
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.ChannelId
import io.github.dewfallapp.core.model.SubtitleLine
import io.github.dewfallapp.core.model.SubtitleTrack
import io.github.dewfallapp.core.model.Thumbnail
import io.github.dewfallapp.core.model.VideoDetails
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.core.model.VideoKind
import io.github.dewfallapp.core.model.YouTubeError
import io.github.dewfallapp.core.model.YouTubeResult
import io.github.dewfallapp.core.youtube.SubtitlesRemoteDataSource
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private val NOW = Instant.parse("2026-12-13T10:00:00Z")
private val EARLIER = Instant.parse("2026-12-12T22:00:00Z")
private const val ID = "dQw4w9WgXcQ"
private val VIDEO = VideoId(ID)
private const val TITLE = "Sharpening a card scraper"
private const val CHANNEL = "UCbbbbbbbbbbbbbbbbbbbbbb"
private const val LINE_TEXT = "Burnish the edge at a slight angle"
private val THUMBS = listOf(Thumbnail("https://i.example.invalid/vi/x/hq.jpg", 480, 360))

private fun track(tag: String, auto: Boolean = false, link: String = "https://example.invalid/t1") =
    SubtitleTrack(VIDEO, tag, auto, link)

private val LINES =
    listOf(
        SubtitleLine(1_000.milliseconds, 3_500.milliseconds, "[Music]"),
        SubtitleLine(468_000.milliseconds, 472_500.milliseconds, LINE_TEXT),
    )

/** Keeps the rows in memory, as the database would, and records every write. */
private class FakeSubtitlesDao(
    private val wantError: Throwable? = null,
    private val saveError: Throwable? = null,
    private val failedError: Throwable? = null,
) : SubtitlesDao() {
    val rows = mutableMapOf<String, VideoSubtitlesEntity>()
    val savedLines = mutableMapOf<String, List<SubtitleLineEntity>>()
    val calls = mutableListOf<String>()

    override suspend fun state(videoId: String) = rows[videoId]

    override suspend fun lines(videoId: String) = savedLines[videoId].orEmpty()

    override suspend fun waiting(maxTries: Int) =
        rows.values
            .filter { it.state == SubtitlesState.WAITING && it.tries < maxTries }
            .sortedWith(compareBy(nullsFirst()) { row: VideoSubtitlesEntity -> row.triedAt })
            .map { it.videoId }

    override suspend fun insertIfMissing(row: VideoSubtitlesEntity) {
        rows.putIfAbsent(row.videoId, row)
    }

    override suspend fun waitAgain(videoId: String) {
        val row = rows.getValue(videoId)
        if (row.state != SubtitlesState.SAVED) {
            rows[videoId] = row.copy(state = SubtitlesState.WAITING, tries = 0)
        }
    }

    override suspend fun want(videoId: String): Boolean {
        wantError?.let { throw it }
        calls += "want"
        return super.want(videoId)
    }

    override suspend fun deleteLines(videoId: String) {
        savedLines.remove(videoId)
    }

    override suspend fun insertLines(lines: List<SubtitleLineEntity>) {
        for ((videoId, videoLines) in lines.groupBy { it.videoId }) {
            savedLines[videoId] = videoLines
        }
    }

    override suspend fun update(row: VideoSubtitlesEntity): Int {
        if (row.videoId !in rows) return 0
        rows[row.videoId] = row
        return 1
    }

    override suspend fun save(row: VideoSubtitlesEntity, lines: List<SubtitleLineEntity>) {
        saveError?.let { throw it }
        calls += "save"
        super.save(row, lines)
    }

    override suspend fun setNone(videoId: String, now: Instant) {
        calls += "none"
        change(videoId) { it.copy(state = SubtitlesState.NONE, triedAt = now) }
    }

    override suspend fun setUnavailable(videoId: String, now: Instant) {
        calls += "unavailable"
        change(videoId) { it.copy(state = SubtitlesState.UNAVAILABLE, triedAt = now) }
    }

    override suspend fun failed(videoId: String, now: Instant) {
        failedError?.let { throw it }
        calls += "failed"
        change(videoId) {
            it.copy(state = SubtitlesState.WAITING, tries = it.tries + 1, triedAt = now)
        }
    }

    // The saves never delete by age; RoomOldSubtitlesTest covers that query's caller.
    override suspend fun deleteOlderThan(cutoff: Instant, maxTries: Int): Int =
        error("The saves never delete by age")

    private fun change(videoId: String, change: (VideoSubtitlesEntity) -> VideoSubtitlesEntity) {
        val row = rows[videoId] ?: return
        if (row.state != SubtitlesState.SAVED) rows[videoId] = change(row)
    }
}

/** Answers with the next of [tracks] and [lines] each time, and records each call. */
private class FakeRemote(
    private val tracks: MutableList<YouTubeResult<List<SubtitleTrack>>> = mutableListOf(),
    private val lines: MutableList<YouTubeResult<List<SubtitleLine>>> = mutableListOf(),
    private val gate: CompletableDeferred<Unit>? = null,
    private val onTracks: () -> Unit = {},
) : SubtitlesRemoteDataSource {
    val calls = mutableListOf<String>()

    override suspend fun subtitleTracks(videoId: VideoId): YouTubeResult<List<SubtitleTrack>> {
        calls += "tracks"
        onTracks()
        gate?.await()
        return tracks.removeAt(0)
    }

    override suspend fun subtitleLines(track: SubtitleTrack): YouTubeResult<List<SubtitleLine>> {
        calls += "lines ${track.url}"
        return lines.removeAt(0)
    }
}

/** Answers [video] for its one ID. */
private class FakeVideoDao(private val video: VideoEntity? = null) : VideoDao() {
    override suspend fun video(id: String): VideoEntity? = video?.takeIf { it.id == id }

    override fun channelVideos(channelId: String): Flow<List<VideoEntity>> = emptyFlow()

    override fun inboxVideos(video: VideoKind): Flow<List<VideoEntity>> = emptyFlow()

    override suspend fun highestListingNumber(): Long? = error("Not used")

    override suspend fun videosWithIds(ids: List<String>): List<VideoEntity> = error("Not used")

    override suspend fun insertVideos(videos: List<VideoEntity>) = error("Not used")

    override suspend fun updateVideos(videos: List<VideoEntity>) = error("Not used")

    override suspend fun channelWithId(id: String): ChannelEntity? = error("Not used")

    override suspend fun updateChannel(channel: ChannelEntity) = error("Not used")
}

private fun inboxVideo() =
    VideoEntity(
        id = ID,
        channelId = CHANNEL,
        channelName = "Tidewater Woodshop",
        title = TITLE,
        durationMs = 754_000,
        publishedAt = null,
        publishedApproximate = false,
        kind = VideoKind.VIDEO,
        thumbnails = THUMBS,
        firstSeenAt = EARLIER,
        listingNumber = 1,
        listPosition = 0,
    )

private fun youTubeDetails() =
    VideoDetails(
        id = VIDEO,
        title = TITLE,
        channelId = ChannelId(CHANNEL),
        channelName = "Tidewater Woodshop",
        channelAvatars = emptyList(),
        description = "",
        duration = 12.minutes,
        published = null,
        thumbnails = THUMBS,
        isLive = false,
    )

// runCurrent is still marked experimental.
@OptIn(ExperimentalCoroutinesApi::class)
class RoomSubtitleSavesTest {
    private val logLines = mutableListOf<String>()
    private val logger =
        Logger(LogWriter { _, tag, text -> logLines += "$tag $text" }, LogLevel.DEBUG)
    private val detailsCalls = mutableListOf<VideoId>()

    private fun TestScope.saves(
        dao: FakeSubtitlesDao = FakeSubtitlesDao(),
        remote: FakeRemote = FakeRemote(),
        downloads: FakeDownloadDao = FakeDownloadDao(),
        videos: FakeVideoDao = FakeVideoDao(),
        details: YouTubeResult<VideoDetails> = YouTubeResult.Success(youTubeDetails()),
        phone: List<Locale> = listOf(Locale.forLanguageTag("en-GB")),
        scope: CoroutineScope = backgroundScope,
    ) =
        RoomSubtitleSaves(
            subtitlesDao = dao,
            reader =
                SubtitleReader(
                    downloadDao = downloads,
                    videoDao = videos,
                    videoDetails = { id ->
                        detailsCalls += id
                        details
                    },
                    remote = remote,
                    phoneLanguages = { phone },
                ),
            clock = FixedClock(NOW),
            scope = scope,
            logger = logger,
        )

    private fun savingRemote(tracks: List<SubtitleTrack> = listOf(track("en"))) =
        FakeRemote(
            tracks = mutableListOf(YouTubeResult.Success(tracks)),
            lines = mutableListOf(YouTubeResult.Success(LINES)),
        )

    @Test
    fun `a watch mark records the save, then saves every line with the download's details`() =
        runTest {
            val dao = FakeSubtitlesDao()
            val remote = savingRemote(listOf(track("de"), track("en", auto = true)))
            val download = row(videoId = ID).copy(thumbnails = THUMBS)
            val saves = saves(dao, remote, downloads = FakeDownloadDao(rows = listOf(download)))

            saves.afterWatched(VIDEO)
            assertEquals(SubtitlesState.WAITING, dao.rows.getValue(ID).state)
            assertEquals(emptyList(), remote.calls)

            runCurrent()

            assertEquals(
                VideoSubtitlesEntity(
                    videoId = ID,
                    state = SubtitlesState.SAVED,
                    languageTag = "en",
                    autoGenerated = true,
                    title = "A video",
                    channelId = "UCaaaaaaaaaaaaaaaaaaaaaa",
                    channelName = "Kettle and Crumb",
                    durationMs = 600_000,
                    thumbnails = THUMBS,
                    savedAt = NOW,
                    tries = 0,
                    triedAt = NOW,
                ),
                dao.rows.getValue(ID),
            )
            assertEquals(
                listOf(
                    SubtitleLineEntity(
                        videoId = ID,
                        startMs = 1_000,
                        endMs = 3_500,
                        text = "[Music]",
                    ),
                    SubtitleLineEntity(
                        videoId = ID,
                        startMs = 468_000,
                        endMs = 472_500,
                        text = LINE_TEXT,
                    ),
                ),
                dao.savedLines.getValue(ID),
            )
            assertEquals(emptyList(), detailsCalls)
        }

    @Test
    fun `without a download the details come from the saved inbox entry`() = runTest {
        val dao = FakeSubtitlesDao()
        val saves = saves(dao, savingRemote(), videos = FakeVideoDao(inboxVideo()))

        saves.afterWatched(VIDEO)
        runCurrent()

        val row = dao.rows.getValue(ID)
        assertEquals(TITLE to 754_000L, row.title to row.durationMs)
        assertEquals(CHANNEL, row.channelId)
        assertEquals(emptyList(), detailsCalls)
    }

    @Test
    fun `with neither the details come from YouTube`() = runTest {
        val dao = FakeSubtitlesDao()
        val saves = saves(dao, savingRemote())

        saves.afterWatched(VIDEO)
        runCurrent()

        val row = dao.rows.getValue(ID)
        assertEquals(
            listOf(TITLE, CHANNEL, "Tidewater Woodshop"),
            listOf(row.title, row.channelId, row.channelName),
        )
        assertEquals(12.minutes.inWholeMilliseconds, row.durationMs)
        assertEquals(THUMBS, row.thumbnails)
        assertEquals(listOf(VIDEO), detailsCalls)
    }

    @Test
    fun `saved subtitles send nothing`() = runTest {
        val dao = FakeSubtitlesDao()
        val remote = FakeRemote()
        dao.rows[ID] = VideoSubtitlesEntity(videoId = ID, state = SubtitlesState.SAVED)
        val saves = saves(dao, remote)

        saves.afterWatched(VIDEO)
        runCurrent()
        val outcome = saves.trySave(VIDEO)

        assertEquals(SaveOutcome.ALREADY_SAVED, outcome)
        assertEquals(emptyList(), remote.calls)
        assertEquals(emptyList(), detailsCalls)
        assertEquals(listOf("want"), dao.calls)
    }

    @Test
    fun `no track, or a track with no line, is recorded as none`() = runTest {
        val noTrack = FakeSubtitlesDao()
        saves(noTrack, FakeRemote(tracks = mutableListOf(YouTubeResult.Success(emptyList()))))
            .afterWatched(VIDEO)
        val noLine = FakeSubtitlesDao()
        saves(
                noLine,
                FakeRemote(
                    tracks = mutableListOf(YouTubeResult.Success(listOf(track("en")))),
                    lines = mutableListOf(YouTubeResult.Success(emptyList())),
                ),
            )
            .afterWatched(VIDEO)
        runCurrent()

        for (dao in listOf(noTrack, noLine)) {
            assertEquals(SubtitlesState.NONE, dao.rows.getValue(ID).state)
            assertEquals(NOW, dao.rows.getValue(ID).triedAt)
        }
    }

    @Test
    fun `a video YouTube calls unavailable is recorded so, from the tracks or the details`() =
        runTest {
            val final =
                listOf(
                    YouTubeError.PRIVATE,
                    YouTubeError.AGE_RESTRICTED,
                    YouTubeError.COUNTRY_BLOCKED,
                    YouTubeError.MEMBERS_OR_PAID,
                    YouTubeError.CHANNEL_CLOSED,
                    YouTubeError.UNAVAILABLE,
                )
            for (error in final) {
                val fromTracks = FakeSubtitlesDao()
                val tracksRemote = FakeRemote(tracks = mutableListOf(YouTubeResult.Failure(error)))
                fromTracks.want(ID)
                saves(fromTracks, tracksRemote, videos = FakeVideoDao(inboxVideo())).trySave(VIDEO)
                val fromDetails = FakeSubtitlesDao()
                val detailsRemote = FakeRemote()
                fromDetails.want(ID)
                saves(fromDetails, detailsRemote, details = YouTubeResult.Failure(error))
                    .trySave(VIDEO)

                assertEquals(
                    SubtitlesState.UNAVAILABLE,
                    fromTracks.rows.getValue(ID).state,
                    "$error",
                )
                assertEquals(
                    SubtitlesState.UNAVAILABLE,
                    fromDetails.rows.getValue(ID).state,
                    "$error",
                )
                assertEquals(emptyList(), detailsRemote.calls, "$error")
            }
        }

    @Test
    fun `no connection, the bot check or a broken answer counts a failed try`() = runTest {
        for (error in listOf(YouTubeError.NETWORK, YouTubeError.BLOCKED, YouTubeError.BROKEN)) {
            val dao = FakeSubtitlesDao()
            dao.want(ID)
            val remote =
                FakeRemote(
                    tracks = mutableListOf(YouTubeResult.Success(listOf(track("en")))),
                    lines = mutableListOf(YouTubeResult.Failure(error)),
                )

            val outcome = saves(dao, remote, videos = FakeVideoDao(inboxVideo())).trySave(VIDEO)

            assertEquals(SaveOutcome.YOUTUBE_FAILED, outcome, "$error")
            assertEquals(
                SubtitlesState.WAITING to 1,
                dao.rows.getValue(ID).let { it.state to it.tries },
            )
            assertEquals(NOW, dao.rows.getValue(ID).triedAt)
        }
    }

    @Test
    fun `an expired link lists the tracks again once and reads the new link`() = runTest {
        val dao = FakeSubtitlesDao()
        val remote =
            FakeRemote(
                tracks =
                    mutableListOf(
                        YouTubeResult.Success(
                            listOf(track("en", link = "https://example.invalid/old")),
                        ),
                        YouTubeResult.Success(
                            listOf(track("en", link = "https://example.invalid/new")),
                        ),
                    ),
                lines =
                    mutableListOf(
                        YouTubeResult.Failure(YouTubeError.UNAVAILABLE),
                        YouTubeResult.Success(LINES),
                    ),
            )
        dao.want(ID)

        val outcome = saves(dao, remote, videos = FakeVideoDao(inboxVideo())).trySave(VIDEO)

        assertEquals(SaveOutcome.SAVED, outcome)
        assertEquals(
            listOf(
                "tracks",
                "lines https://example.invalid/old",
                "tracks",
                "lines https://example.invalid/new",
            ),
            remote.calls,
        )
        assertEquals(2, dao.savedLines.getValue(ID).size)
    }

    @Test
    fun `a link that expired twice counts a failed try`() = runTest {
        val dao = FakeSubtitlesDao()
        val remote =
            FakeRemote(
                tracks =
                    mutableListOf(
                        YouTubeResult.Success(listOf(track("en"))),
                        YouTubeResult.Success(listOf(track("en"))),
                    ),
                lines =
                    mutableListOf(
                        YouTubeResult.Failure(YouTubeError.UNAVAILABLE),
                        YouTubeResult.Failure(YouTubeError.UNAVAILABLE),
                    ),
            )
        dao.want(ID)

        val outcome = saves(dao, remote, videos = FakeVideoDao(inboxVideo())).trySave(VIDEO)

        assertEquals(SaveOutcome.VIDEO_FAILED, outcome)
        assertEquals(1, dao.rows.getValue(ID).tries)
        assertEquals(4, remote.calls.size)
    }

    @Test
    fun `a database failure in the save counts a failed try and is logged`() = runTest {
        val dao = FakeSubtitlesDao(saveError = IllegalStateException("closed"))
        dao.want(ID)

        val outcome = saves(dao, savingRemote(), videos = FakeVideoDao(inboxVideo())).trySave(VIDEO)

        assertEquals(SaveOutcome.PHONE_FAILED, outcome)
        assertEquals(1, dao.rows.getValue(ID).tries)
        assertTrue(logLines.any { "Subtitle save failed on the phone" in it })
    }

    @Test
    fun `a want that fails is logged, and the mark goes on`() = runTest {
        val remote = FakeRemote()
        val saves = saves(FakeSubtitlesDao(wantError = IllegalStateException("closed")), remote)

        saves.afterWatched(VIDEO)
        runCurrent()

        assertEquals(emptyList(), remote.calls)
        assertTrue(logLines.any { "Subtitle save not recorded" in it })
    }

    @Test
    fun `a failed try whose write fails is caught and logged`() = runTest {
        val dao = FakeSubtitlesDao(failedError = IllegalStateException("closed"))
        val remote = FakeRemote(tracks = mutableListOf(YouTubeResult.Failure(YouTubeError.NETWORK)))
        val saves = saves(dao, remote, videos = FakeVideoDao(inboxVideo()))

        saves.afterWatched(VIDEO)
        runCurrent()

        val messages = logLines.map { it.substringAfter(' ').substringBefore('\n') }
        assertTrue(messages.any { it.startsWith("Subtitle save failed") && "on the phone" !in it })
        assertEquals(
            SubtitlesState.WAITING to 0,
            dao.rows.getValue(ID).let { it.state to it.tries },
        )
    }

    @Test
    fun `two marks of one video at once save it once`() = runTest {
        val dao = FakeSubtitlesDao()
        val gate = CompletableDeferred<Unit>()
        val remote =
            FakeRemote(
                tracks = mutableListOf(YouTubeResult.Success(listOf(track("en")))),
                lines = mutableListOf(YouTubeResult.Success(LINES)),
                gate = gate,
            )
        val saves = saves(dao, remote, videos = FakeVideoDao(inboxVideo()))

        saves.afterWatched(VIDEO)
        runCurrent()
        saves.afterWatched(VIDEO)
        runCurrent()
        gate.complete(Unit)
        runCurrent()

        assertEquals(listOf("tracks", "lines https://example.invalid/t1"), remote.calls)
        assertEquals(listOf("want", "want", "save"), dao.calls)
        assertEquals(SubtitlesState.SAVED, dao.rows.getValue(ID).state)
    }

    @Test
    fun `a mark asks again for a save that found nothing before`() = runTest {
        val dao = FakeSubtitlesDao()
        dao.rows[ID] =
            VideoSubtitlesEntity(
                videoId = ID,
                state = SubtitlesState.NONE,
                tries = 3,
                triedAt = EARLIER,
            )
        val remote = savingRemote()
        val saves = saves(dao, remote, videos = FakeVideoDao(inboxVideo()))

        saves.afterWatched(VIDEO)
        assertEquals(
            SubtitlesState.WAITING to 0,
            dao.rows.getValue(ID).let { it.state to it.tries },
        )
        runCurrent()

        assertEquals(SubtitlesState.SAVED, dao.rows.getValue(ID).state)
    }

    @Test
    fun `a cancelled caller still leaves the launched try running`() = runTest {
        val dao = FakeSubtitlesDao()
        val gate = CompletableDeferred<Unit>()
        val remote =
            FakeRemote(
                tracks = mutableListOf(YouTubeResult.Success(listOf(track("en")))),
                lines = mutableListOf(YouTubeResult.Success(LINES)),
                gate = gate,
            )
        val saves = saves(dao, remote, videos = FakeVideoDao(inboxVideo()))

        val caller = launch { saves.afterWatched(VIDEO) }
        runCurrent()
        // The try waits at the gate while the caller is cancelled, so a try that ran in the
        // caller's job would be cancelled with it.
        assertEquals(listOf("tracks"), remote.calls)
        caller.cancel()
        gate.complete(Unit)
        runCurrent()

        assertEquals(SubtitlesState.SAVED, dao.rows.getValue(ID).state)
    }

    @Test
    fun `the log names only outcomes and counts`() = runTest {
        val saved = FakeSubtitlesDao()
        saves(saved, savingRemote(listOf(track("pt-BR")))).afterWatched(VIDEO)
        runCurrent()
        assertEquals("pt-BR", saved.rows.getValue(ID).languageTag)
        val failed = FakeSubtitlesDao(saveError = IllegalStateException(LINE_TEXT))
        failed.want(ID)
        saves(failed, savingRemote(listOf(track("pt-BR")))).trySave(VIDEO)

        assertTrue(logLines.isNotEmpty())
        for (line in logLines) {
            for (secret in
                listOf(ID, TITLE, CHANNEL, LINE_TEXT, "[Music]", "example.invalid", "pt-BR")) {
                assertFalse(secret in line.substringAfter(' '), "$secret in $line")
            }
            assertTrue(line.startsWith("Dewfall.Subtitles "), line)
        }
    }

    @Test
    fun `a finished download's record waits and sends nothing`() = runTest {
        val dao = FakeSubtitlesDao()
        dao.rows[OTHER] = waitingRow(OTHER).copy(state = SubtitlesState.NONE, tries = 3)
        val remote = FakeRemote()
        val saves = saves(dao, remote)

        saves.recordDownload(VIDEO)
        saves.recordDownload(VideoId(OTHER))

        assertEquals(emptyList(), remote.calls)
        assertEquals(SubtitlesState.WAITING, dao.rows.getValue(ID).state)
        assertEquals(SubtitlesState.WAITING, dao.rows.getValue(OTHER).state)
        assertEquals(0, dao.rows.getValue(OTHER).tries)
    }

    @Test
    fun `a finished download saves before it returns`() = runTest {
        val dao = FakeSubtitlesDao()
        val saves = saves(dao, savingRemote(), videos = FakeVideoDao(inboxVideo()))

        saves.afterDownload(VIDEO)

        assertEquals(SubtitlesState.SAVED, dao.rows.getValue(ID).state)
        assertEquals(2, dao.savedLines.getValue(ID).size)
    }

    @Test
    fun `a finished download of a saved video sends nothing`() = runTest {
        val dao = FakeSubtitlesDao()
        dao.rows[ID] = waitingRow(ID).copy(state = SubtitlesState.SAVED)
        val remote = FakeRemote()

        saves(dao, remote).afterDownload(VIDEO)

        assertEquals(emptyList(), remote.calls)
    }

    @Test
    fun `a finished download starts a waiting save's count again`() = runTest {
        val dao = FakeSubtitlesDao()
        dao.rows[ID] = waitingRow(ID).copy(tries = SAVE_TRIES)
        val remote = FakeRemote(tracks = mutableListOf(YouTubeResult.Failure(YouTubeError.NETWORK)))

        saves(dao, remote, videos = FakeVideoDao(inboxVideo())).afterDownload(VIDEO)

        assertEquals(1, dao.rows.getValue(ID).tries)
    }

    @Test
    fun `a finished download whose save fails on the phone doesn't throw`() = runTest {
        val wantFails = FakeSubtitlesDao(wantError = IllegalStateException("database"))
        saves(wantFails).afterDownload(VIDEO)
        assertTrue(logLines.any { "Subtitle save not recorded" in it })

        val failedFails = FakeSubtitlesDao(failedError = IllegalStateException("database"))
        val remote = FakeRemote(tracks = mutableListOf(YouTubeResult.Failure(YouTubeError.NETWORK)))
        saves(failedFails, remote, videos = FakeVideoDao(inboxVideo())).afterDownload(VIDEO)
        assertTrue(logLines.any { it.substringAfter(' ').startsWith("Subtitle save failed\n") })
    }

    @Test
    fun `the overnight retry tries the waiting saves, the one tried longest ago first`() = runTest {
        val dao = FakeSubtitlesDao()
        dao.rows[OTHER] = waitingRow(OTHER).copy(tries = 2, triedAt = EARLIER)
        dao.rows[ID] = waitingRow(ID).copy(tries = 1, triedAt = NOW)
        dao.rows[NEW] = waitingRow(NEW)
        val remote =
            FakeRemote(
                tracks =
                    mutableListOf(
                        YouTubeResult.Success(emptyList()),
                        YouTubeResult.Failure(YouTubeError.PRIVATE),
                        YouTubeResult.Success(listOf(track("en"))),
                    ),
                lines = mutableListOf(YouTubeResult.Success(LINES)),
            )

        saves(dao, remote).retryWaiting()

        // A save never tried comes first, then the one tried longest ago. A failure about one
        // video doesn't stop the others.
        assertEquals(SubtitlesState.NONE, dao.rows.getValue(NEW).state)
        assertEquals(SubtitlesState.UNAVAILABLE, dao.rows.getValue(OTHER).state)
        assertEquals(SubtitlesState.SAVED, dao.rows.getValue(ID).state)
        assertTrue(logLines.any { "Waiting subtitle saves tried tried=3 waiting=3" in it })
    }

    @Test
    fun `the overnight retry stops when nothing from YouTube loads`() = runTest {
        val dao = FakeSubtitlesDao()
        dao.rows[NEW] = waitingRow(NEW)
        dao.rows[ID] = waitingRow(ID).copy(tries = 1, triedAt = NOW)
        val remote = FakeRemote(tracks = mutableListOf(YouTubeResult.Failure(YouTubeError.BLOCKED)))

        saves(dao, remote).retryWaiting()

        assertEquals(listOf("tracks"), remote.calls)
        assertEquals(1, dao.rows.getValue(NEW).tries)
        assertEquals(1, dao.rows.getValue(ID).tries)
    }

    @Test
    fun `the overnight retry also stops at NETWORK from the details and BROKEN from the tracks`() =
        runTest {
            val fromDetails = FakeSubtitlesDao()
            fromDetails.rows[NEW] = waitingRow(NEW)
            fromDetails.rows[ID] = waitingRow(ID).copy(tries = 1, triedAt = NOW)
            val detailsRemote = FakeRemote()
            val fromTracks = FakeSubtitlesDao()
            fromTracks.rows[NEW] = waitingRow(NEW)
            fromTracks.rows[ID] = waitingRow(ID).copy(tries = 1, triedAt = NOW)
            val tracksRemote =
                FakeRemote(tracks = mutableListOf(YouTubeResult.Failure(YouTubeError.BROKEN)))

            saves(fromDetails, detailsRemote, details = YouTubeResult.Failure(YouTubeError.NETWORK))
                .retryWaiting()
            saves(fromTracks, tracksRemote).retryWaiting()

            // The first try fails at the details, so no track list is asked for, and the second
            // save isn't tried.
            assertEquals(emptyList(), detailsRemote.calls)
            assertEquals(1, fromDetails.rows.getValue(NEW).tries)
            assertEquals(1, fromDetails.rows.getValue(ID).tries)
            assertEquals(listOf("tracks"), tracksRemote.calls)
            assertEquals(1, fromTracks.rows.getValue(NEW).tries)
            assertEquals(1, fromTracks.rows.getValue(ID).tries)
        }

    @Test
    fun `the overnight retry skips a save that an earlier try ended or used up`() = runTest {
        val dao = FakeSubtitlesDao()
        dao.rows[NEW] = waitingRow(NEW)
        dao.rows[OTHER] = waitingRow(OTHER).copy(tries = 1, triedAt = EARLIER)
        dao.rows[ID] = waitingRow(ID).copy(tries = 1, triedAt = NOW)
        // While the first save's try runs, other tries end the second save and use up the third,
        // as a watch save that held the lock when the overnight work read the list would.
        val remote =
            FakeRemote(
                tracks = mutableListOf(YouTubeResult.Success(emptyList())),
                onTracks = {
                    dao.rows[OTHER] = dao.rows.getValue(OTHER).copy(state = SubtitlesState.NONE)
                    dao.rows[ID] = dao.rows.getValue(ID).copy(tries = SAVE_TRIES)
                },
            )

        saves(dao, remote).retryWaiting()

        assertEquals(listOf("tracks"), remote.calls)
        assertEquals(SubtitlesState.NONE, dao.rows.getValue(NEW).state)
        assertEquals(SubtitlesState.NONE, dao.rows.getValue(OTHER).state)
        assertEquals(1, dao.rows.getValue(OTHER).tries)
        assertEquals(SubtitlesState.WAITING, dao.rows.getValue(ID).state)
        assertEquals(SAVE_TRIES, dao.rows.getValue(ID).tries)
        assertTrue(logLines.any { "Waiting subtitle saves tried tried=1 waiting=3" in it })
    }

    @Test
    fun `the overnight retry leaves a save that had its 6 tries`() = runTest {
        val dao = FakeSubtitlesDao()
        dao.rows[ID] = waitingRow(ID).copy(tries = SAVE_TRIES, triedAt = EARLIER)
        val remote = FakeRemote()

        saves(dao, remote).retryWaiting()

        assertEquals(emptyList(), remote.calls)
        assertEquals(SAVE_TRIES, dao.rows.getValue(ID).tries)
    }

    @Test
    fun `the overnight retry throws when the database fails`() = runTest {
        val dao = FakeSubtitlesDao(failedError = IllegalStateException("database"))
        dao.rows[ID] = waitingRow(ID)
        val remote = FakeRemote(tracks = mutableListOf(YouTubeResult.Failure(YouTubeError.NETWORK)))

        assertFailsWith<IllegalStateException> { saves(dao, remote).retryWaiting() }
    }
}

private const val OTHER = "aaaaaaaaaaa"
private const val NEW = "bbbbbbbbbbb"

/** A save that waits for its first try. */
private fun waitingRow(videoId: String) =
    VideoSubtitlesEntity(
        videoId = videoId,
        state = SubtitlesState.WAITING,
        tries = 0,
        triedAt = null,
    )
