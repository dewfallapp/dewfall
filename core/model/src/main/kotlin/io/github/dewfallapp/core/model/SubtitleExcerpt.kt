package io.github.dewfallapp.core.model

import kotlin.time.Duration
import kotlin.time.Instant

/**
 * A saved line that a search matched, with a few saved lines before and after it, and the details
 * saved with the video's subtitles. Every field is user data, and so is toString, so never log it.
 * See ADR 0007 and openspec/specs/transcript-search.
 */
data class SubtitleExcerpt(
    val title: String?,
    val channelName: String?,
    /** When the video was marked watched, or null when it isn't marked watched now. */
    val watchedAt: Instant?,
    /** The lines in the order of their start, the matching one among them. */
    val lines: List<SubtitleExcerptLine>,
)

/** One saved line of a [SubtitleExcerpt]. Its text is user data, so never log it. */
data class SubtitleExcerptLine(
    /** The line's ID among the saved lines, as [SubtitleMoment.lineId]. */
    val lineId: Long,
    /** When the line appears, from the start of the video. */
    val start: Duration,
    /** The whole line, which may hold line breaks. */
    val text: String,
)
