package io.github.dewfallapp.feature.settings.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.dewfallapp.core.designsystem.theme.DewfallSpacing
import io.github.dewfallapp.core.designsystem.theme.DewfallTheme
import io.github.dewfallapp.core.model.CleanupSettings
import io.github.dewfallapp.core.model.StorageLimit
import io.github.dewfallapp.core.model.WatchedCleanup
import io.github.dewfallapp.feature.settings.logic.SettingsState

// Previews of the Settings screen. The @PreviewTest wrappers in src/screenshotTest carry their
// @Preview annotations and render them as screenshot tests. They use Dewfall's own palette, so the
// images don't depend on a wallpaper, except the dynamic color previews, whose wrappers name a
// fixed one. See docs/testing.md#screenshot-tests.

@Composable
private fun Preview(state: SettingsState, dynamicColor: Boolean = false) {
    DewfallTheme(dynamicColor = dynamicColor) {
        SettingsScreen(state = state, onIntent = {}, onOpenBatterySetting = {})
    }
}

/** Every setting read, with the defaults. */
private val READ = SettingsState(limit = StorageLimit.GB_10, cleanup = CleanupSettings.DEFAULT)

/** "Never" chosen and the switch on, the other end of the defaults. */
private val NEVER_AND_CLEAR =
    READ.copy(cleanup = CleanupSettings(WatchedCleanup.NEVER, clearUnwatched = true))

@Composable
internal fun SettingsPreview() {
    Preview(READ)
}

@Composable
internal fun SettingsDynamicPreview() {
    Preview(READ, dynamicColor = true)
}

@Composable
internal fun SettingsNotReadYetPreview() {
    Preview(SettingsState())
}

@Composable
internal fun SettingsNotReadYetDynamicPreview() {
    Preview(SettingsState(), dynamicColor = true)
}

@Composable
internal fun SettingsRightAwayPreview() {
    Preview(READ.copy(cleanup = CleanupSettings(WatchedCleanup.RIGHT_AWAY, false)))
}

@Composable
internal fun SettingsAfterAWeekPreview() {
    Preview(READ.copy(cleanup = CleanupSettings(WatchedCleanup.AFTER_A_WEEK, false)))
}

@Composable
internal fun SettingsNeverAndClearPreview() {
    Preview(NEVER_AND_CLEAR)
}

@Composable
internal fun SettingsNeverAndClearDynamicPreview() {
    Preview(NEVER_AND_CLEAR, dynamicColor = true)
}

/**
 * The Cleanup card's rows alone, which the whole screen's large font previews push below their
 * bottom edge.
 */
@Composable
private fun CleanupCardPreview(cleanup: CleanupSettings?) {
    DewfallTheme(dynamicColor = false) {
        Surface(modifier = Modifier.fillMaxWidth()) {
            Column { CleanupCard(cleanup = cleanup, onIntent = {}) }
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

/** The storage limit's dialog, drawn without its window, as LimitDialogContent says. */
@Composable
private fun DialogPreview(dynamicColor: Boolean) {
    DewfallTheme(dynamicColor = dynamicColor) {
        Surface(modifier = Modifier.fillMaxWidth()) {
            LimitDialogContent(
                chosen = StorageLimit.GB_20,
                onChoose = {},
                onClose = {},
                modifier = Modifier.padding(DewfallSpacing.lg),
            )
        }
    }
}

@Composable
internal fun LimitDialogPreview() {
    DialogPreview(dynamicColor = false)
}

@Composable
internal fun LimitDialogDynamicPreview() {
    DialogPreview(dynamicColor = true)
}
