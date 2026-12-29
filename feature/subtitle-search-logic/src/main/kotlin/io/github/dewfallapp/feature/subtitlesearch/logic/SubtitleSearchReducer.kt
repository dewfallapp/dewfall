package io.github.dewfallapp.feature.subtitlesearch.logic

import io.github.dewfallapp.core.model.hasLetterOrDigit
import io.github.dewfallapp.core.mvi.Next
import io.github.dewfallapp.core.mvi.Reducer

/**
 * The Search subtitles screen's reducer. A new text of the field makes a new request, unless it
 * holds no letter or digit, which shows the screen as before a search. The ViewModel runs a request
 * after the user stops typing, or at once after the search key or a change of the videos the search
 * covers. Only the latest request's answer counts, so the results are always those of a text the
 * field held, and in the end those of its latest text.
 *
 * A tapped moment waits in the state while the ViewModel checks whether its video can play, and the
 * check's end gives one effect, which opens the video or its saved subtitles. A second tap while
 * one waits changes nothing, so two quick taps open one screen, for the first tap's moment. See
 * openspec/specs/transcript-search/spec.md.
 */
object SubtitleSearchReducer :
    Reducer<SubtitleSearchState, SubtitleSearchIntent, SubtitleSearchEffect> {
    override fun reduce(
        state: SubtitleSearchState,
        intent: SubtitleSearchIntent,
    ): Next<SubtitleSearchState, SubtitleSearchEffect> =
        when (intent) {
            is SubtitleSearchIntent.OfTap -> state.afterTap(intent)
            is SubtitleSearchIntent.QueryChanged -> Next(state.typed(intent.text))
            SubtitleSearchIntent.Submit,
            SubtitleSearchIntent.SearchAgain -> Next(state.searchedAgain())
            is SubtitleSearchIntent.CoveredChanged -> Next(state.copy(coveredCount = intent.count))
            SubtitleSearchIntent.CoveredUnreadable -> Next(state.copy(coveredCount = null))
            is SubtitleSearchIntent.SearchFinished -> Next(state.finished(intent))
            is SubtitleSearchIntent.SearchFailed -> Next(state.failed(intent.number))
            is SubtitleSearchIntent.DownloadsChanged -> {
                Next(state.copy(downloads = intent.statuses))
            }
            SubtitleSearchIntent.DownloadsUnreadable -> Next(state.copy(downloads = emptyMap()))
            is SubtitleSearchIntent.KeptRead -> Next(state.copy(keptIds = intent.ids))
            SubtitleSearchIntent.KeptUnreadable -> Next(state.copy(keptIds = emptySet()))
        }
}

/** Keeps the first tap until its check ends, and then opens the video or its saved subtitles. */
private fun SubtitleSearchState.afterTap(
    intent: SubtitleSearchIntent.OfTap,
): Next<SubtitleSearchState, SubtitleSearchEffect> =
    when (intent) {
        is SubtitleSearchIntent.MomentTapped -> Next(copy(tapped = tapped ?: intent.tap))
        is SubtitleSearchIntent.MomentChecked -> {
            if (intent.tap == tapped) {
                Next(copy(tapped = null), listOf(intent.effect()))
            } else {
                Next(this)
            }
        }
        SubtitleSearchIntent.OpenedElsewhere -> Next(copy(tapped = null))
    }

/** What a checked tap opens: the video at the moment, or its saved subtitles. */
private fun SubtitleSearchIntent.MomentChecked.effect(): SubtitleSearchEffect =
    if (canPlay) {
        SubtitleSearchEffect.OpenVideo(tap.videoId, tap.moment.start)
    } else {
        SubtitleSearchEffect.OpenText(tap)
    }

/**
 * Keeps [text] and makes a request for it, trimmed, or shows the screen as before a search when it
 * has no letter or digit. The same text again changes nothing, so a configuration change, after
 * which the field sends its text again, searches nothing.
 */
private fun SubtitleSearchState.typed(text: String): SubtitleSearchState {
    if (text == this.text) return this
    val query = text.trim()
    return if (hasLetterOrDigit(query)) {
        requested(query).copy(text = text)
    } else {
        copy(text = text, request = null, results = SubtitleResultsArea.BeforeSearch)
    }
}

/** A new request for the current query, or no change when the field has nothing to search. */
private fun SubtitleSearchState.searchedAgain(): SubtitleSearchState {
    val query = request?.query ?: return this
    return requested(query)
}

private fun SubtitleSearchState.requested(query: String): SubtitleSearchState {
    val next = SubtitleSearchRequest(query, lastRequestNumber + 1)
    return copy(lastRequestNumber = next.number, request = next)
}

private fun SubtitleSearchState.isLatest(number: Long): Boolean = request?.number == number

/** Shows the error, if the search numbered [number] is the latest request. */
private fun SubtitleSearchState.failed(number: Long): SubtitleSearchState =
    if (isLatest(number)) copy(results = SubtitleResultsArea.Failed) else this

/** Shows the answer in [intent], if it is for the latest request. */
private fun SubtitleSearchState.finished(
    intent: SubtitleSearchIntent.SearchFinished,
): SubtitleSearchState {
    val query = request?.takeIf { it.number == intent.number }?.query ?: return this
    val area =
        if (intent.results.videos.isEmpty()) {
            SubtitleResultsArea.NoResults(query)
        } else {
            SubtitleResultsArea.Results(query, intent.results.videos, intent.results.hasMore)
        }
    return copy(results = area)
}
