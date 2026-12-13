package io.github.dewfallapp.feature.youtubesearch.ui

import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalCursorBlinkEnabled
import io.github.dewfallapp.core.designsystem.theme.DewfallTheme
import io.github.dewfallapp.feature.youtubesearch.logic.YouTubeSearchState
import java.time.ZoneId
import kotlin.time.Instant

// The preview of Search YouTube opened with a start text, apart from YouTubeSearchPreviews.kt to
// keep each file small. It shows no result, so it needs no made-up videos, and the clock is fixed,
// as in the other previews. The @PreviewTest wrapper in src/screenshotTest carries its @Preview
// annotations. See docs/testing.md#screenshot-tests.

/** Opened from Search subtitles' "Search YouTube instead", with its text and nothing sent. */
@Composable
internal fun StartTextPreview() {
    // A steady cursor draws the same every time, as YouTubeSearchPreviews.kt's previews say.
    CompositionLocalProvider(LocalCursorBlinkEnabled provides false) {
        DewfallTheme(dynamicColor = false) {
            YouTubeSearchScreen(
                state = YouTubeSearchState(),
                textFieldState = rememberTextFieldState("lighthouse"),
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
