package io.github.dewfallapp.core.model

import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/**
 * How long Dewfall keeps a video's saved subtitles, the choices of Settings' "Keep subtitles for",
 * in the order the dialog shows them. The overnight work deletes the subtitles saved more than
 * [keepFor] before its run started. See openspec/specs/transcript-search/spec.md. The user picked
 * it, so it is user data under ADR 0007: never log it.
 */
enum class SubtitleRetention(
    /** How long subtitles are kept, in fixed days, or null to keep them forever. */
    val keepFor: Duration?,
) {
    /** "3 months": 90 days. */
    THREE_MONTHS(90.days),

    /** "6 months": 180 days. */
    SIX_MONTHS(180.days),

    /** "1 year": 365 days. */
    ONE_YEAR(365.days),

    /** "Forever": nothing is deleted for its age. */
    FOREVER(null);

    /**
     * The time before which a run that started at [runStart] deletes saved subtitles, or null when
     * it deletes none.
     */
    fun cutoff(runStart: Instant): Instant? = keepFor?.let { runStart - it }

    companion object {
        /** The choice until the user makes one, as the design brief says. */
        val DEFAULT = FOREVER
    }
}
