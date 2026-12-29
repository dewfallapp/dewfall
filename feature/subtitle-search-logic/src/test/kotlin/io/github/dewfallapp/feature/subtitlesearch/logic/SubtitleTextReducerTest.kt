package io.github.dewfallapp.feature.subtitlesearch.logic

import io.github.dewfallapp.core.model.SubtitleExcerpt
import io.github.dewfallapp.core.model.SubtitleExcerptLine
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes

private val EXCERPT =
    SubtitleExcerpt(
        title = "Starlight",
        channelName = "Orbit Hour",
        watchedAt = null,
        lines = listOf(SubtitleExcerptLine(7, 12.minutes, "the light")),
    )

class SubtitleTextReducerTest {
    private val opened = SubtitleTextState(lineId = 7, start = 12.minutes, matches = listOf(4..8))

    private fun SubtitleTextState.after(vararg intents: SubtitleTextIntent): SubtitleTextState =
        intents.fold(this) { state, intent -> SubtitleTextReducer.reduce(state, intent).state }

    @Test
    fun `it opens loading, with the network unknown`() {
        assertEquals(SubtitleTextContent.Loading, opened.content)
        assertEquals(null, opened.hasNetwork)
    }

    @Test
    fun `the lines show, and go once the match is gone`() {
        val shown = opened.after(SubtitleTextIntent.ExcerptRead(EXCERPT))
        assertEquals(opened.copy(content = SubtitleTextContent.Lines(EXCERPT)), shown)

        val gone = shown.after(SubtitleTextIntent.ExcerptRead(null))
        assertEquals(opened.copy(content = SubtitleTextContent.Gone), gone)
    }

    @Test
    fun `a failed read says so, and a later read shows the lines`() {
        val failed = opened.after(SubtitleTextIntent.ExcerptUnreadable)
        assertEquals(SubtitleTextContent.Failed, failed.content)

        val shown = failed.after(SubtitleTextIntent.ExcerptRead(EXCERPT))
        assertEquals(SubtitleTextContent.Lines(EXCERPT), shown.content)
    }

    @Test
    fun `the network changes nothing but itself, whatever the screen shows`() {
        val contents =
            listOf(
                SubtitleTextContent.Loading,
                SubtitleTextContent.Lines(EXCERPT),
                SubtitleTextContent.Gone,
                SubtitleTextContent.Failed,
            )
        for (content in contents) {
            for (hasNetwork in listOf(true, false)) {
                val state = opened.copy(content = content, hasNetwork = !hasNetwork)
                assertEquals(
                    state.copy(hasNetwork = hasNetwork),
                    state.after(SubtitleTextIntent.NetworkChanged(hasNetwork)),
                )
            }
        }
    }
}
