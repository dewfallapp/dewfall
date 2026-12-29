package io.github.dewfallapp.feature.player.logic

import io.github.dewfallapp.core.model.ChannelId
import io.github.dewfallapp.core.model.PublishedTime
import io.github.dewfallapp.core.model.Thumbnail
import io.github.dewfallapp.core.model.VideoDetails
import io.github.dewfallapp.core.model.VideoSummary
import io.github.dewfallapp.core.model.YouTubeError
import io.github.dewfallapp.core.model.YouTubeResult
import io.github.dewfallapp.core.mvi.MviIntent
import io.github.dewfallapp.core.mvi.MviState

/**
 * What the video screen shows about a video. The title, names, description and image links are user
 * data, so never log them.
 */
data class VideoPage(
    val title: String,
    /** The channel's ID, which opens its channel page. User data, so never log it. */
    val channelId: ChannelId,
    val channelName: String,
    /** Every size of the channel's picture, or none when YouTube gave none. */
    val channelAvatars: List<Thumbnail>,
    /** The description as plain text, or empty when the video has none. */
    val description: String,
    /** When it was published, or null if YouTube gave no time. */
    val published: PublishedTime?,
    /**
     * True for a live stream on air, or one that has just ended while YouTube still serves it as
     * live.
     */
    val isLive: Boolean,
)

/** What the screen shows under its top row. */
sealed interface DetailsArea {
    /**
     * Request [number] is running. Number 0 means the screen has just opened and no request has
     * started yet.
     */
    data class Loading(val number: Long) : DetailsArea

    /** The details arrived. */
    data class Shown(val page: VideoPage) : DetailsArea

    /** Request [number] failed with [error]. */
    data class Failed(val number: Long, val error: YouTubeError) : DetailsArea

    /**
     * Request [number] failed with [error], and the screen shows [page], made from the summary
     * saved with the video's download, with the failure in the description's place. The reducer
     * makes it, as the player spec's "A downloaded video shows its saved details when YouTube can't
     * be reached" says.
     */
    data class Saved(val number: Long, val error: YouTubeError, val page: VideoPage) : DetailsArea
}

/**
 * The page that the screen shows: YouTube's, or the one saved with the video's download, or null
 * while it loads or after a failure with no saved details.
 */
val DetailsArea.page: VideoPage?
    get() =
        when (this) {
            is DetailsArea.Shown -> page
            is DetailsArea.Saved -> page
            is DetailsArea.Loading,
            is DetailsArea.Failed -> null
        }

/**
 * Whether the app's database marks the video watched, which the watched chip shows. It is the
 * database's data, not playback state, and it changes only when a mark lands. The stored position
 * never goes here: the route reads it only while the screen waits for play. See ADR 0002.
 */
sealed interface SavedWatch {
    /** The database hasn't answered yet. */
    data object Unknown : SavedWatch

    /** The database couldn't be read. */
    data object Unreadable : SavedWatch

    /** The database's latest answer: whether the video is [watched]. */
    data class Known(val watched: Boolean) : SavedWatch
}

/**
 * Whether the app's database keeps the video from cleanup, which the Keep chip shows. It is the
 * database's data, not playback state, and it changes only when a mark lands. See
 * openspec/specs/cleanup/spec.md.
 */
sealed interface SavedKeep {
    /** The database hasn't answered yet. */
    data object Unknown : SavedKeep

    /** The database couldn't be read. */
    data object Unreadable : SavedKeep

    /** The database's latest answer: whether the video is [kept]. */
    data class Known(val kept: Boolean) : SavedKeep
}

/**
 * The video screen's state. Playback state never goes here. See ADR 0002. [fullscreen] says whether
 * the screen shows the fullscreen player. The ViewModel keeps it in its saved state too. [saved] is
 * whether the database marks the video watched, and [kept] whether it keeps the video, which aren't
 * playback state. [download] is the video's download as its chip shows it, or null while the
 * database hasn't answered or can't be read; [shownDownload] says whether the chip shows.
 * [savedVideo] is the summary saved with the video's download, or null while the video has none or
 * the database hasn't answered or can't be read. It is user data, so never log it. [subtitlesSaved]
 * is whether the phone keeps the video's saved subtitles, which the "CC" badge shows: false while
 * the database hasn't answered or can't be read.
 */
data class PlayerState(
    val details: DetailsArea = DetailsArea.Loading(number = 0),
    val fullscreen: Boolean = false,
    val saved: SavedWatch = SavedWatch.Unknown,
    val kept: SavedKeep = SavedKeep.Unknown,
    val download: DownloadChip? = null,
    val savedVideo: VideoSummary? = null,
    val subtitlesSaved: Boolean = false,
) : MviState

/** What happens on the video screen. */
sealed interface PlayerIntent : MviIntent {
    /** The screen opened. The ViewModel sends it once, when it is created. */
    data object Load : PlayerIntent

    /** The user tapped "Try again" after a failure. */
    data object TryAgain : PlayerIntent

    /** Request [number] answered with [result]. */
    data class DetailsFinished(val number: Long, val result: YouTubeResult<VideoDetails>) :
        PlayerIntent

    /** The user tapped the fullscreen button. */
    data object EnterFullscreen : PlayerIntent

    /** The user tapped the exit button, or made the back gesture, in fullscreen. */
    data object ExitFullscreen : PlayerIntent

    /** What the database answered about the video, or that it couldn't be read. */
    sealed interface DatabaseAnswer : PlayerIntent

    /** The database answered that the video is [watched], or not. */
    data class WatchStateChanged(val watched: Boolean) : DatabaseAnswer

    /** The database couldn't read the video's watch state. */
    data object WatchStateUnreadable : DatabaseAnswer

    /**
     * A tap on the watched chip or the Keep chip, which the ViewModel writes to the database. The
     * answer comes back through the database's Flow.
     */
    sealed interface MarkTap : PlayerIntent

    /** The user tapped "Mark as watched". The answer comes back as WatchStateChanged. */
    data object MarkWatched : MarkTap

    /**
     * The user tapped "Watched" to take the mark away. The answer comes back as WatchStateChanged.
     */
    data object MarkUnwatched : MarkTap

    /** The database answered that the video is [kept], or not. */
    data class KeptChanged(val kept: Boolean) : DatabaseAnswer

    /** The database couldn't read whether the video is kept. */
    data object KeptUnreadable : DatabaseAnswer

    /** The user tapped "Keep". The answer comes back as KeptChanged. */
    data object Keep : MarkTap

    /** The user tapped "Kept" to clear the mark. The answer comes back as KeptChanged. */
    data object ClearKeep : MarkTap

    /** The database answered that the video's download stands at [chip]. */
    data class DownloadChanged(val chip: DownloadChip) : DatabaseAnswer

    /** The database couldn't read the video's download. */
    data object DownloadUnreadable : DatabaseAnswer

    /**
     * The user tapped "Download", "Paused" or a failure to start or go on with the download. The
     * answer comes back as DownloadChanged.
     */
    data object Download : PlayerIntent

    /** The user tapped "Downloading" to pause it. The answer comes back as DownloadChanged. */
    data object PauseDownload : PlayerIntent

    /**
     * The database answered that the video's download keeps the summary [video], or null when the
     * video has no download or the database couldn't be read.
     */
    data class SavedVideoChanged(val video: VideoSummary?) : DatabaseAnswer

    /**
     * The database answered whether the phone keeps the video's subtitles: [saved], or false when
     * it couldn't be read.
     */
    data class SavedSubtitlesChanged(val saved: Boolean) : DatabaseAnswer
}
