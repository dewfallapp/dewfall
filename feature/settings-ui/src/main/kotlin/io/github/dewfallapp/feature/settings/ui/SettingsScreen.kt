package io.github.dewfallapp.feature.settings.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.dewfallapp.core.designsystem.R as DesignR
import io.github.dewfallapp.core.designsystem.theme.DewfallSpacing
import io.github.dewfallapp.core.designsystem.theme.ReadableWidth
import io.github.dewfallapp.core.model.StorageLimit
import io.github.dewfallapp.core.ui.fileSizeText
import io.github.dewfallapp.feature.settings.logic.SettingsIntent
import io.github.dewfallapp.feature.settings.logic.SettingsState

/** The smallest height of a row of the card, as the "Settings" frames have it. */
private val RowHeight = 56.dp

/** The space above and below a row's words, as the frames have it. */
private val RowPadding = 12.dp

/** The smallest height of a choice in the dialog, Material's 48dp touch target and more. */
private val ChoiceHeight = 48.dp

/**
 * The Settings screen, after the design's "Settings" frames: its top bar, then the "Overnight
 * downloads" section with its card, and the storage limit's dialog while [SettingsState.choosing].
 * It is stateless: it shows [state] and reports taps through [onIntent].
 *
 * Its background fills the window behind the system bars. Its content sits in one centered column
 * at most ReadableWidth wide, inside the safe drawing area, so nothing is under the system bars,
 * the display cutout, the mini player or the navigation bar, and it scrolls when it doesn't fit.
 * The scroll position is saved, so it survives process death.
 */
@Composable
internal fun SettingsScreen(
    state: SettingsState,
    onIntent: (SettingsIntent) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier =
                    Modifier.widthIn(max = ReadableWidth)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(bottom = DewfallSpacing.md),
            ) {
                TopBar()
                SectionTitle(R.string.settings_overnight)
                Card {
                    WifiRow()
                    LimitRow(
                        limit = state.limit,
                        onClick = { onIntent(SettingsIntent.OpenLimit) },
                    )
                }
            }
        }
    }
    val limit = state.limit
    if (state.choosing && limit != null) {
        LimitDialog(
            chosen = limit,
            onChoose = { onIntent(SettingsIntent.ChooseLimit(it)) },
            onClose = { onIntent(SettingsIntent.CloseLimit) },
        )
    }
}

/** "Dewfall" and "Settings" under it, with no search button, as the design brief says. */
@Composable
private fun TopBar() {
    Column(
        modifier =
            Modifier.fillMaxWidth()
                .padding(horizontal = DewfallSpacing.margin, vertical = DewfallSpacing.sm)
                .semantics(mergeDescendants = true) {},
    ) {
        Text(
            text = stringResource(R.string.settings_app_name),
            style = MaterialTheme.typography.headlineSmall,
        )
        Text(
            text = stringResource(R.string.settings_title),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** A section's title, a heading for screen readers. */
@Composable
private fun SectionTitle(title: Int) {
    Text(
        text = stringResource(title),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier =
            Modifier.padding(horizontal = DewfallSpacing.margin + DewfallSpacing.sm)
                .padding(top = DewfallSpacing.md, bottom = DewfallSpacing.sm)
                .semantics { heading() },
    )
}

/** A section's card, which holds its rows. */
@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(
        modifier =
            Modifier.padding(horizontal = DewfallSpacing.margin)
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(vertical = DewfallSpacing.xs),
    ) {
        content()
    }
}

/**
 * "Downloads wait for Wi-Fi and charging": information, not a control, so a screen reader reads it
 * as one item with no action.
 */
@Composable
private fun WifiRow() {
    SettingRow(
        modifier = Modifier.semantics(mergeDescendants = true) {},
        glyph = DesignR.drawable.ic_battery_charging_full,
    ) {
        RowText(
            title = stringResource(R.string.settings_wifi_title),
            text = stringResource(R.string.settings_wifi_text),
        )
    }
}

/**
 * "Storage limit", its text and the chosen [limit] at its end, or no limit before the read. A
 * screen reader reads it as one item that opens the dialog.
 */
@Composable
private fun LimitRow(limit: StorageLimit?, onClick: () -> Unit) {
    SettingRow(modifier = Modifier.clickable(role = Role.Button, onClick = onClick)) {
        RowText(
            title = stringResource(R.string.settings_limit_title),
            text = stringResource(R.string.settings_limit_text),
        )
        if (limit != null) {
            Text(
                text = fileSizeText(limit.bytes),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** A row of a card, with an optional [glyph] at its start that sits next to its own words. */
@Composable
private fun SettingRow(
    modifier: Modifier = Modifier,
    @DrawableRes glyph: Int? = null,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = RowHeight)
                .padding(horizontal = DewfallSpacing.md, vertical = RowPadding),
        horizontalArrangement = Arrangement.spacedBy(DewfallSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (glyph != null) {
            Icon(
                painter = painterResource(glyph),
                // The glyph sits next to the row's words, as the design system's Iconography
                // allows.
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        content()
    }
}

/** A row's [title] and its [text] under it, which take the row's free width. */
@Composable
private fun RowScope.RowText(title: String, text: String) {
    Column(modifier = Modifier.weight(1f)) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * The storage limit's dialog: its title, the four choices as a radio group with [chosen] marked,
 * and "Cancel". Choosing one reports it through [onChoose]. "Cancel", the back gesture and a tap
 * outside report [onClose]. The radio group follows Compose's radio button guide: each row is
 * `selectable` with the RadioButton role, and the button itself takes no click.
 */
@Composable
private fun LimitDialog(
    chosen: StorageLimit,
    onChoose: (StorageLimit) -> Unit,
    onClose: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(text = stringResource(R.string.settings_limit_title)) },
        text = {
            Column(modifier = Modifier.selectableGroup()) {
                for (choice in StorageLimit.entries) {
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
                            text = fileSizeText(choice.bytes),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onClose) {
                Text(text = stringResource(R.string.settings_limit_cancel))
            }
        },
    )
}
