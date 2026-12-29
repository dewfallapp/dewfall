package io.github.dewfallapp.feature.subtitlesearch.ui

import androidx.compose.runtime.Composable
import io.github.dewfallapp.core.designsystem.theme.DewfallTheme
import io.github.dewfallapp.feature.subtitlesearch.logic.SubtitleTextContent
import io.github.dewfallapp.feature.subtitlesearch.logic.SubtitleTextState
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

// Previews of the saved subtitles screen with made-up lines, never real ones, after the SubOffline
// frame, and a fixed clock, so they don't change with the date. The @PreviewTest wrappers in
// src/screenshotTest carry their @Preview annotations and render them as screenshot tests. See
// docs/testing.md#screenshot-tests.

/** The screen with [state], in Dewfall's palette or, with [dynamicColor], the wallpaper's. */
@Composable
private fun SubtitleTextPreview(state: SubtitleTextState, dynamicColor: Boolean = false) {
    DewfallTheme(dynamicColor = dynamicColor) {
        SubtitleTextScreen(
            state = state,
            now = textPreviewNow,
            zone = textPreviewZone,
            onPlay = {},
            onBack = {},
        )
    }
}

@Composable
internal fun TextOfflinePreview() {
    SubtitleTextPreview(
        textPreviewState(SubtitleTextContent.Lines(starlightText), hasNetwork = false),
    )
}

@Composable
internal fun TextOfflineDynamicPreview() {
    SubtitleTextPreview(
        textPreviewState(SubtitleTextContent.Lines(starlightText), hasNetwork = false),
        dynamicColor = true,
    )
}

/** The phone has a network, so the card offers to play. */
@Composable
internal fun TextWithNetworkPreview() {
    SubtitleTextPreview(
        textPreviewState(SubtitleTextContent.Lines(starlightText), hasNetwork = true),
    )
}

@Composable
internal fun TextWithNetworkDynamicPreview() {
    SubtitleTextPreview(
        textPreviewState(SubtitleTextContent.Lines(starlightText), hasNetwork = true),
        dynamicColor = true,
    )
}

@Composable
internal fun TextMissingDetailsPreview() {
    SubtitleTextPreview(
        textPreviewState(
            SubtitleTextContent.Lines(missingDetails),
            hasNetwork = false,
            start = 59.minutes + 58.seconds,
        ),
    )
}

@Composable
internal fun TextArabicPreview() {
    SubtitleTextPreview(
        textPreviewState(
            SubtitleTextContent.Lines(arabic),
            hasNetwork = false,
            matches = listOf(placeOf(ARABIC_MATCH, "ضوء")),
        ),
    )
}

@Composable
internal fun TextGonePreview() {
    SubtitleTextPreview(textPreviewState(SubtitleTextContent.Gone, hasNetwork = true))
}

@Composable
internal fun TextGoneDynamicPreview() {
    SubtitleTextPreview(
        textPreviewState(SubtitleTextContent.Gone, hasNetwork = true),
        dynamicColor = true,
    )
}

@Composable
internal fun TextFailedPreview() {
    SubtitleTextPreview(textPreviewState(SubtitleTextContent.Failed, hasNetwork = false))
}

@Composable
internal fun TextFailedDynamicPreview() {
    SubtitleTextPreview(
        textPreviewState(SubtitleTextContent.Failed, hasNetwork = false),
        dynamicColor = true,
    )
}
