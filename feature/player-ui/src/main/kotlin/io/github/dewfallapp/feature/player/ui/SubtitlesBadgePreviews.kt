package io.github.dewfallapp.feature.player.ui

import androidx.compose.runtime.Composable
import io.github.dewfallapp.core.model.PublishedTime
import io.github.dewfallapp.feature.player.logic.DetailsArea
import kotlin.time.Duration.Companion.days

// Previews of the video screen for a video whose subtitles are saved on the phone, with the "CC"
// badge, and the made-up video and player in PlayerPreviewParts.kt. The @PreviewTest wrappers in
// src/screenshotTest carry their @Preview annotations, as PlayerPreviews.kt's comment says. See
// docs/testing.md#screenshot-tests.

private val subtitledPage = shownPage.copy(subtitlesSaved = true)

private val noTimePage =
    subtitledPage.copy(details = DetailsArea.Shown(previewPage.copy(published = null)))

/** A publish line that doesn't fit beside the badge at the largest font on a narrow phone. */
private val longLinePage =
    subtitledPage.copy(
        details =
            DetailsArea.Shown(
                previewPage.copy(
                    published = PublishedTime(previewNow - 350.days, isApproximate = true),
                ),
            ),
    )

@Composable
internal fun SubtitledPreview() {
    PlayerScreenPreview(subtitledPage) { VideoAreaContent.Playing(PreviewPlayer(playing = true)) }
}

@Composable
internal fun SubtitledDynamicPreview() {
    PlayerScreenPreview(subtitledPage, dynamicColor = true) {
        VideoAreaContent.Playing(PreviewPlayer(playing = true))
    }
}

@Composable
internal fun SubtitledNoTimePreview() {
    PlayerScreenPreview(noTimePage) { VideoAreaContent.Playing(PreviewPlayer(playing = true)) }
}

@Composable
internal fun SubtitledNoTimeDynamicPreview() {
    PlayerScreenPreview(noTimePage, dynamicColor = true) {
        VideoAreaContent.Playing(PreviewPlayer(playing = true))
    }
}

@Composable
internal fun SubtitledLongLinePreview() {
    PlayerScreenPreview(longLinePage) { VideoAreaContent.Playing(PreviewPlayer(playing = true)) }
}

@Composable
internal fun SubtitledOfflinePreview() {
    PlayerScreenPreview(savedPage.copy(subtitlesSaved = true)) {
        VideoAreaContent.Playing(PreviewPlayer(playing = true))
    }
}
