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
 * The screen has no effects, so its effect type is Nothing. See
 * openspec/changes/search-subtitles-screen/specs/transcript-search/spec.md.
 */
object SubtitleSearchReducer : Reducer<SubtitleSearchState, SubtitleSearchIntent, Nothing> {
    override fun reduce(
        state: SubtitleSearchState,
        intent: SubtitleSearchIntent,
    ): Next<SubtitleSearchState, Nothing> =
        Next(
            when (intent) {
                is SubtitleSearchIntent.QueryChanged -> state.typed(intent.text)
                SubtitleSearchIntent.Submit,
                SubtitleSearchIntent.SearchAgain -> state.searchedAgain()
                is SubtitleSearchIntent.CoveredChanged -> state.copy(coveredCount = intent.count)
                SubtitleSearchIntent.CoveredUnreadable -> state.copy(coveredCount = null)
                is SubtitleSearchIntent.SearchFinished -> state.finished(intent)
                is SubtitleSearchIntent.SearchFailed -> {
                    if (state.isLatest(intent.number)) {
                        state.copy(results = SubtitleResultsArea.Failed)
                    } else {
                        state
                    }
                }
                is SubtitleSearchIntent.DownloadsChanged -> state.copy(downloads = intent.statuses)
                SubtitleSearchIntent.DownloadsUnreadable -> state.copy(downloads = emptyMap())
                is SubtitleSearchIntent.KeptRead -> state.copy(keptIds = intent.ids)
                SubtitleSearchIntent.KeptUnreadable -> state.copy(keptIds = emptySet())
            },
        )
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
