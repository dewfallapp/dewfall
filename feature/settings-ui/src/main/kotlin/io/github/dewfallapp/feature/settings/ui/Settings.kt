package io.github.dewfallapp.feature.settings.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

/**
 * The Settings screen, with its ViewModel: today the "Overnight downloads" card with the storage
 * limit and the battery setting. [onOpenBatterySetting] runs when the user taps "Battery setting".
 * See the settings spec in openspec/.
 */
@Composable
fun Settings(onOpenBatterySetting: () -> Unit, modifier: Modifier = Modifier) {
    SettingsRoute(onOpenBatterySetting = onOpenBatterySetting, modifier = modifier)
}

/**
 * Connects the screen to its ViewModel. [viewModel] comes from the current ViewModelStoreOwner, the
 * Settings screen's entry on the app's back stack, whose default factory is Hilt's. The state is
 * collected with the lifecycle, so the ViewModel stops reading while the screen doesn't show.
 */
@Composable
internal fun SettingsRoute(
    onOpenBatterySetting: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    SettingsScreen(
        state = state,
        onIntent = viewModel::dispatch,
        onOpenBatterySetting = onOpenBatterySetting,
        modifier = modifier,
    )
}
