package io.github.dewfallapp

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.platform.app.InstrumentationRegistry
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.core.playback.PlaybackConnection
import io.github.dewfallapp.feature.inbox.ui.R as InboxR
import kotlin.test.assertNotNull
import kotlin.test.fail

/** How long a test waits for the inbox, and for Search subtitles to open. */
private const val SCREEN_TIMEOUT_MS = 10_000L

/**
 * How long a test waits for the player: the service's start, the links and the first frames on a
 * cold emulator that draws in software.
 */
private const val PLAYBACK_TIMEOUT_MS = 60_000L

/**
 * Opens Search subtitles from the inbox, through the "Choosing a search" sheet, types [text] and
 * presses the keyboard's search key. The caller waits for what the search shows.
 */
internal fun AndroidComposeTestRule<*, *>.searchSubtitlesFromInbox(text: String) {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val search = context.getString(InboxR.string.inbox_search)
    waitUntil(SCREEN_TIMEOUT_MS) {
        onAllNodes(hasContentDescription(search)).fetchSemanticsNodes().isNotEmpty()
    }
    onNodeWithContentDescription(search).performClick()
    chooseSearchSubtitles()
    waitUntil(SCREEN_TIMEOUT_MS) {
        onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty()
    }
    onNode(hasSetTextAction()).performTextInput(text)
    onNode(hasSetTextAction()).performImeAction()
}

/** Taps the moment whose line is [line] in Search subtitles' results. */
internal fun AndroidComposeTestRule<*, *>.tapMoment(line: String) {
    onNode(hasContentDescription(line, substring = true)).performClick()
}

/**
 * Waits until the player plays the video with [videoId], and returns its position at that first
 * look, so a start elsewhere can't pass by playing on to a moment. It reads the position in the
 * same main-thread call that sees it play. A failed playback ends the test at once.
 */
internal fun AndroidComposeTestRule<*, *>.firstPlayingMs(
    playback: PlaybackConnection,
    videoId: VideoId,
): Long {
    var position: Long? = null
    waitUntil(PLAYBACK_TIMEOUT_MS) {
        runOnUiThread {
            playback.failure.value?.let { fail("Playback failed: $it") }
            val player = playback.player.value
            val playing = player?.currentMediaItem?.mediaId?.let(playback::videoOf)
            if (player != null && playing == videoId && player.isPlaying) {
                position = player.currentPosition
            }
            position != null
        }
    }
    return assertNotNull(position)
}
