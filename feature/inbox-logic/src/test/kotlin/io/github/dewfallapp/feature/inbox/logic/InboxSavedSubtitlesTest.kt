package io.github.dewfallapp.feature.inbox.logic

import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.core.mvi.Next
import kotlin.test.Test
import kotlin.test.assertEquals

private val SAVED = VideoId("aaaaaaaaaa1")
private val OTHER = VideoId("bbbbbbbbbb1")

/** How the inbox's state follows which videos have saved subtitles, for the searchable mark. */
class InboxSavedSubtitlesTest {
    private fun reduce(state: InboxState, intent: InboxIntent): InboxState {
        val next = InboxReducer.reduce(state, intent)
        assertEquals(Next(next.state), next)
        return next.state
    }

    @Test
    fun `no video has the mark before the phone answers`() {
        assertEquals(emptySet(), InboxState().savedSubtitleIds)
    }

    @Test
    fun `the saved set is copied as it comes`() {
        val state = reduce(InboxState(), InboxIntent.SavedSubtitlesRead(setOf(SAVED, OTHER)))

        assertEquals(setOf(SAVED, OTHER), state.savedSubtitleIds)
    }

    @Test
    fun `a new saved set replaces the last and leaves the rest as it was`() {
        val content = InboxContent.CaughtUp(channelCount = 2)
        val state = InboxState(content = content, savedSubtitleIds = setOf(SAVED, OTHER))

        val after = reduce(state, InboxIntent.SavedSubtitlesRead(setOf(OTHER)))

        assertEquals(setOf(OTHER), after.savedSubtitleIds)
        assertEquals(content, after.content)
    }
}
