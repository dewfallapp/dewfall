package io.github.dewfallapp.feature.subtitlesearch.ui

import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalCursorBlinkEnabled
import io.github.dewfallapp.core.designsystem.theme.DewfallTheme
import io.github.dewfallapp.core.model.DownloadStatus
import io.github.dewfallapp.core.model.SubtitleMoment
import io.github.dewfallapp.core.model.SubtitleSearchVideo
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.core.ui.PreviewImages
import io.github.dewfallapp.feature.subtitlesearch.logic.SubtitleResultsArea
import io.github.dewfallapp.feature.subtitlesearch.logic.SubtitleSearchRequest
import io.github.dewfallapp.feature.subtitlesearch.logic.SubtitleSearchState
import java.time.ZoneId
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

// Previews with made-up videos and lines, never real ones, after the SubResults frame, and a fixed
// clock, so they don't change with the date. The cards have no image links, so screenshots never
// load or show a real image. The @PreviewTest wrappers in src/screenshotTest carry their @Preview
// annotations and render them as screenshot tests. They use Dewfall's own palette, so the images
// don't depend on a wallpaper, except the dynamic color previews, whose wrappers name a fixed one.
// See docs/testing.md#screenshot-tests.

private val previewNow = Instant.parse("2027-03-15T10:30:00Z")
private val previewZone = ZoneId.of("UTC")

/** A made-up line, with each "light" in it, and each word that starts with it, matched. */
private fun moment(id: Long, start: Duration, text: String) =
    SubtitleMoment(
        lineId = id,
        start = start,
        end = start + 4.seconds,
        text = text,
        matches = Regex("light\\w*").findAll(text).map { it.range }.toList(),
    )

private val readingRooms =
    SubtitleSearchVideo(
        videoId = VideoId("aaaaaaaaaaa"),
        title = "How reading rooms were lit before electric lamps",
        channelId = null,
        channelName = "Larkspur Lectures",
        duration = 1.hours + 14.minutes,
        thumbnails = emptyList(),
        watchedAt = previewNow - 2.hours,
        moments =
            listOf(
                moment(
                    1,
                    3.minutes + 12.seconds,
                    "For most of history, the only reading light worth trusting came from the sky.",
                ),
                moment(
                    2,
                    18.minutes + 24.seconds,
                    "Pale plaster walls threw the light back down onto the desks.",
                ),
                moment(
                    3,
                    41.minutes + 5.seconds,
                    "A reader never sat in their own shadow, because the light came from above.",
                ),
            ),
    )

private val tabletop =
    SubtitleSearchVideo(
        videoId = VideoId("bbbbbbbbbbb"),
        title = "Planing a tabletop flat by eye",
        channelId = null,
        channelName = "Tidewater Woodshop",
        duration = 36.minutes,
        thumbnails = emptyList(),
        watchedAt = previewNow - 4.days,
        moments =
            listOf(
                moment(
                    4,
                    7.minutes + 48.seconds,
                    "Hold the straightedge against the light and look for any bright gaps " +
                        "underneath.",
                ),
            ),
    )

private val starlight =
    SubtitleSearchVideo(
        videoId = VideoId("ccccccccccc"),
        title = null,
        channelId = null,
        channelName = "Orbit Hour",
        duration = 52.minutes,
        thumbnails = emptyList(),
        watchedAt = previewNow - 9.days,
        moments =
            listOf(
                moment(
                    5,
                    12.minutes + 30.seconds,
                    "The light from a star is a mix of colors, and the mix tells you how hot " +
                        "it is.",
                ),
                moment(
                    6,
                    1.hours + 2.minutes + 3.seconds,
                    "Some of this light left its star before there were people to look up at it.",
                ),
            ),
    )

/**
 * [results] with [text] in the field, [coveredCount] covered videos, two downloads and one kept.
 */
internal fun previewState(
    results: SubtitleResultsArea,
    text: String,
    coveredCount: Int? = 24,
) =
    SubtitleSearchState(
        text = text,
        lastRequestNumber = 1,
        request = SubtitleSearchRequest(text, 1).takeIf { text.isNotEmpty() },
        results = results,
        coveredCount = coveredCount,
        downloads =
            mapOf(
                readingRooms.videoId to DownloadStatus.Downloaded(bytes = 1),
                tabletop.videoId to DownloadStatus.Downloaded(bytes = 1),
            ),
        keptIds = setOf(tabletop.videoId),
    )

private val results =
    SubtitleResultsArea.Results(
        query = "light",
        videos = listOf(readingRooms, tabletop, starlight),
        hasMore = false,
    )

/** The screen with [state], in Dewfall's palette or, with [dynamicColor], the wallpaper's. */
@Composable
internal fun SubtitleSearchPreview(state: SubtitleSearchState, dynamicColor: Boolean = false) {
    // The search field takes focus, and its cursor blinks with the clock, so a screenshot would
    // catch it on or off depending on how long the render took. A steady cursor draws the same
    // every time.
    CompositionLocalProvider(LocalCursorBlinkEnabled provides false) {
        DewfallTheme(dynamicColor = dynamicColor) {
            PreviewImages {
                SubtitleSearchScreen(
                    state = state,
                    textFieldState = rememberTextFieldState(state.text),
                    now = previewNow,
                    zone = previewZone,
                    onIntent = {},
                    onOpenVideo = {},
                    onOpenMoment = { _, _ -> },
                    onSearchYouTube = {},
                    onBack = {},
                )
            }
        }
    }
}

@Composable
internal fun BeforeSearchPreview() {
    SubtitleSearchPreview(previewState(SubtitleResultsArea.BeforeSearch, text = ""))
}

@Composable
internal fun BeforeSearchDynamicPreview() {
    SubtitleSearchPreview(
        previewState(SubtitleResultsArea.BeforeSearch, text = ""),
        dynamicColor = true,
    )
}

@Composable
internal fun ResultsPreview() {
    SubtitleSearchPreview(previewState(results, text = "light"))
}

@Composable
internal fun ResultsDynamicPreview() {
    SubtitleSearchPreview(previewState(results, text = "light"), dynamicColor = true)
}

@Composable
internal fun MoreMatchedPreview() {
    SubtitleSearchPreview(
        previewState(results.copy(hasMore = true), text = "light"),
    )
}

@Composable
internal fun MoreMatchedDynamicPreview() {
    SubtitleSearchPreview(
        previewState(results.copy(hasMore = true), text = "light"),
        dynamicColor = true,
    )
}
