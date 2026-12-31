package io.github.dewfallapp.feature.settings.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import io.github.dewfallapp.core.designsystem.theme.DewfallSpacing
import io.github.dewfallapp.core.designsystem.theme.DewfallTheme
import io.github.dewfallapp.core.model.CleanupSettings
import io.github.dewfallapp.core.model.StorageLimit
import io.github.dewfallapp.core.model.SubtitleRetention
import io.github.dewfallapp.feature.settings.logic.SettingsState

// Previews of the Settings screen. The @PreviewTest wrappers in src/screenshotTest carry their
// @Preview annotations and render them as screenshot tests. They use Dewfall's own palette, so the
// images don't depend on a wallpaper, except the dynamic color previews, whose wrappers name a
// fixed one. See docs/testing.md#screenshot-tests.

/** The whole Settings screen in [state]. */
@Composable
internal fun ScreenPreview(state: SettingsState, dynamicColor: Boolean = false) {
    DewfallTheme(dynamicColor = dynamicColor) {
        SettingsScreen(
            state = state,
            snackbarHostState = remember { SnackbarHostState() },
            actions =
                SettingsActions(
                    onIntent = {},
                    onOpenBatterySetting = {},
                    onExport = {},
                    onImport = {},
                    onCopyDebugInfo = {},
                    onOpenLicenses = {},
                ),
        )
    }
}

/** Every setting read, with the defaults. */
internal val READ =
    SettingsState(
        limit = StorageLimit.GB_10,
        cleanup = CleanupSettings.DEFAULT,
        retention = SubtitleRetention.DEFAULT,
    )

@Composable
internal fun SettingsPreview() {
    ScreenPreview(READ)
}

@Composable
internal fun SettingsDynamicPreview() {
    ScreenPreview(READ, dynamicColor = true)
}

@Composable
internal fun SettingsNotReadYetPreview() {
    ScreenPreview(SettingsState())
}

@Composable
internal fun SettingsNotReadYetDynamicPreview() {
    ScreenPreview(SettingsState(), dynamicColor = true)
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

/** Every setting read while an export runs, so the "Your data" rows are disabled. */
@Composable
internal fun SettingsDataBusyPreview() {
    ScreenPreview(READ.copy(dataBusy = true))
}

/** Every setting read, in a window tall enough for every card, down to "About". */
@Composable
internal fun SettingsWholePreview() {
    ScreenPreview(READ)
}

@Composable
internal fun SettingsWholeDynamicPreview() {
    ScreenPreview(READ, dynamicColor = true)
}
