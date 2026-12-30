package io.github.dewfallapp.core.data.subtitles

import io.github.dewfallapp.core.data.database.FixedClock
import io.github.dewfallapp.core.data.download.FakeDownloadDao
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
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.TestScope

/** Keeps the rows in memory, as the database would, and records every write. */
internal class FakeSubtitlesDao(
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
internal class FakeRemote(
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
internal class FakeVideoDao(private val video: VideoEntity? = null) : VideoDao() {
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

/** The subtitle saves over fakes of the database and YouTube, for the tests of the saves. */
internal abstract class SubtitleSavesFixture {
    protected val logLines = mutableListOf<String>()
    private val logger =
        Logger(LogWriter { _, tag, text -> logLines += "$tag $text" }, LogLevel.DEBUG)
    protected val detailsCalls = mutableListOf<VideoId>()

    protected fun TestScope.saves(
        dao: FakeSubtitlesDao = FakeSubtitlesDao(),
        remote: FakeRemote = FakeRemote(),
        downloads: FakeDownloadDao = FakeDownloadDao(),
        videos: FakeVideoDao = FakeVideoDao(),
        details: YouTubeResult<VideoDetails> = YouTubeResult.Success(youTubeDetails()),
        phone: List<Locale> = listOf(Locale.forLanguageTag("en-GB")),
        scope: CoroutineScope = backgroundScope,
        clock: FixedClock = FixedClock(NOW),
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
            clock = clock,
            scope = scope,
            logger = logger,
        )

    protected fun savingRemote(tracks: List<SubtitleTrack> = listOf(track("en"))) =
        FakeRemote(
            tracks = mutableListOf(YouTubeResult.Success(tracks)),
            lines = mutableListOf(YouTubeResult.Success(LINES)),
        )

    /** Answers the first try with [error], and the next [thenSaves] tries with a track's lines. */
    protected fun failingRemote(
        error: YouTubeError,
        thenSaves: Int = 0,
        gate: CompletableDeferred<Unit>? = null,
    ): FakeRemote {
        val tracks = mutableListOf<YouTubeResult<List<SubtitleTrack>>>(YouTubeResult.Failure(error))
        repeat(thenSaves) { tracks += YouTubeResult.Success(listOf(track("en"))) }
        val lines =
            MutableList<YouTubeResult<List<SubtitleLine>>>(thenSaves) {
                YouTubeResult.Success(LINES)
            }
        return FakeRemote(tracks, lines, gate)
    }

    companion object {
        val NOW = Instant.parse("2026-12-13T10:00:00Z")
        val EARLIER = Instant.parse("2026-12-12T22:00:00Z")
        const val ID = "dQw4w9WgXcQ"
        val VIDEO = VideoId(ID)
        const val TITLE = "Sharpening a card scraper"
        const val CHANNEL = "UCbbbbbbbbbbbbbbbbbbbbbb"
        const val LINE_TEXT = "Burnish the edge at a slight angle"
        val THUMBS = listOf(Thumbnail("https://i.example.invalid/vi/x/hq.jpg", 480, 360))

        fun track(tag: String, auto: Boolean = false, link: String = "https://example.invalid/t1") =
            SubtitleTrack(VIDEO, tag, auto, link)

        val LINES =
            listOf(
                SubtitleLine(1_000.milliseconds, 3_500.milliseconds, "[Music]"),
                SubtitleLine(468_000.milliseconds, 472_500.milliseconds, LINE_TEXT),
            )

        fun inboxVideo() =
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

        fun youTubeDetails() =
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

        const val OTHER = "aaaaaaaaaaa"
        const val NEW = "bbbbbbbbbbb"

        /** A save that waits for its first try. */
        fun waitingRow(videoId: String) =
            VideoSubtitlesEntity(
                videoId = videoId,
                state = SubtitlesState.WAITING,
                tries = 0,
                triedAt = null,
            )
    }
}
