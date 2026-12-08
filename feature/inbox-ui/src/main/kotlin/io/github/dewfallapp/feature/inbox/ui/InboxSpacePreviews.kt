package io.github.dewfallapp.feature.inbox.ui

import androidx.compose.runtime.Composable
import io.github.dewfallapp.core.model.DownloadProgress
import io.github.dewfallapp.core.model.DownloadStatus
import io.github.dewfallapp.core.model.SpaceRoom
import io.github.dewfallapp.core.model.SpaceWait
import io.github.dewfallapp.core.model.StorageLimit
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.feature.inbox.logic.InboxContent
import io.github.dewfallapp.feature.inbox.logic.InboxState

// The inbox while the app's own downloads wait for space, from InboxPreviews.kt's made-up channels
// and videos: the storage banner's three kinds, each with three videos and with one. The
// @PreviewTest wrappers in src/screenshotTest/.../InboxSpaceScreenshots.kt render them as
// screenshot tests. See docs/testing.md#screenshot-tests.

/** The count of videos that wait in the previews of more than one. */
private const val SEVERAL = 3

private fun wait(videos: Int, room: SpaceRoom) = SpaceWait(videos, room)

private val atLimit = SpaceRoom.AtLimit(StorageLimit.GB_10)
private val belowLimit = SpaceRoom.BelowLimit(StorageLimit.GB_10)

/**
 * The rows of the three videos that wait for space, which say "Waiting for space", and two
 * downloaded ones.
 */
private val waitingForSpace: Map<VideoId, DownloadStatus> =
    mapOf(
        VideoId("aaaaaaaaaa1") to DownloadStatus.Downloaded(bytes = 100),
        VideoId("aaaaaaaaaa2") to waitingRow(),
        VideoId("aaaaaaaaaa3") to waitingRow(),
        VideoId("aaaaaaaaaa4") to waitingRow(),
        VideoId("aaaaaaaaaa5") to DownloadStatus.Downloaded(bytes = 100),
    )

private fun waitingRow() =
    DownloadStatus.Waiting(DownloadProgress(0, null), forSpace = true, byApp = true)

private fun videos(spaceWait: SpaceWait): InboxState =
    loaded(PREVIEW_CHANNELS, previewVideos).copy(downloads = waitingForSpace, spaceWait = spaceWait)

private fun caughtUp(spaceWait: SpaceWait): InboxState =
    InboxState(InboxContent.CaughtUp(PREVIEW_CHANNELS), spaceWait = spaceWait)

@Composable
internal fun AtLimitPreview() {
    InboxPreview(videos(wait(SEVERAL, atLimit)))
}

@Composable
internal fun AtLimitDynamicPreview() {
    InboxPreview(videos(wait(SEVERAL, atLimit)), dynamicColor = true)
}

@Composable
internal fun AtLimitOnePreview() {
    InboxPreview(caughtUp(wait(1, atLimit)))
}

@Composable
internal fun NearLimitPreview() {
    InboxPreview(videos(wait(SEVERAL, belowLimit)))
}

@Composable
internal fun NearLimitOnePreview() {
    InboxPreview(caughtUp(wait(1, belowLimit)))
}

@Composable
internal fun SpaceUnreadablePreview() {
    InboxPreview(videos(wait(SEVERAL, SpaceRoom.Unreadable)))
}

@Composable
internal fun SpaceUnreadableOnePreview() {
    InboxPreview(caughtUp(wait(1, SpaceRoom.Unreadable)))
}
