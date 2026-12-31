package io.github.dewfallapp.feature.settings.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import io.github.dewfallapp.core.designsystem.theme.DewfallSpacing
import io.github.dewfallapp.feature.settings.logic.DataMessage
import io.github.dewfallapp.feature.settings.logic.ImportCounts
import io.github.dewfallapp.feature.settings.logic.SettingsIntent
import io.github.dewfallapp.feature.settings.logic.SettingsState

/** The space between a message's words and its edges, as Material's snackbar has it. */
private val MessagePadding = 14.dp

/** The shadow under a message, Material's snackbar elevation. */
private val MessageElevation = 6.dp

/** The words of each message, as the data-export spec has them. */
internal val DataMessage.text: Int
    get() =
        when (this) {
            DataMessage.EXPORTED -> R.string.settings_data_exported
            DataMessage.EXPORT_FAILED -> R.string.settings_data_export_failed
            DataMessage.IMPORTED -> R.string.settings_data_imported
            DataMessage.IMPORT_FAILED -> R.string.settings_data_import_failed
            DataMessage.NOT_READABLE -> R.string.settings_data_not_readable
            DataMessage.NEWER -> R.string.settings_data_newer
        }

/**
 * The "Your data" card's two rows, after the "Settings" frames: "Export data" and "Import data",
 * each with its text. Tapping one reports [onExport] or [onImport], which open Android's file
 * picker. While [busy], an export or an import runs, so the rows are disabled and dimmed. A screen
 * reader reads each row as one item that can be activated.
 */
@Composable
internal fun DataCard(busy: Boolean, onExport: () -> Unit, onImport: () -> Unit) {
    Column {
        DataRow(
            title = stringResource(R.string.settings_data_export_title),
            text = stringResource(R.string.settings_data_export_text),
            enabled = !busy,
            onClick = onExport,
        )
        DataRow(
            title = stringResource(R.string.settings_data_import_title),
            text = stringResource(R.string.settings_data_import_text),
            enabled = !busy,
            onClick = onImport,
        )
    }
}

/** A row that is a button, such as "Export data": its [title] with its [text] under it. */
@Composable
internal fun DataRow(title: String, text: String, enabled: Boolean, onClick: () -> Unit) {
    SettingRow(
        modifier = Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick),
    ) {
        RowText(title = title, text = text, enabled = enabled)
    }
}

/**
 * The "Import data?" dialog, a BasicAlertDialog whose window holds [ImportDialogContent]. "Cancel",
 * the back gesture and a tap outside report [onCancel].
 */
// BasicAlertDialog is still marked experimental.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ImportDialog(counts: ImportCounts, onImport: () -> Unit, onCancel: () -> Unit) {
    BasicAlertDialog(onDismissRequest = onCancel) {
        ImportDialogContent(counts = counts, onImport = onImport, onCancel = onCancel)
    }
}

/**
 * The dialog's body, as Material's AlertDialog lays it out: "Import data?", what the file holds,
 * with each count in its plural, and "Cancel" and "Import", on the dialog's container. The previews
 * draw it without the dialog's window, as the storage limit's dialog does.
 */
@Composable
internal fun ImportDialogContent(
    counts: ImportCounts,
    onImport: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val channels =
        pluralStringResource(
            R.plurals.settings_data_confirm_channels,
            counts.channels,
            counts.channels,
        )
    val videos =
        pluralStringResource(R.plurals.settings_data_confirm_videos, counts.videos, counts.videos)
    val kept = pluralStringResource(R.plurals.settings_data_confirm_kept, counts.kept, counts.kept)
    Surface(
        modifier = modifier,
        shape = AlertDialogDefaults.shape,
        color = AlertDialogDefaults.containerColor,
        tonalElevation = AlertDialogDefaults.TonalElevation,
    ) {
        // The body scrolls in a window too short for it, such as a phone in landscape at the
        // largest font, so the buttons stay in reach.
        Column(
            modifier = Modifier.verticalScroll(rememberScrollState()).padding(DialogPadding),
        ) {
            Text(
                text = stringResource(R.string.settings_data_confirm_title),
                style = MaterialTheme.typography.headlineSmall,
                color = AlertDialogDefaults.titleContentColor,
                modifier = Modifier.padding(bottom = DewfallSpacing.md),
            )
            Text(
                text = stringResource(R.string.settings_data_confirm_text, channels, videos, kept),
                style = MaterialTheme.typography.bodyMedium,
                color = AlertDialogDefaults.textContentColor,
            )
            Row(
                modifier = Modifier.align(Alignment.End).padding(top = DewfallSpacing.lg),
                horizontalArrangement = Arrangement.spacedBy(DewfallSpacing.sm),
            ) {
                TextButton(onClick = onCancel) {
                    Text(text = stringResource(R.string.settings_data_confirm_cancel))
                }
                TextButton(onClick = onImport) {
                    Text(text = stringResource(R.string.settings_data_confirm_import))
                }
            }
        }
    }
}

/**
 * A message as the screen's SnackbarHost shows it: Material's snackbar shape, colors and shadow,
 * around words that wrap to as many lines as they need. Material's own Snackbar keeps two lines at
 * a fixed height, which cuts the second line at the largest font.
 */
@Composable
internal fun MessageSnackbar(message: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier.padding(DewfallSpacing.sm),
        shape = SnackbarDefaults.shape,
        color = SnackbarDefaults.color,
        contentColor = SnackbarDefaults.contentColor,
        shadowElevation = MessageElevation,
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            modifier =
                Modifier.fillMaxWidth()
                    .padding(horizontal = DewfallSpacing.md, vertical = MessagePadding),
        )
    }
}

/**
 * The storage limit's dialog and the "Keep subtitles for" dialog while each is open, the "Import
 * data?" dialog while it asks, and the "Copy debug info" dialog while it shows the info.
 */
@Composable
internal fun SettingsDialogs(state: SettingsState, actions: SettingsActions) {
    val onIntent = actions.onIntent
    val limit = state.limit
    if (state.choosing && limit != null) {
        LimitDialog(
            chosen = limit,
            onChoose = { onIntent(SettingsIntent.ChooseLimit(it)) },
            onClose = { onIntent(SettingsIntent.CloseLimit) },
        )
    }
    val retention = state.retention
    if (state.choosingRetention && retention != null) {
        RetentionDialog(
            chosen = retention,
            onChoose = { onIntent(SettingsIntent.ChooseRetention(it)) },
            onClose = { onIntent(SettingsIntent.CloseRetention) },
        )
    }
    val counts = state.confirm
    if (counts != null) {
        ImportDialog(
            counts = counts,
            onImport = { onIntent(SettingsIntent.ConfirmImport) },
            onCancel = { onIntent(SettingsIntent.CancelImport) },
        )
    }
    val debugInfo = state.debugInfo
    if (debugInfo != null) {
        DebugInfoDialog(
            info = debugInfo,
            onCopy = { actions.onCopyDebugInfo(debugInfo) },
            onCancel = { onIntent(SettingsIntent.CloseDebugInfo) },
        )
    }
}
