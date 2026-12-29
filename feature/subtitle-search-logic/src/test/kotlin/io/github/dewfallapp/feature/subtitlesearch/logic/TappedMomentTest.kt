package io.github.dewfallapp.feature.subtitlesearch.logic

import io.github.dewfallapp.core.model.SubtitleMoment
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.feature.subtitlesearch.logic.SubtitleSearchIntent.MomentChecked
import io.github.dewfallapp.feature.subtitlesearch.logic.SubtitleSearchIntent.MomentTapped
import io.github.dewfallapp.feature.subtitlesearch.logic.SubtitleSearchIntent.OpenedElsewhere
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds

private fun tap(lineId: Long) =
    TappedMoment(
        VideoId("aqz-KE-bpKQ"),
        SubtitleMoment(lineId, lineId.seconds, (lineId + 2).seconds, "the light", listOf(4..8)),
    )

/** The reducer's part of tapping a moment. */
class TappedMomentTest {
    private fun reduce(state: SubtitleSearchState, intent: SubtitleSearchIntent) =
        SubtitleSearchReducer.reduce(state, intent)

    @Test
    fun `a tap waits for its check and opens nothing yet`() {
        val next = reduce(SubtitleSearchState(), MomentTapped(tap(1)))

        assertEquals(tap(1), next.state.tapped)
        assertEquals(emptyList(), next.effects)
    }

    @Test
    fun `a second tap while one waits changes nothing`() {
        val waiting = SubtitleSearchState(tapped = tap(1))

        val next = reduce(waiting, MomentTapped(tap(2)))

        assertEquals(waiting, next.state)
        assertEquals(emptyList(), next.effects)
    }

    @Test
    fun `a video that can play opens at the moment, once`() {
        val next = reduce(SubtitleSearchState(tapped = tap(5)), MomentChecked(tap(5), true))

        assertNull(next.state.tapped)
        assertEquals(
            listOf<SubtitleSearchEffect>(
                SubtitleSearchEffect.OpenVideo(VideoId("aqz-KE-bpKQ"), 5.seconds),
            ),
            next.effects,
        )
        assertEquals(emptyList(), reduce(next.state, MomentChecked(tap(5), true)).effects)
    }

    @Test
    fun `a video that can't play opens its saved subtitles, and the next tap waits again`() {
        val next = reduce(SubtitleSearchState(tapped = tap(5)), MomentChecked(tap(5), false))

        assertNull(next.state.tapped)
        assertEquals(
            listOf<SubtitleSearchEffect>(SubtitleSearchEffect.OpenText(tap(5))),
            next.effects,
        )
        assertEquals(tap(6), reduce(next.state, MomentTapped(tap(6))).state.tapped)
    }

    @Test
    fun `a tap is dropped when the user opens something else, and its late check opens nothing`() {
        val left = reduce(SubtitleSearchState(tapped = tap(5)), OpenedElsewhere)
        assertNull(left.state.tapped)
        assertEquals(emptyList(), left.effects)

        val late = reduce(left.state, MomentChecked(tap(5), false))
        assertEquals(left.state, late.state)
        assertEquals(emptyList(), late.effects)

        val other = SubtitleSearchState(tapped = tap(6))
        val stale = reduce(other, MomentChecked(tap(5), false))
        assertEquals(other, stale.state)
        assertEquals(emptyList(), stale.effects)
    }
}
