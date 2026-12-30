package io.github.dewfallapp.feature.inbox.ui

import androidx.compose.runtime.Composable
import io.github.dewfallapp.core.designsystem.theme.DewfallTheme
import io.github.dewfallapp.core.model.ChannelId
import io.github.dewfallapp.core.model.DownloadFailure
import io.github.dewfallapp.core.model.DownloadProgress
import io.github.dewfallapp.core.model.DownloadStatus
import io.github.dewfallapp.core.model.PublishedTime
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.core.model.VideoKind
import io.github.dewfallapp.core.model.VideoSummary
import io.github.dewfallapp.core.ui.PreviewImages
import io.github.dewfallapp.core.ui.previewImageLinks
import io.github.dewfallapp.feature.inbox.logic.InboxContent
import io.github.dewfallapp.feature.inbox.logic.InboxIntent
import io.github.dewfallapp.feature.inbox.logic.InboxReducer
import io.github.dewfallapp.feature.inbox.logic.InboxState
import java.time.ZoneId
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

// Previews with made-up channels and videos from the design's frames, never real ones, and a fixed
// clock, so they don't change with the date. The @PreviewTest wrappers in src/screenshotTest carry
// their @Preview annotations and render them as screenshot tests. They use Dewfall's own palette,
// so the images don't depend on a wallpaper, except the dynamic color previews, whose wrappers
// name a fixed one. Image links are on a made-up host, and PreviewImages draws each as a plain
// fill, so screenshots never load or show a real image. See docs/testing.md#screenshot-tests.

private val previewNow = Instant.parse("2027-03-15T07:30:00Z")
private val previewZone = ZoneId.of("UTC")

/** The channels the previews subscribe to, as in the "Inbox" frame. */
internal const val PREVIEW_CHANNELS = 4

/** A channel ID is "UC" and 22 more characters. */
private const val CHANNEL_ID_TAIL = 22

/** YouTube gives times from a day on as days ago, which Dewfall marks approximate. */
private const val HOURS_IN_A_DAY = 24

/** The made-up ID of preview channel [channel]. */
private fun channelId(channel: Int) =
    ChannelId("UC" + channel.toString().padStart(CHANNEL_ID_TAIL, '0'))

/** The last preview video has no thumbnail, so its row keeps the placeholder in the screenshots. */
private const val VIDEO_WITHOUT_IMAGE = "aaaaaaaaaa7"

private fun video(id: String, channel: Int, name: String, title: String, length: Int, ago: Int) =
    VideoSummary(
        id = VideoId(id),
        title = title,
        channelId = channelId(channel),
        channelName = name,
        duration = length.minutes,
        published = PublishedTime(previewNow - ago.hours, isApproximate = ago >= HOURS_IN_A_DAY),
        thumbnails = if (id == VIDEO_WITHOUT_IMAGE) emptyList() else previewImageLinks(id),
        kind = VideoKind.VIDEO,
    )

/**
 * The saved avatars of the first three preview channels. The fourth has none, so its card keeps the
 * emblem with its initial in the screenshots.
 */
private val previewAvatars = (1..3).associate { channelId(it) to previewImageLinks("channel-$it") }

internal val previewVideos =
    listOf(
        video(
            id = "aaaaaaaaaa1",
            channel = 1,
            name = "Tidewater Woodshop",
            title = "Restoring a joiner's workbench older than the house",
            length = 108,
            ago = 4,
        ),
        video(
            id = "aaaaaaaaaa2",
            channel = 2,
            name = "Larkspur Lectures",
            title = "How reading rooms were lit before electric lamps",
            length = 74,
            ago = 7,
        ),
        video(
            id = "aaaaaaaaaa3",
            channel = 1,
            name = "Tidewater Woodshop",
            title = "Sharpening hand planes on natural waterstones",
            length = 28,
            ago = 9,
        ),
        video(
            id = "aaaaaaaaaa4",
            channel = 2,
            name = "Larkspur Lectures",
            title = "Mosses, lichens and the slow chemistry of rock",
            length = 42,
            ago = 26,
        ),
        video(
            id = "aaaaaaaaaa5",
            channel = 3,
            name = "Kettle and Crumb",
            title = "Wild yeasts and the first week of a sourdough starter",
            length = 54,
            ago = 27,
        ),
        video(
            id = "aaaaaaaaaa6",
            channel = 3,
            name = "Kettle and Crumb",
            title = "How tea was blended before the tea bag",
            length = 18,
            ago = 30,
        ),
        video(
            id = "aaaaaaaaaa7",
            channel = 4,
            name = "Orbit Hour",
            title = "Why the night sky is dark, and what that says about the age of the universe",
            length = 92,
            ago = 32,
        ),
    )

/**
 * One of every download status, by preview video: the first isn't downloaded, then waiting,
 * downloading, paused, failed, failed for space, and downloaded.
 */
private val previewDownloads: Map<VideoId, DownloadStatus> =
    mapOf(
        VideoId("aaaaaaaaaa2") to DownloadStatus.Waiting(DownloadProgress(0, null)),
        VideoId("aaaaaaaaaa3") to DownloadStatus.Downloading(DownloadProgress(42, 100)),
        VideoId("aaaaaaaaaa4") to DownloadStatus.Paused(DownloadProgress(42, 100)),
        VideoId("aaaaaaaaaa5") to DownloadStatus.Failed(DownloadFailure.YOUTUBE),
        VideoId("aaaaaaaaaa6") to DownloadStatus.Failed(DownloadFailure.NO_SPACE),
        VideoId("aaaaaaaaaa7") to DownloadStatus.Downloaded(bytes = 100),
    )

/**
 * The preview videos whose subtitles are saved, so their rows show the searchable mark: one that
 * isn't downloaded, and the downloaded one.
 */
private val previewSavedSubtitles = setOf(VideoId("aaaaaaaaaa1"), VideoId("aaaaaaaaaa7"))

/** The state the reducer makes from [videos] and [subscribed] channels. */
internal fun loaded(subscribed: Int, videos: List<VideoSummary>): InboxState =
    InboxReducer.reduce(InboxState(), InboxIntent.Loaded(subscribed, previewAvatars, videos)).state

/** The inbox showing [state], in Dewfall's palette or, with [dynamicColor], the wallpaper's. */
@Composable
internal fun InboxPreview(state: InboxState, dynamicColor: Boolean = false) {
    DewfallTheme(dynamicColor = dynamicColor) {
        PreviewImages {
            InboxScreen(
                state = state,
                now = previewNow,
                zone = previewZone,
                onOpenVideo = {},
                onOpenChannel = {},
                onOpenSearch = {},
                onOpenYouTubeSearch = {},
                onImportFromTakeout = {},
                onCheck = {},
                onRaiseLimit = {},
                onManageDownloads = {},
                downloads =
                    RowDownloads(
                        state::downloadOf,
                        state::cantStream,
                        onDownload = {},
                        onPause = {},
                    ),
                // A turning glyph would draw at its first frame anyway, so the images stay the
                // same.
                glyphTurns = false,
            )
        }
    }
}

@Composable
internal fun VideosPreview() {
    InboxPreview(
        loaded(PREVIEW_CHANNELS, previewVideos)
            .copy(downloads = previewDownloads, savedSubtitleIds = previewSavedSubtitles),
    )
}

@Composable
internal fun VideosDynamicPreview() {
    InboxPreview(
        loaded(PREVIEW_CHANNELS, previewVideos)
            .copy(downloads = previewDownloads, savedSubtitleIds = previewSavedSubtitles),
        dynamicColor = true,
    )
}

@Composable
internal fun NoChannelsPreview() {
    InboxPreview(InboxState(InboxContent.NoChannels))
}

@Composable
internal fun NoChannelsDynamicPreview() {
    InboxPreview(InboxState(InboxContent.NoChannels), dynamicColor = true)
}

@Composable
internal fun CaughtUpPreview() {
    InboxPreview(InboxState(InboxContent.CaughtUp(PREVIEW_CHANNELS)))
}

@Composable
internal fun CaughtUpDynamicPreview() {
    InboxPreview(InboxState(InboxContent.CaughtUp(PREVIEW_CHANNELS)), dynamicColor = true)
}

@Composable
internal fun UnreadablePreview() {
    InboxPreview(InboxState(InboxContent.Unreadable))
}
