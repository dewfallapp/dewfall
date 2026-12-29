package io.github.dewfallapp.feature.youtubesearch.ui

import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalCursorBlinkEnabled
import io.github.dewfallapp.core.designsystem.theme.DewfallTheme
import io.github.dewfallapp.core.model.ChannelId
import io.github.dewfallapp.feature.youtubesearch.logic.ChannelRow
import io.github.dewfallapp.feature.youtubesearch.logic.ResultsArea
import io.github.dewfallapp.feature.youtubesearch.logic.SearchRequest
import io.github.dewfallapp.feature.youtubesearch.logic.YouTubeSearchState
import java.time.ZoneId
import kotlin.time.Instant

// The preview of channel rows while the subscriptions are unknown, apart from
// YouTubeSearchPreviews.kt to keep each file small. Its channels are made up and have no image
// links, and the clock is fixed, as in the other previews. The @PreviewTest wrapper in
// src/screenshotTest carries its @Preview annotations. See docs/testing.md#screenshot-tests.

private val unknownChannels =
    listOf(
        ChannelRow(
            ChannelId("UCaaaaaaaaaaaaaaaaaaaaaa"),
            "Kettle and Crumb",
            "Bread, fermentation and old recipes",
            emptyList(),
        ),
        ChannelRow(ChannelId("UCbbbbbbbbbbbbbbbbbbbbbb"), "The Starter Jar", "", emptyList()),
    )

/** The subscriptions can't be read, or haven't been yet, so the channel rows show no button. */
@Composable
internal fun SubscriptionsUnknownPreview() {
    val found = ResultsArea.Results(SearchRequest("sourdough", 1), unknownChannels, emptyList())
    // A steady cursor draws the same every time, as YouTubeSearchPreviews.kt's previews say.
    CompositionLocalProvider(LocalCursorBlinkEnabled provides false) {
        DewfallTheme(dynamicColor = false) {
            YouTubeSearchScreen(
                state = YouTubeSearchState(lastRequestNumber = 1, results = found),
                textFieldState = rememberTextFieldState("sourdough"),
                now = Instant.parse("2027-03-15T10:30:00Z"),
                zone = ZoneId.of("UTC"),
                onIntent = {},
                onOpenVideo = {},
                onOpenChannel = {},
                onBack = {},
            )
        }
    }
}
