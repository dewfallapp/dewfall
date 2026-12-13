package io.github.dewfallapp.feature.subtitlesearch.ui

import androidx.compose.runtime.Composable
import io.github.dewfallapp.feature.subtitlesearch.logic.SubtitleResultsArea

// The previews of Search subtitles' states with no results, apart from SubtitleSearchPreviews.kt to
// keep each file small. They use its made-up state and fixed clock, and the @PreviewTest wrappers
// in src/screenshotTest carry their @Preview annotations. See docs/testing.md#screenshot-tests.

@Composable
internal fun NoResultsPreview() {
    SubtitleSearchPreview(
        previewState(SubtitleResultsArea.NoResults("lighthouse"), text = "lighthouse"),
    )
}

@Composable
internal fun NoResultsDynamicPreview() {
    SubtitleSearchPreview(
        previewState(SubtitleResultsArea.NoResults("lighthouse"), text = "lighthouse"),
        dynamicColor = true,
    )
}

/** No watched video has saved subtitles yet. */
@Composable
internal fun NoVideosPreview() {
    SubtitleSearchPreview(
        previewState(
            SubtitleResultsArea.NoResults("lighthouse"),
            text = "lighthouse",
            coveredCount = 0,
        ),
    )
}

@Composable
internal fun NoVideosDynamicPreview() {
    SubtitleSearchPreview(
        previewState(
            SubtitleResultsArea.NoResults("lighthouse"),
            text = "lighthouse",
            coveredCount = 0,
        ),
        dynamicColor = true,
    )
}

/** The number of covered videos can't be read, so the line under the title hides. */
@Composable
internal fun NoResultsUnknownCountPreview() {
    SubtitleSearchPreview(
        previewState(
            SubtitleResultsArea.NoResults("lighthouse"),
            text = "lighthouse",
            coveredCount = null,
        ),
    )
}

@Composable
internal fun FailedPreview() {
    SubtitleSearchPreview(previewState(SubtitleResultsArea.Failed, text = "light"))
}

@Composable
internal fun FailedDynamicPreview() {
    SubtitleSearchPreview(
        previewState(SubtitleResultsArea.Failed, text = "light"),
        dynamicColor = true,
    )
}
