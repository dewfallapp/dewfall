package io.github.dewfallapp.feature.settings.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.dewfallapp.core.ui.HandleEffects
import io.github.dewfallapp.feature.settings.logic.SettingsEffect
import io.github.dewfallapp.feature.settings.logic.SettingsIntent
import io.github.dewfallapp.feature.settings.logic.exportFileName
import java.time.LocalDate

/**
 * The Settings screen, with its ViewModel: the "Overnight downloads" card with the storage limit
 * and the battery setting, the "Cleanup" card, and the "Your data" card with the export and import.
 * [onOpenBatterySetting] runs when the user taps "Battery setting". See the settings spec in
 * openspec/.
 */
@Composable
fun Settings(onOpenBatterySetting: () -> Unit, modifier: Modifier = Modifier) {
    SettingsRoute(onOpenBatterySetting = onOpenBatterySetting, modifier = modifier)
}

/**
 * The types the export's picker offers to create: a JSON file, so the app that holds it names it
 * with ".json".
 */
private const val EXPORT_TYPE = "application/json"

/**
 * The types the import's picker shows: every type, because the app that holds a file reports its
 * type itself, and a filter could hide the user's own export, as the Takeout import's picker does.
 */
private val ImportTypes = arrayOf("*/*")

/**
 * Connects the screen to its ViewModel and to Android's file picker. [viewModel] comes from the
 * current ViewModelStoreOwner, the Settings screen's entry on the app's back stack, whose default
 * factory is Hilt's. The state is collected with the lifecycle, so the ViewModel stops reading
 * while the screen doesn't show. The pending effects show the "Your data" messages in the screen's
 * snackbar. The export's picker suggests a name with the phone's local date, read when the row is
 * tapped. The pickers grant access to the picked file for this export or import only.
 */
@Composable
internal fun SettingsRoute(
    onOpenBatterySetting: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SettingsViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pendingEffects by viewModel.pendingEffects.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val resources = LocalResources.current
    HandleEffects(pendingEffects, viewModel::effectHandled) { effect ->
        when (effect) {
            is SettingsEffect.ShowData -> {
                snackbarHostState.showSnackbar(resources.getString(effect.message.text))
            }
        }
    }
    val createDocument = ActivityResultContracts.CreateDocument(EXPORT_TYPE)
    val exportPicker =
        rememberLauncherForActivityResult(createDocument) { uri ->
            if (uri != null) viewModel.dispatch(SettingsIntent.ExportTo(uri.toString()))
        }
    val importPicker =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) viewModel.dispatch(SettingsIntent.ImportFrom(uri.toString()))
        }
    SettingsScreen(
        state = state,
        snackbarHostState = snackbarHostState,
        actions =
            SettingsActions(
                onIntent = viewModel::dispatch,
                onOpenBatterySetting = onOpenBatterySetting,
                onExport = { exportPicker.launch(exportFileName(LocalDate.now())) },
                onImport = { importPicker.launch(ImportTypes) },
            ),
        modifier = modifier,
    )
}
