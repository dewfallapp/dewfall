package io.github.dewfallapp.feature.player.logic

import io.github.dewfallapp.core.model.ChannelId
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.core.model.VideoKind
import io.github.dewfallapp.core.model.VideoSummary
import io.github.dewfallapp.core.model.YouTubeError
import io.github.dewfallapp.core.model.YouTubeResult
import io.github.dewfallapp.core.mvi.Next
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

/** The summary saved with the video's download, made up. */
private val SUMMARY =
    VideoSummary(
        id = VideoId("aqz-KE-bpKQ"),
        title = "How reading rooms were lit before electric lamps",
        channelId = ChannelId("UCLA_DiR1FfKNvjuUpBHmylQ"),
        channelName = "Larkspur Lectures",
        duration = null,
        published = null,
        thumbnails = emptyList(),
        kind = VideoKind.VIDEO,
    )

/** Whether the "CC" badge shows, in the reducer. */
class SavedSubtitlesTest {
    private fun PlayerState.after(vararg intents: PlayerIntent): PlayerState =
        intents.fold(this) { state, intent -> PlayerReducer.reduce(state, intent).state }

    private val saved = PlayerIntent.SavedSubtitlesChanged(saved = true)
    private val deleted = PlayerIntent.SavedSubtitlesChanged(saved = false)

    @Test
    fun `no subtitles count as saved before the database answers`() {
        assertFalse(PlayerState().subtitlesSaved)
    }

    @Test
    fun `each answer sets it and changes nothing else`() {
        val before =
            PlayerState().after(PlayerIntent.Load, PlayerIntent.WatchStateChanged(watched = true))

        assertEquals(
            Next(before.copy(subtitlesSaved = true)),
            PlayerReducer.reduce(before, saved),
        )
        assertEquals(before, before.after(saved, deleted))
    }

    @Test
    fun `it stays through a failure, the saved details and another try`() {
        val offline =
            PlayerState()
                .after(
                    PlayerIntent.Load,
                    saved,
                    PlayerIntent.DetailsFinished(1, YouTubeResult.Failure(YouTubeError.NETWORK)),
                )
        assertIs<DetailsArea.Failed>(offline.details)
        assertTrue(offline.subtitlesSaved)

        val savedDetails = offline.after(PlayerIntent.SavedVideoChanged(SUMMARY))
        assertIs<DetailsArea.Saved>(savedDetails.details)
        assertTrue(savedDetails.subtitlesSaved)

        val again = savedDetails.after(PlayerIntent.TryAgain)
        assertIs<DetailsArea.Loading>(again.details)
        assertTrue(again.subtitlesSaved)
    }
}
