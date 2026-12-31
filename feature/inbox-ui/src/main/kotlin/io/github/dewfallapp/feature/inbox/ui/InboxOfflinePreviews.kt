package io.github.dewfallapp.feature.inbox.ui

import androidx.compose.runtime.Composable
import io.github.dewfallapp.core.model.DownloadFailure
import io.github.dewfallapp.core.model.DownloadProgress
import io.github.dewfallapp.core.model.DownloadStatus
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.feature.inbox.logic.InboxContent
import io.github.dewfallapp.feature.inbox.logic.InboxState

// The inbox while the phone is offline, as in the design's "Inbox, offline" frame, from
// InboxPreviews.kt's made-up channels and videos. The @PreviewTest wrappers in
// src/screenshotTest/.../InboxOfflineScreenshots.kt render them as screenshot tests. See
// docs/testing.md#screenshot-tests.

/**
 * The first card has a downloaded video and one with no download, the second a waiting download of
 * the app's, which can't stream either, and one that the user asked for, which keeps its words. The
 * rest have a running, a paused and a failed download, which keep theirs. The downloaded one comes
 * first because with "Can't stream right now" there, one edge pixel of its glyph came out a shade
 * different on Linux than on the Mac.
 */
private val offlineDownloads: Map<VideoId, DownloadStatus> =
    mapOf(
        VideoId("aaaaaaaaaa1") to DownloadStatus.Downloaded(bytes = 100),
        VideoId("aaaaaaaaaa2") to DownloadStatus.Waiting(DownloadProgress(0, null), byApp = true),
        VideoId("aaaaaaaaaa4") to DownloadStatus.Waiting(DownloadProgress(42, 100)),
        VideoId("aaaaaaaaaa5") to DownloadStatus.Downloading(DownloadProgress(42, 100)),
        VideoId("aaaaaaaaaa6") to DownloadStatus.Paused(DownloadProgress(42, 100)),
        VideoId("aaaaaaaaaa7") to DownloadStatus.Failed(DownloadFailure.YOUTUBE),
    )

private val offlineVideos =
    loaded(PREVIEW_CHANNELS, previewVideos).copy(downloads = offlineDownloads, offline = true)

private val offlineCaughtUp = InboxState(InboxContent.CaughtUp(PREVIEW_CHANNELS), offline = true)

@Composable
internal fun OfflinePreview() {
    InboxPreview(offlineVideos)
}

@Composable
internal fun OfflineDynamicPreview() {
    InboxPreview(offlineVideos, dynamicColor = true)
}

@Composable
internal fun CaughtUpOfflinePreview() {
    InboxPreview(offlineCaughtUp)
}

@Composable
internal fun CaughtUpOfflineDynamicPreview() {
    InboxPreview(offlineCaughtUp, dynamicColor = true)
}
