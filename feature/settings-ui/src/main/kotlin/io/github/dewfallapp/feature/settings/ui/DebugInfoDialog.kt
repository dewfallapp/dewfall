package io.github.dewfallapp.feature.settings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import io.github.dewfallapp.core.designsystem.theme.DewfallSpacing
import io.github.dewfallapp.core.model.DebugInfo

/** The "Help" card's row, "Copy debug info" and its text, which opens the dialog. */
@Composable
internal fun DebugInfoRow(onClick: () -> Unit) {
    DataRow(
        title = stringResource(R.string.settings_debug_title),
        text = stringResource(R.string.settings_debug_text),
        enabled = true,
        onClick = onClick,
    )
}

/**
 * The "Copy debug info" dialog, a BasicAlertDialog whose window holds [DebugInfoDialogContent].
 * "Cancel", the back gesture and a tap outside report [onCancel]. See the debug-info spec in
 * openspec/.
 */
// BasicAlertDialog is still marked experimental.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DebugInfoDialog(info: DebugInfo, onCopy: () -> Unit, onCancel: () -> Unit) {
    BasicAlertDialog(onDismissRequest = onCancel) {
        DebugInfoDialogContent(info = info, onCopy = onCopy, onCancel = onCancel)
    }
}

/**
 * The dialog's body: its title, what "Copy" does, and the whole text that it copies. All of that
 * scrolls together, and "Cancel" and "Copy" stay under it, so they are in reach with a long stack
 * trace, a short window or the largest font. Each part of the text is an item of its own for a
 * screen reader, so it can skip a trace. The previews draw it without the dialog's window.
 */
@Composable
internal fun DebugInfoDialogContent(
    info: DebugInfo,
    onCopy: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val resources = LocalResources.current
    val parts = remember(info, resources) { debugInfoParts(info, resources::getString) }
    Surface(
        modifier = modifier,
        shape = AlertDialogDefaults.shape,
        color = AlertDialogDefaults.containerColor,
        tonalElevation = AlertDialogDefaults.TonalElevation,
    ) {
        Column(modifier = Modifier.padding(DialogPadding)) {
            Column(
                modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(DewfallSpacing.md),
            ) {
                Text(
                    text = stringResource(R.string.settings_debug_title),
                    style = MaterialTheme.typography.headlineSmall,
                    color = AlertDialogDefaults.titleContentColor,
                )
                Text(
                    text = stringResource(R.string.settings_debug_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = AlertDialogDefaults.textContentColor,
                )
                for (part in parts) {
                    Text(
                        text = part,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            Row(
                modifier = Modifier.align(Alignment.End).padding(top = DewfallSpacing.lg),
                horizontalArrangement = Arrangement.spacedBy(DewfallSpacing.sm),
            ) {
                TextButton(onClick = onCancel) {
                    Text(text = stringResource(R.string.settings_debug_cancel))
                }
                TextButton(onClick = onCopy) {
                    Text(text = stringResource(R.string.settings_debug_copy))
                }
            }
        }
    }
}
