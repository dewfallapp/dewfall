package io.github.dewfallapp.feature.settings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.dewfallapp.core.designsystem.theme.DewfallSpacing
import io.github.dewfallapp.core.model.CleanupSettings
import io.github.dewfallapp.core.model.WatchedCleanup
import io.github.dewfallapp.feature.settings.logic.SettingsIntent

/** The space above and below a choice of the Cleanup card, as the frames have it. */
private val ChoicePadding = 8.dp

/** The words of each choice of "Delete watched videos", in the card's order. */
private val WatchedCleanup.label: Int
    get() =
        when (this) {
            WatchedCleanup.NEXT_NIGHT -> R.string.settings_cleanup_next_night
            WatchedCleanup.RIGHT_AWAY -> R.string.settings_cleanup_right_away
            WatchedCleanup.AFTER_A_WEEK -> R.string.settings_cleanup_after_a_week
            WatchedCleanup.NEVER -> R.string.settings_cleanup_never
        }

/**
 * The Cleanup card's rows: "Delete watched videos", a heading for screen readers, its four choices
 * as a radio group, and the switch row. Until [cleanup] is read, no choice is marked, the switch is
 * off, and none of them can be tapped. The radio group follows Compose's radio button guide, as the
 * storage limit's dialog does, and the switch row is one toggleable item, with the Switch itself
 * taking no tap, so a screen reader reads each row as one item.
 */
@Composable
internal fun CleanupCard(
    cleanup: CleanupSettings?,
    onIntent: (SettingsIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        val read = cleanup != null
        Text(
            text = stringResource(R.string.settings_cleanup_watched),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            modifier =
                Modifier.padding(horizontal = DewfallSpacing.md)
                    .padding(top = RowPadding, bottom = DewfallSpacing.xs)
                    .semantics { heading() },
        )
        Column(modifier = Modifier.selectableGroup()) {
            for (choice in WatchedCleanup.entries) {
                val selected = cleanup?.watched == choice
                Row(
                    modifier =
                        Modifier.fillMaxWidth()
                            .heightIn(min = ChoiceHeight)
                            .selectable(
                                selected = selected,
                                enabled = read,
                                role = Role.RadioButton,
                                onClick = { onIntent(SettingsIntent.ChooseWatched(choice)) },
                            )
                            .padding(horizontal = DewfallSpacing.md, vertical = ChoicePadding),
                    horizontalArrangement = Arrangement.spacedBy(DewfallSpacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = selected, onClick = null, enabled = read)
                    Text(
                        text = stringResource(choice.label),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
        val on = cleanup?.clearUnwatched == true
        SettingRow(
            modifier =
                Modifier.toggleable(
                    value = on,
                    enabled = read,
                    role = Role.Switch,
                    onValueChange = { onIntent(SettingsIntent.SetClearUnwatched(it)) },
                ),
        ) {
            RowText(
                title = stringResource(R.string.settings_cleanup_unwatched_title),
                text = stringResource(R.string.settings_cleanup_unwatched_text),
            )
            Switch(checked = on, onCheckedChange = null, enabled = read)
        }
    }
}
