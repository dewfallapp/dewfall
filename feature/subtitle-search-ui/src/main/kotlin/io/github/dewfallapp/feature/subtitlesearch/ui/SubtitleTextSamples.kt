package io.github.dewfallapp.feature.subtitlesearch.ui

import io.github.dewfallapp.core.model.SubtitleExcerpt
import io.github.dewfallapp.core.model.SubtitleExcerptLine
import io.github.dewfallapp.feature.subtitlesearch.logic.SubtitleTextContent
import io.github.dewfallapp.feature.subtitlesearch.logic.SubtitleTextState
import java.time.ZoneId
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

// The made-up lines and states that SubtitleTextPreviews.kt shows, never real subtitles.

internal val textPreviewNow = Instant.parse("2027-03-15T10:30:00Z")
internal val textPreviewZone = ZoneId.of("UTC")

private const val MATCH_ID = 4L
private const val MATCH =
    "The light from a star is a mix of colors, and the mix tells you how hot it is."

internal val starlightText =
    SubtitleExcerpt(
        title = "Reading the color of starlight",
        channelName = "Orbit Hour",
        watchedAt = textPreviewNow - 4.days,
        lines =
            listOf(
                SubtitleExcerptLine(1, 11.minutes + 41.seconds, "[Music]"),
                SubtitleExcerptLine(
                    2,
                    11.minutes + 58.seconds,
                    "Point a prism at the sun and you get a rainbow.",
                ),
                SubtitleExcerptLine(
                    3,
                    12.minutes + 14.seconds,
                    "Point one at a star through a telescope and you get the same thing, only " +
                        "fainter.",
                ),
                SubtitleExcerptLine(MATCH_ID, 12.minutes + 30.seconds, MATCH),
                SubtitleExcerptLine(
                    5,
                    12.minutes + 47.seconds,
                    "Blue-white stars burn hottest. Red ones are cooler, and usually older.",
                ),
                SubtitleExcerptLine(
                    6,
                    13.minutes + 2.seconds,
                    "So a star's color is a rough clock you can read from very far away.",
                ),
                SubtitleExcerptLine(7, 13.minutes + 15.seconds, "Now let's build one."),
            ),
    )

internal const val ARABIC_MATCH = "ضوء النجم مزيج من الألوان، والمزيج يخبرك كم هو حار."

/** Where [word] is in [line], as the search marks it. */
internal fun placeOf(line: String, word: String): IntRange {
    val start = line.indexOf(word)
    return start until start + word.length
}

/**
 * The video's first line as the match, across an hour, in a video whose title and channel weren't
 * saved and that is no longer marked watched.
 */
internal val missingDetails =
    SubtitleExcerpt(
        title = null,
        channelName = null,
        watchedAt = null,
        lines =
            listOf(
                SubtitleExcerptLine(MATCH_ID, 59.minutes + 58.seconds, MATCH),
                SubtitleExcerptLine(5, 1.hours + 4.seconds, "It left long before you were born."),
            ),
    )

/** A made-up Arabic title and lines, each with a full stop at its end. */
internal val arabic =
    SubtitleExcerpt(
        title = "قراءة لون ضوء النجوم.",
        channelName = "Orbit Hour",
        watchedAt = textPreviewNow - 1.days,
        lines =
            listOf(
                SubtitleExcerptLine(3, 12.minutes + 14.seconds, "انظر إلى السماء."),
                SubtitleExcerptLine(
                    MATCH_ID,
                    12.minutes + 30.seconds,
                    ARABIC_MATCH,
                ),
                SubtitleExcerptLine(5, 12.minutes + 47.seconds, "The next line is in English."),
            ),
    )

internal fun textPreviewState(
    content: SubtitleTextContent,
    hasNetwork: Boolean,
    start: Duration = 12.minutes + 30.seconds,
    matches: List<IntRange> = listOf(placeOf(MATCH, "light")),
) =
    SubtitleTextState(
        lineId = MATCH_ID,
        start = start,
        matches = matches,
        hasNetwork = hasNetwork,
        content = content,
    )
