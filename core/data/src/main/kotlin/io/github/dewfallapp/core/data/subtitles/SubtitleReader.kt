package io.github.dewfallapp.core.data.subtitles

import io.github.dewfallapp.core.data.video.VideoDetailsRepository
import io.github.dewfallapp.core.database.DownloadDao
import io.github.dewfallapp.core.database.VideoDao
import io.github.dewfallapp.core.model.SubtitleLine
import io.github.dewfallapp.core.model.SubtitleTrack
import io.github.dewfallapp.core.model.Thumbnail
import io.github.dewfallapp.core.model.VideoDetails
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.core.model.YouTubeError
import io.github.dewfallapp.core.model.YouTubeResult
import io.github.dewfallapp.core.youtube.SubtitlesRemoteDataSource
import javax.inject.Inject

/** The video's details that a save keeps with its subtitles. */
internal class Details(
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
internal sealed interface Read {
    class Lines(val track: SubtitleTrack, val lines: List<SubtitleLine>) : Read

    /** The track's link no longer works. */
    data object Expired : Read

    class Ended(val outcome: SaveOutcome) : Read
}

/**
 * Reads what a save needs: the video's details, from the phone when it has them, and the lines of
 * the track that [pickTrack] picks, through the YouTube layer. See
 * docs/architecture.md#saving-subtitles.
 */
internal class SubtitleReader
@Inject
constructor(
    private val downloadDao: DownloadDao,
    private val videoDao: VideoDao,
    private val videoDetails: VideoDetailsRepository,
    private val remote: SubtitlesRemoteDataSource,
    private val phoneLanguages: PhoneLanguages,
) {
    /**
     * Lists the tracks, picks one and reads its lines. When the track's link no longer works, lists
     * the tracks again once, which gives a new link and shows whether the video is still there, and
     * reads that.
     */
    suspend fun read(videoId: VideoId): Read =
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
    suspend fun details(videoId: VideoId): YouTubeResult<Details> {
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
}

/**
 * NETWORK, BLOCKED and BROKEN mean nothing from YouTube can load right now, so the save waits. The
 * other errors are about the video, which stays unavailable until it is marked watched again or
 * downloaded again, as the transcript-search spec lists them.
 */
internal fun outcomeOf(error: YouTubeError): SaveOutcome =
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
