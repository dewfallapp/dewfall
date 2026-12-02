package io.github.dewfallapp.feature.settings.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.dewfallapp.core.designsystem.theme.DewfallSpacing
import io.github.dewfallapp.core.designsystem.theme.DewfallTheme
import io.github.dewfallapp.core.model.StorageLimit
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

@Composable
internal fun SettingsPreview() {
    Preview(SettingsState(limit = StorageLimit.GB_10))
}

@Composable
internal fun SettingsDynamicPreview() {
    Preview(SettingsState(limit = StorageLimit.GB_10), dynamicColor = true)
}

@Composable
internal fun SettingsNotReadYetPreview() {
    Preview(SettingsState())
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
