package io.github.dewfallapp.feature.player.ui

import androidx.compose.runtime.Composable
import io.github.dewfallapp.feature.player.logic.SavedKeep

// Previews of the video screen for a kept video, whose chip says "Kept", with the made-up video and
// player in PlayerPreviewParts.kt. The @PreviewTest wrappers in src/screenshotTest carry their
// @Preview annotations, as PlayerPreviews.kt's comment says. See docs/testing.md#screenshot-tests.

private val keptPage = shownPage.copy(kept = SavedKeep.Known(kept = true))

@Composable
internal fun KeptPreview() {
    PlayerScreenPreview(keptPage) { VideoAreaContent.Playing(PreviewPlayer(playing = true)) }
}

@Composable
internal fun KeptDynamicPreview() {
    PlayerScreenPreview(keptPage, dynamicColor = true) {
        VideoAreaContent.Playing(PreviewPlayer(playing = true))
    }
}
