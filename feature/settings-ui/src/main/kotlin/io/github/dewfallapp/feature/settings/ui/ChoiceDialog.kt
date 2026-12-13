package io.github.dewfallapp.feature.settings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import io.github.dewfallapp.core.designsystem.theme.DewfallSpacing

/**
 * A choice dialog's body, as Material's AlertDialog lays it out: its [title], the [choices] as a
 * radio group with [chosen] marked, each with its [label], and "Cancel", on the dialog's container.
 * Choosing one reports it through [onChoose], and "Cancel" reports [onClose]. The radio group
 * follows Compose's radio button guide: each row is `selectable` with the RadioButton role, and the
 * button itself takes no click. The previews draw it without the dialog's window, whose scrim
 * renders differently on the Mac and on the workflow's Linux.
 */
@Composable
internal fun <T> ChoiceDialogContent(
    title: String,
    choices: List<T>,
    chosen: T,
    label: @Composable (T) -> String,
    onChoose: (T) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = AlertDialogDefaults.shape,
        color = AlertDialogDefaults.containerColor,
        tonalElevation = AlertDialogDefaults.TonalElevation,
    ) {
        // The body scrolls in a window too short for it, such as a phone in landscape at the
        // largest font, so "Cancel" stays in reach.
        Column(modifier = Modifier.verticalScroll(rememberScrollState()).padding(DialogPadding)) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                color = AlertDialogDefaults.titleContentColor,
                modifier = Modifier.padding(bottom = DewfallSpacing.md),
            )
            Column(modifier = Modifier.selectableGroup()) {
                for (choice in choices) {
                    Row(
                        modifier =
                            Modifier.fillMaxWidth()
                                .heightIn(min = ChoiceHeight)
                                .selectable(
                                    selected = choice == chosen,
                                    role = Role.RadioButton,
                                    onClick = { onChoose(choice) },
                                ),
                        horizontalArrangement = Arrangement.spacedBy(DewfallSpacing.md),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = choice == chosen, onClick = null)
                        Text(
                            text = label(choice),
                            style = MaterialTheme.typography.bodyLarge,
                            color = AlertDialogDefaults.textContentColor,
                        )
                    }
                }
            }
            TextButton(
                onClick = onClose,
                modifier = Modifier.align(Alignment.End).padding(top = DewfallSpacing.lg),
            ) {
                Text(text = stringResource(R.string.settings_limit_cancel))
            }
        }
    }
}
