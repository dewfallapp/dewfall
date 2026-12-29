package io.github.dewfallapp.feature.subtitlesearch.logic

import io.github.dewfallapp.core.mvi.Next
import io.github.dewfallapp.core.mvi.Reducer

/**
 * The saved subtitles screen's reducer. The lines and the network change apart from each other, so
 * the lines stay while the network comes and goes. The screen has no effects: its button opens the
 * video through `:app`'s navigation. See openspec/specs/transcript-search/spec.md.
 */
object SubtitleTextReducer : Reducer<SubtitleTextState, SubtitleTextIntent, Nothing> {
    override fun reduce(
        state: SubtitleTextState,
        intent: SubtitleTextIntent,
    ): Next<SubtitleTextState, Nothing> =
        Next(
            when (intent) {
                is SubtitleTextIntent.ExcerptRead -> {
                    val excerpt = intent.excerpt
                    state.copy(
                        content =
                            if (excerpt == null) {
                                SubtitleTextContent.Gone
                            } else {
                                SubtitleTextContent.Lines(excerpt)
                            },
                    )
                }
                SubtitleTextIntent.ExcerptUnreadable -> {
                    state.copy(content = SubtitleTextContent.Failed)
                }
                is SubtitleTextIntent.NetworkChanged -> state.copy(hasNetwork = intent.hasNetwork)
            },
        )
}
