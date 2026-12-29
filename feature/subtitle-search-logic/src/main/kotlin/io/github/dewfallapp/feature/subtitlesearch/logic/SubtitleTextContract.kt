package io.github.dewfallapp.feature.subtitlesearch.logic

import io.github.dewfallapp.core.model.SubtitleExcerpt
import io.github.dewfallapp.core.mvi.MviIntent
import io.github.dewfallapp.core.mvi.MviState
import kotlin.time.Duration

/** What the saved subtitles screen shows under its top bar. */
sealed interface SubtitleTextContent {
    /** The phone hasn't answered yet. */
    data object Loading : SubtitleTextContent

    /** The lines around the match, with the video's saved details. */
    data class Lines(val excerpt: SubtitleExcerpt) : SubtitleTextContent

    /** The matching line is no longer saved. */
    data object Gone : SubtitleTextContent

    /** The read of the lines threw. */
    data object Failed : SubtitleTextContent
}

/**
 * The saved subtitles screen's state. [lineId], [start] and [matches] are the matching line's ID,
 * its start and the places in it where the words matched, which the screen opened with and which
 * never change. [hasNetwork] says whether the phone has a network, confirmed or not, or is null
 * until the phone answers. All of it but [hasNetwork] is user data, so never log it.
 */
data class SubtitleTextState(
    val lineId: Long,
    val start: Duration,
    val matches: List<IntRange>,
    val hasNetwork: Boolean? = null,
    val content: SubtitleTextContent = SubtitleTextContent.Loading,
) : MviState

/** What happens on the saved subtitles screen. */
sealed interface SubtitleTextIntent : MviIntent {
    /** The phone answered the lines around the match, or null when the match is no longer saved. */
    data class ExcerptRead(val excerpt: SubtitleExcerpt?) : SubtitleTextIntent

    /** The read of the lines threw. */
    data object ExcerptUnreadable : SubtitleTextIntent

    /** The phone has a network, whether or not Android confirmed that it reaches the internet. */
    data class NetworkChanged(val hasNetwork: Boolean) : SubtitleTextIntent
}
