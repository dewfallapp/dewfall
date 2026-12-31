package io.github.dewfallapp.feature.inbox.logic

import io.github.dewfallapp.core.model.ChannelId
import io.github.dewfallapp.core.model.DownloadStatus
import io.github.dewfallapp.core.model.SpaceWait
import io.github.dewfallapp.core.model.Thumbnail
import io.github.dewfallapp.core.model.UploadsCheck
import io.github.dewfallapp.core.model.UploadsCheckFailure
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.core.model.VideoSummary
import io.github.dewfallapp.core.mvi.MviIntent
import io.github.dewfallapp.core.mvi.MviState

/**
 * One card of the inbox: a channel and its videos in the inbox, newest first. The name is the one
 * its newest video was saved with, which every save refreshes. The avatars are the subscribed
 * channel's saved ones, every size, or none before a save of its uploads brings them. The saved
 * picture is the path of the channel's picture that a check saved, or null. The IDs, name, titles,
 * image links and path are user data, so never log them.
 */
data class InboxGroup(
    val channelId: ChannelId,
    val channelName: String,
    val channelAvatars: List<Thumbnail>,
    val videos: List<VideoSummary>,
    val channelSavedPicture: String? = null,
)

/** What the inbox shows, once the phone has answered. */
sealed interface InboxContent {
    /** One card per channel, the card with the newest video first. Never empty. */
    data class Videos(val groups: List<InboxGroup>) : InboxContent

    /** The user subscribes to no channel. */
    data object NoChannels : InboxContent

    /**
     * The user subscribes to [channelCount] channels, at least one, and nothing is in the inbox.
     */
    data class CaughtUp(val channelCount: Int) : InboxContent

    /** The phone couldn't read the subscriptions or the saved videos. */
    data object Unreadable : InboxContent
}

/**
 * The inbox's state. [content] is null until the phone's first answer, for the moment before Room
 * answers, so the screen draws nothing yet. [check] is the app's check for new videos, as the
 * ViewModel last read it. [downloads] is every video's download status, or null while the phone
 * hasn't answered or can't read them, when the rows show no download control. [spaceWait] is the
 * app's own downloads' wait for space, or null while none holds, or while it can't be read.
 * [savedSubtitleIds] are the videos whose subtitles are saved on the phone, whose rows show the
 * searchable mark; it is empty until the phone answers and while it can't be read. [offline] is
 * whether the phone has no network, and false until Android answers and while the connection can't
 * be read. [offlineCheck] is whether the user started a check while the offline banner showed, and
 * the phone has been offline since. [offlineChecks] counts such checks that ended, and each one has
 * a screen reader read the banner again. The IDs are user data, so never log them.
 */
data class InboxState(
    val content: InboxContent? = null,
    val check: UploadsCheck = UploadsCheck(),
    val downloads: Map<VideoId, DownloadStatus>? = null,
    val spaceWait: SpaceWait? = null,
    val savedSubtitleIds: Set<VideoId> = emptySet(),
    val offline: Boolean = false,
    val offlineCheck: Boolean = false,
    val offlineChecks: Int = 0,
) : MviState {
    /**
     * The download status that the row of the video with [videoId] shows, or null for none while
     * the statuses can't be read. A video with no download is NotDownloaded.
     */
    fun downloadOf(videoId: VideoId): DownloadStatus? = downloads?.let {
        it[videoId] ?: DownloadStatus.NotDownloaded
    }

    /**
     * Whether the row of the video with [videoId] says "Can't stream right now": while the phone is
     * offline, for a video with no download, or with a waiting one that the app queued by itself.
     * The others keep their status, and none says it while the statuses can't be read.
     */
    fun cantStream(videoId: VideoId): Boolean {
        if (!offline) return false
        val status = downloadOf(videoId)
        return status == DownloadStatus.NotDownloaded ||
            (status is DownloadStatus.Waiting && status.byApp)
    }

    /**
     * Whether the top bar shows "Check for new videos": only while the user subscribes to a channel
     * and the inbox could be read.
     */
    val offersCheck: Boolean
        get() = content is InboxContent.Videos || content is InboxContent.CaughtUp

    /** Whether the line under "Dewfall" reads "Checking for new videos" instead of "Inbox". */
    val checking: Boolean
        get() = check.running

    /**
     * Whether the offline banner shows, which comes before the others: while the phone is offline,
     * unless the inbox says "No channels yet" or can't be read, when it shows no banner at all.
     */
    val offlineBanner: Boolean
        get() = offline && offersCheck

    /**
     * Why the last check stopped early, for the banner, or null when no banner shows: while a check
     * runs, after one that didn't stop early, when the inbox offers no check, or while the
     * [offlineBanner] shows, which comes first.
     */
    val banner: UploadsCheckFailure?
        get() = if (offersCheck && !offlineBanner && !check.running) check.failure else null

    /**
     * The wait for space that the storage banner shows, or null when it shows none: while no wait
     * holds, when the inbox offers no check, which is in "No channels yet" and when it can't be
     * read, and while the [offlineBanner] or the check's [banner] shows, which come first.
     */
    val storageBanner: SpaceWait?
        get() = if (offersCheck && !offlineBanner && banner == null) spaceWait else null
}

/**
 * What happens to the inbox. [CheckForNewVideos], [Download] and [PauseDownload] come from the
 * user, and the others are results of the ViewModel's reads.
 */
sealed interface InboxIntent : MviIntent {
    /** The user tapped "Check for new videos", or "Try again" on the banner. */
    data object CheckForNewVideos : InboxIntent

    /** The check that the user's tap started, or joined, has ended, however it ended. */
    data object UserCheckEnded : InboxIntent

    /** The app's check for new videos is now [check]. */
    data class CheckChanged(val check: UploadsCheck) : InboxIntent

    /**
     * The phone answered: the user subscribes to [subscribedCount] channels, whose saved avatars
     * are [avatars] by channel ID, and the paths of whose saved pictures are [savedPictures], and
     * [videos] are the inbox's videos, newest first across every channel.
     */
    data class Loaded(
        val subscribedCount: Int,
        val avatars: Map<ChannelId, List<Thumbnail>>,
        val videos: List<VideoSummary>,
        val savedPictures: Map<ChannelId, String> = emptyMap(),
    ) : InboxIntent

    /** One of the two reads threw, such as on a damaged database. */
    data object ReadFailed : InboxIntent

    /** The phone answered that the videos' downloads stand at [statuses]. */
    data class DownloadsChanged(val statuses: Map<VideoId, DownloadStatus>) : InboxIntent

    /** The read of the downloads threw. The rows show no download control. */
    data object DownloadsUnreadable : InboxIntent

    /**
     * The user tapped a row's download button, to start, go on with or try again the download of
     * [video]. The answer comes back as DownloadsChanged.
     */
    data class Download(val video: VideoSummary) : InboxIntent

    /**
     * The user tapped the progress ring of the video with [videoId], to pause its download. The
     * answer comes back as DownloadsChanged.
     */
    data class PauseDownload(val videoId: VideoId) : InboxIntent

    /**
     * The phone answered that the app's own downloads wait for space as [spaceWait] says, or don't
     * when it is null. A read that throws comes as null too, so the inbox works as before.
     */
    data class SpaceWaitRead(val spaceWait: SpaceWait?) : InboxIntent

    /**
     * The phone answered that the subtitles of the videos with [videoIds] are saved. A read that
     * throws comes as an empty set, so the rows show no mark and the inbox works as before.
     */
    data class SavedSubtitlesRead(val videoIds: Set<VideoId>) : InboxIntent

    /**
     * Android answered whether the phone is [offline]. A read that throws comes as false, so the
     * inbox works as with a connection.
     */
    data class ConnectionChanged(val offline: Boolean) : InboxIntent
}
