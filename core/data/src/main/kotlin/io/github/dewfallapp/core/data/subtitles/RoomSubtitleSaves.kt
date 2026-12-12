package io.github.dewfallapp.core.data.subtitles

import io.github.dewfallapp.core.data.database.ApplicationScope
import io.github.dewfallapp.core.data.video.VideoDetailsRepository
import io.github.dewfallapp.core.database.DownloadDao
import io.github.dewfallapp.core.database.SubtitleLineEntity
import io.github.dewfallapp.core.database.SubtitlesDao
import io.github.dewfallapp.core.database.SubtitlesState
import io.github.dewfallapp.core.database.VideoDao
import io.github.dewfallapp.core.database.VideoSubtitlesEntity
import io.github.dewfallapp.core.logging.LogField
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.SubtitleLine
import io.github.dewfallapp.core.model.SubtitleTrack
import io.github.dewfallapp.core.model.Thumbnail
import io.github.dewfallapp.core.model.VideoDetails
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.core.model.YouTubeError
import io.github.dewfallapp.core.model.YouTubeResult
import io.github.dewfallapp.core.youtube.SubtitlesRemoteDataSource
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** How one try of a save ended. Only its name is logged. */
internal enum class SaveOutcome {
    /** The subtitles were saved. */
    SAVED,

    /** They were already saved, so the try sent nothing. */
    ALREADY_SAVED,

    /** The video has no track, or its track has no line. */
    NONE,

    /** YouTube says the video is private, removed, restricted, or its channel closed. */
    UNAVAILABLE,

    /**
     * Nothing from YouTube can load right now: no connection, its bot check, or a broken answer.
     */
    YOUTUBE_FAILED,

    /** A failure about this video that may pass, such as a track link that expired twice. */
    VIDEO_FAILED,

    /** The database failed. */
    PHONE_FAILED,
}

/** The video's details that a save keeps with its subtitles. */
private class Details(
    val title: String,
    val channelId: String,
    val channelName: String,
    val durationMs: Long?,
    val thumbnails: List<Thumbnail>,
)

private fun VideoDetails.toDetails() =
    Details(
        title = title,
        channelId = channelId.value,
        channelName = channelName,
        durationMs = duration?.inWholeMilliseconds,
        thumbnails = thumbnails,
    )

/** What reading a video's lines gave. */
private sealed interface Read {
    class Lines(val track: SubtitleTrack, val lines: List<SubtitleLine>) : Read

    /** The track's link no longer works. */
    data object Expired : Read

    class Ended(val outcome: SaveOutcome) : Read
}

/**
 * Saves subtitles into the database's `video_subtitles` and `subtitle_lines` tables, through
 * [SubtitlesDao]. A try reads the video's details, lists its tracks, picks one with [pickTrack],
 * reads its lines and saves them, or records why it couldn't. One [Mutex] runs the tries one at a
 * time in the process, and a try skips a video whose subtitles are already saved, so a watch mark
 * and a finished download of the same video save once. See docs/architecture.md#saving-subtitles.
 */
@Singleton
internal class RoomSubtitleSaves
@Inject
constructor(
    private val subtitlesDao: SubtitlesDao,
    private val downloadDao: DownloadDao,
    private val videoDao: VideoDao,
    private val videoDetails: VideoDetailsRepository,
    private val remote: SubtitlesRemoteDataSource,
    private val phoneLanguages: PhoneLanguages,
    private val clock: Clock,
    @ApplicationScope private val scope: CoroutineScope,
    logger: Logger,
) : SubtitleSaves {
    private val log = logger.withTag("Subtitles")
    private val lock = Mutex()

    // Room and SQLite throw several unrelated types when the database fails. The mark that asked
    // for the save has already landed, and must not fail because of it.
    @Suppress("TooGenericExceptionCaught")
    override suspend fun afterWatched(videoId: VideoId) {
        val wanted =
            try {
                subtitlesDao.want(videoId.value)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.warn("Subtitle save not recorded", error = e)
                return
            }
        if (wanted) scope.launch { tryCaught(videoId) }
    }

    /**
     * Runs one try, and logs anything it throws but a cancellation, because the app-wide scope has
     * no handler for it.
     */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun tryCaught(videoId: VideoId) {
        try {
            trySave(videoId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.warn("Subtitle save failed", error = e)
        }
    }

    /**
     * Tries to save the subtitles of the video with [videoId] once, and records how it ended.
     * Throws when recording the outcome fails.
     */
    internal suspend fun trySave(videoId: VideoId): SaveOutcome = lock.withLock {
        val outcome = attemptOrPhoneFailure(videoId)
        val now = clock.now()
        when (outcome) {
            SaveOutcome.SAVED,
            SaveOutcome.ALREADY_SAVED -> Unit
            SaveOutcome.NONE -> subtitlesDao.setNone(videoId.value, now)
            SaveOutcome.UNAVAILABLE -> subtitlesDao.setUnavailable(videoId.value, now)
            SaveOutcome.YOUTUBE_FAILED,
            SaveOutcome.VIDEO_FAILED,
            SaveOutcome.PHONE_FAILED -> subtitlesDao.failed(videoId.value, now)
        }
        log.info("Subtitle save tried", LogField.state("outcome", outcome))
        outcome
    }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun attemptOrPhoneFailure(videoId: VideoId): SaveOutcome =
        try {
            attempt(videoId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.warn("Subtitle save failed on the phone", error = e)
            SaveOutcome.PHONE_FAILED
        }

    private suspend fun attempt(videoId: VideoId): SaveOutcome =
        if (subtitlesDao.state(videoId.value)?.state == SubtitlesState.SAVED) {
            SaveOutcome.ALREADY_SAVED
        } else {
            when (val details = details(videoId)) {
                is YouTubeResult.Failure -> outcomeOf(details.error)
                is YouTubeResult.Success -> readAndSave(videoId, details.value)
            }
        }

    private suspend fun readAndSave(videoId: VideoId, details: Details): SaveOutcome =
        when (val read = read(videoId)) {
            is Read.Lines -> {
                save(videoId, read.track, details, read.lines)
                log.info("Subtitles saved", LogField.count("lines", read.lines.size))
                SaveOutcome.SAVED
            }
            is Read.Ended -> read.outcome
            Read.Expired -> SaveOutcome.VIDEO_FAILED
        }

    /**
     * Lists the tracks, picks one and reads its lines. When the track's link no longer works, lists
     * the tracks again once, which gives a new link and shows whether the video is still there, and
     * reads that.
     */
    private suspend fun read(videoId: VideoId): Read =
        when (val first = readOnce(videoId)) {
            Read.Expired -> readOnce(videoId)
            else -> first
        }

    private suspend fun readOnce(videoId: VideoId): Read =
        when (val tracks = remote.subtitleTracks(videoId)) {
            is YouTubeResult.Failure -> Read.Ended(outcomeOf(tracks.error))
            is YouTubeResult.Success -> {
                pickTrack(tracks.value, phoneLanguages.languages())?.let { readTrack(it) }
                    ?: Read.Ended(SaveOutcome.NONE)
            }
        }

    private suspend fun readTrack(track: SubtitleTrack): Read =
        when (val lines = remote.subtitleLines(track)) {
            is YouTubeResult.Success if lines.value.isEmpty() -> Read.Ended(SaveOutcome.NONE)
            is YouTubeResult.Success -> Read.Lines(track, lines.value)
            // Here UNAVAILABLE means that the track's link no longer works.
            is YouTubeResult.Failure if lines.error == YouTubeError.UNAVAILABLE -> Read.Expired
            is YouTubeResult.Failure -> Read.Ended(outcomeOf(lines.error))
        }

    /** The details from the download, else the saved inbox entry, else YouTube. */
    private suspend fun details(videoId: VideoId): YouTubeResult<Details> {
        val local =
            downloadDao.row(videoId.value)?.let {
                Details(it.title, it.channelId, it.channelName, it.durationMs, it.thumbnails)
            }
                ?: videoDao.video(videoId.value)?.let {
                    Details(it.title, it.channelId, it.channelName, it.durationMs, it.thumbnails)
                }
        if (local != null) return YouTubeResult.Success(local)
        return when (val details = videoDetails.videoDetails(videoId)) {
            is YouTubeResult.Failure -> details
            is YouTubeResult.Success -> YouTubeResult.Success(details.value.toDetails())
        }
    }

    private suspend fun save(
        videoId: VideoId,
        track: SubtitleTrack,
        details: Details,
        lines: List<SubtitleLine>,
    ) {
        val now = clock.now()
        val row =
            VideoSubtitlesEntity(
                videoId = videoId.value,
                state = SubtitlesState.SAVED,
                languageTag = track.languageTag,
                autoGenerated = track.isAutoGenerated,
                title = details.title,
                channelId = details.channelId,
                channelName = details.channelName,
                durationMs = details.durationMs,
                thumbnails = details.thumbnails,
                savedAt = now,
                tries = subtitlesDao.state(videoId.value)?.tries ?: 0,
                triedAt = now,
            )
        subtitlesDao.save(
            row,
            lines.map {
                SubtitleLineEntity(
                    videoId = videoId.value,
                    startMs = it.start.inWholeMilliseconds,
                    endMs = it.end.inWholeMilliseconds,
                    text = it.text,
                )
            },
        )
    }
}

/**
 * NETWORK, BLOCKED and BROKEN mean nothing from YouTube can load right now, so the save waits. The
 * other errors are about the video, which stays unavailable until it is marked watched again or
 * downloaded again, as the transcript-search spec lists them.
 */
private fun outcomeOf(error: YouTubeError): SaveOutcome =
    when (error) {
        YouTubeError.NETWORK,
        YouTubeError.BLOCKED,
        YouTubeError.BROKEN -> SaveOutcome.YOUTUBE_FAILED
        YouTubeError.PRIVATE,
        YouTubeError.AGE_RESTRICTED,
        YouTubeError.COUNTRY_BLOCKED,
        YouTubeError.MEMBERS_OR_PAID,
        YouTubeError.CHANNEL_CLOSED,
        YouTubeError.UNAVAILABLE -> SaveOutcome.UNAVAILABLE
    }
