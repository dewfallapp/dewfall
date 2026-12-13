package io.github.dewfallapp.feature.subtitlesearch.logic

import io.github.dewfallapp.core.model.PublishedTime
import io.github.dewfallapp.core.model.TimeAgo
import io.github.dewfallapp.core.model.timeAgo
import java.time.ZoneId
import kotlin.time.Duration
import kotlin.time.Instant

/** How many lines the results show, over all their videos. */
val SubtitleResultsArea.Results.momentCount: Int
    get() = videos.sumOf { it.moments.size }

/** A moment's start, in whole hours, minutes and seconds, for its clock text and spoken time. */
data class ClockTime(val hours: Long, val minutes: Int, val seconds: Int) {
    /** The clock text: "03:12" under an hour, "1:02:03" from an hour on. */
    val text: String
        get() =
            if (hours > 0) {
                "$hours:${twoDigits(minutes)}:${twoDigits(seconds)}"
            } else {
                "${twoDigits(minutes)}:${twoDigits(seconds)}"
            }
}

private fun twoDigits(value: Int): String = value.toString().padStart(2, '0')

/** [start] as a clock time, its part of a second dropped. A time before zero counts as zero. */
fun clockTime(start: Duration): ClockTime =
    start.coerceAtLeast(Duration.ZERO).toComponents { hours, minutes, seconds, _ ->
        ClockTime(hours, minutes, seconds)
    }

/**
 * How long before [now] a video was marked watched at [watchedAt], counted by the calendar in
 * [zone], as Search YouTube's rows count days, weeks, months and years: the watched time counts as
 * approximate, so it never shows minutes or hours. A time after [now], such as after the phone's
 * clock was set back, counts as today, the nearest true words.
 */
fun watchedAgo(watchedAt: Instant, now: Instant, zone: ZoneId): TimeAgo =
    timeAgo(PublishedTime(watchedAt, isApproximate = true), now, zone) ?: TimeAgo.Today

/**
 * The ranges of [matches] that lie inside [text], to highlight. The search gives them sorted and
 * not overlapping; one that runs past the text's end is left out, so drawing never throws.
 */
fun highlights(text: String, matches: List<IntRange>): List<IntRange> = matches.filter { range ->
    range.first >= 0 && range.first <= range.last && range.last < text.length
}

/** A line break of any kind: Windows' CR LF, an old Mac's CR, or LF. */
private val LINE_BREAK = Regex("\\r\\n|\\r|\\n")

/**
 * Where [text] holds line breaks, last first, each a CR LF pair or a single CR or LF, so the field
 * can turn each into a space from the last one, which keeps the earlier ranges right.
 */
fun lineBreaksFromLast(text: CharSequence): List<IntRange> =
    LINE_BREAK.findAll(text).map { it.range }.toList().asReversed()
