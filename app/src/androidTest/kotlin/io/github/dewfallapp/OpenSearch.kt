package io.github.dewfallapp

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import io.github.dewfallapp.core.ui.R as CoreUiR
import io.github.dewfallapp.feature.inbox.ui.R as InboxR

/** How long a test waits for the inbox's search button after the app starts. */
private const val INBOX_TIMEOUT_MS = 10_000L

/** How long a test waits for the "Choosing a search" sheet to show. */
private const val SHEET_TIMEOUT_MS = 5_000L

/**
 * Opens Search YouTube from the inbox, the app's first screen: the top bar's search button, then
 * "Search YouTube" in the "Choosing a search" sheet. It finds the button by its content
 * description, "Search", which no other node of the inbox has. See docs/testing.md#emulator-tests.
 */
internal fun AndroidComposeTestRule<*, *>.openSearchFromInbox() {
    val context = InstrumentationRegistry.getInstrumentation().targetContext
    val search = context.getString(InboxR.string.inbox_search)
    waitUntil(INBOX_TIMEOUT_MS) {
        onAllNodes(hasContentDescription(search)).fetchSemanticsNodes().isNotEmpty()
    }
    onNodeWithContentDescription(search).performClick()
    chooseSearch(CoreUiR.string.core_ui_search_youtube_line)
}

/**
 * Taps "Search YouTube" in the "Choosing a search" sheet, which a destination's search button
 * opened.
 */
internal fun AndroidComposeTestRule<*, *>.chooseSearchYouTube() {
    chooseSearch(CoreUiR.string.core_ui_search_youtube_line)
}

/**
 * Taps "Search subtitles" in the "Choosing a search" sheet, which a destination's search button
 * opened.
 */
internal fun AndroidComposeTestRule<*, *>.chooseSearchSubtitles() {
    chooseSearch(CoreUiR.string.core_ui_search_subtitles_line)
}

/**
 * Taps the sheet's row with the line [line]. It finds the row by its line, because the "No channels
 * yet" button of the inbox and of Channels also says "Search YouTube". A row reads as one node, so
 * the line finds the whole row.
 */
private fun AndroidComposeTestRule<*, *>.chooseSearch(line: Int) {
    val text = InstrumentationRegistry.getInstrumentation().targetContext.getString(line)
    waitUntil(SHEET_TIMEOUT_MS) {
        onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()
    }
    onNodeWithText(text).performClick()
}
