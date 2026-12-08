package io.github.dewfallapp.feature.inbox.ui

import androidx.compose.runtime.Composable
import io.github.dewfallapp.core.model.DownloadProgress
import io.github.dewfallapp.core.model.DownloadStatus
import io.github.dewfallapp.core.model.VideoId

// The inbox in the morning after a night whose downloads didn't all finish, from InboxPreviews.kt's
// made-up channels and videos: the app's own waiting downloads offer "Download now", the user's
// own waiting download doesn't. The @PreviewTest wrappers in
// src/screenshotTest/.../InboxWaitingScreenshots.kt render them as screenshot tests. See
// docs/testing.md#screenshot-tests.

/**
 * The first card, which every preview shows, even at a large font: a download that the app queued
 * by itself and that still waits part way, then a waiting download that the user asked for. The
 * second card has another of the app's, with no bytes yet, and the rest are downloaded.
 */
private val waitingInTheMorning: Map<VideoId, DownloadStatus> =
    mapOf(
        VideoId("aaaaaaaaaa1") to DownloadStatus.Waiting(DownloadProgress(40, 100), byApp = true),
        VideoId("aaaaaaaaaa2") to DownloadStatus.Waiting(DownloadProgress(0, null), byApp = true),
        VideoId("aaaaaaaaaa3") to DownloadStatus.Waiting(DownloadProgress(0, null)),
        VideoId("aaaaaaaaaa4") to DownloadStatus.Downloaded(bytes = 100),
        VideoId("aaaaaaaaaa5") to DownloadStatus.Downloaded(bytes = 100),
        VideoId("aaaaaaaaaa6") to DownloadStatus.Downloaded(bytes = 100),
        VideoId("aaaaaaaaaa7") to DownloadStatus.Downloaded(bytes = 100),
    )

private val morning = loaded(PREVIEW_CHANNELS, previewVideos).copy(downloads = waitingInTheMorning)

@Composable
internal fun WaitingInTheMorningPreview() {
    InboxPreview(morning)
}

@Composable
internal fun WaitingInTheMorningDynamicPreview() {
    InboxPreview(morning, dynamicColor = true)
}
