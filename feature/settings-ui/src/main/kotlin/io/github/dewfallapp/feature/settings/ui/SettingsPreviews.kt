package io.github.dewfallapp.feature.settings.ui

import androidx.compose.runtime.Composable
import io.github.dewfallapp.core.designsystem.theme.DewfallTheme
import io.github.dewfallapp.core.model.StorageLimit
import io.github.dewfallapp.feature.settings.logic.SettingsState

// Previews of the Settings screen. The @PreviewTest wrappers in src/screenshotTest carry their
// @Preview annotations and render them as screenshot tests. They use Dewfall's own palette, so the
// images don't depend on a wallpaper, except the dynamic color previews, whose wrappers name a
// fixed one. See docs/testing.md#screenshot-tests.

@Composable
private fun Preview(state: SettingsState, dynamicColor: Boolean = false) {
    DewfallTheme(dynamicColor = dynamicColor) { SettingsScreen(state = state, onIntent = {}) }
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

@Composable
internal fun SettingsChoosingPreview() {
    Preview(SettingsState(limit = StorageLimit.GB_20, choosing = true))
}

@Composable
internal fun SettingsChoosingDynamicPreview() {
    Preview(SettingsState(limit = StorageLimit.GB_20, choosing = true), dynamicColor = true)
}
