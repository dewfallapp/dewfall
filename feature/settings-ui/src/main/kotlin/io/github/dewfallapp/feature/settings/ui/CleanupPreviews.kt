package io.github.dewfallapp.feature.settings.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.dewfallapp.core.designsystem.theme.DewfallTheme
import io.github.dewfallapp.core.model.CleanupSettings
import io.github.dewfallapp.core.model.WatchedCleanup

// Previews of the Settings screen's Cleanup card, on the whole screen and alone, as
// SettingsPreviews.kt's note says.

/** "Never" chosen and the switch on, the other end of the defaults. */
private val NEVER_AND_CLEAR =
    READ.copy(cleanup = CleanupSettings(WatchedCleanup.NEVER, clearUnwatched = true))

@Composable
internal fun SettingsRightAwayPreview() {
    ScreenPreview(READ.copy(cleanup = CleanupSettings(WatchedCleanup.RIGHT_AWAY, false)))
}

@Composable
internal fun SettingsAfterAWeekPreview() {
    ScreenPreview(READ.copy(cleanup = CleanupSettings(WatchedCleanup.AFTER_A_WEEK, false)))
}

@Composable
internal fun SettingsNeverAndClearPreview() {
    ScreenPreview(NEVER_AND_CLEAR)
}

@Composable
internal fun SettingsNeverAndClearDynamicPreview() {
    ScreenPreview(NEVER_AND_CLEAR, dynamicColor = true)
}

/**
 * The Cleanup card's rows alone, which the whole screen's large font previews push below their
 * bottom edge.
 */
@Composable
private fun CleanupCardPreview(cleanup: CleanupSettings?) {
    DewfallTheme(dynamicColor = false) {
        Surface(modifier = Modifier.fillMaxWidth()) {
            CleanupCard(cleanup = cleanup, onIntent = {})
        }
    }
}

@Composable
internal fun CleanupCardNeverAndClearPreview() {
    CleanupCardPreview(NEVER_AND_CLEAR.cleanup)
}

@Composable
internal fun CleanupCardNotReadYetPreview() {
    CleanupCardPreview(null)
}
