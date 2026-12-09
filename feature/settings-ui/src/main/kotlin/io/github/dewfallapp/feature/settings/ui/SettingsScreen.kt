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
import androidx.compose.material3.AlertDialogDefaults
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.dewfallapp.core.designsystem.R as DesignR
import io.github.dewfallapp.core.designsystem.theme.DewfallOpacity
import io.github.dewfallapp.core.designsystem.theme.DewfallSpacing
import io.github.dewfallapp.core.designsystem.theme.ReadableWidth
import io.github.dewfallapp.core.model.StorageLimit
import io.github.dewfallapp.core.ui.fileSizeText
import io.github.dewfallapp.feature.settings.logic.SettingsIntent
import io.github.dewfallapp.feature.settings.logic.SettingsState

/** The smallest height of a row of the card, as the "Settings" frames have it. */
private val RowHeight = 56.dp

/** The space above and below a row's words, as the frames have it. */
internal val RowPadding = 12.dp

/** The space around the dialog's body, as Material's AlertDialog has it. */
internal val DialogPadding = 24.dp

/** The smallest height of a choice in the dialog, Material's 48dp touch target and more. */
internal val ChoiceHeight = 48.dp

/**
 * What the Settings screen reports besides its intents: [onOpenBatterySetting] opens the battery
 * step, and [onExport] and [onImport] open Android's file picker. None changes state.
 */
internal class SettingsActions(
    val onIntent: (SettingsIntent) -> Unit,
    val onOpenBatterySetting: () -> Unit,
    val onExport: () -> Unit,
    val onImport: () -> Unit,
)

/**
 * The Settings screen, after the design's "Settings" frames: its top bar, then the "Overnight
 * downloads" section with its card, then the "Cleanup" section with its card, then the "Your data"
 * section with its card, the storage limit's dialog while [SettingsState.choosing], and the "Import
 * data?" dialog while [SettingsState.confirm] holds a read file's counts. It is stateless: it shows
 * [state], shows its messages in [snackbarHostState], and reports taps through [actions].
 *
 * Its background fills the window behind the system bars. Its content sits in one centered column
 * at most ReadableWidth wide, inside the safe drawing area, so nothing is under the system bars,
 * the display cutout, the mini player or the navigation bar, and it scrolls when it doesn't fit.
 * The scroll position is saved, so it survives process death.
 */
@Composable
internal fun SettingsScreen(
    state: SettingsState,
    snackbarHostState: SnackbarHostState,
    actions: SettingsActions,
    modifier: Modifier = Modifier,
) {
    val onIntent = actions.onIntent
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
                    BatteryRow(onClick = actions.onOpenBatterySetting)
                }
                SectionTitle(R.string.settings_cleanup)
                Card {
                    CleanupCard(cleanup = state.cleanup, onIntent = onIntent)
                }
                SectionTitle(R.string.settings_data)
                Card {
                    DataCard(
                        busy = state.dataBusy,
                        onExport = actions.onExport,
                        onImport = actions.onImport,
                    )
                }
            }
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.align(Alignment.BottomCenter).widthIn(max = ReadableWidth),
                snackbar = { MessageSnackbar(it.visuals.message) },
            )
        }
    }
    SettingsDialogs(state = state, onIntent = onIntent)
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

/**
 * "Battery setting" and its text, with the chevron at its end, which opens the battery step. A
 * screen reader reads it as one item that can be activated, with its click label, "Open battery
 * setting", which says what the chevron shows, so the chevron itself is skipped, as on the Channels
 * screen's rows.
 */
@Composable
private fun BatteryRow(onClick: () -> Unit) {
    val open = stringResource(R.string.settings_battery_open)
    SettingRow(
        modifier = Modifier.clickable(role = Role.Button, onClickLabel = open, onClick = onClick),
    ) {
        RowText(
            title = stringResource(R.string.settings_battery_title),
            text = stringResource(R.string.settings_battery_text),
        )
        Icon(
            painter = painterResource(DesignR.drawable.ic_chevron_right),
            contentDescription = open,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

/** A row of a card, with an optional [glyph] at its start that sits next to its own words. */
@Composable
internal fun SettingRow(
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

/**
 * A row's [title] and its [text] under it, which take the row's free width. Unless [enabled], both
 * are `on-surface` at the design system's disabled-content opacity.
 */
@Composable
internal fun RowScope.RowText(title: String, text: String, enabled: Boolean = true) {
    val disabled = MaterialTheme.colorScheme.onSurface.copy(alpha = DewfallOpacity.DISABLED_CONTENT)
    Column(modifier = Modifier.weight(1f)) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else disabled,
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else disabled,
        )
    }
}

/**
 * The storage limit's dialog, a BasicAlertDialog whose window holds [LimitDialogContent]. "Cancel",
 * the back gesture and a tap outside report [onClose].
 */
// BasicAlertDialog is still marked experimental.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LimitDialog(
    chosen: StorageLimit,
    onChoose: (StorageLimit) -> Unit,
    onClose: () -> Unit,
) {
    BasicAlertDialog(onDismissRequest = onClose) {
        LimitDialogContent(chosen = chosen, onChoose = onChoose, onClose = onClose)
    }
}

/**
 * The dialog's body, as Material's AlertDialog lays it out: its title, the four choices as a radio
 * group with [chosen] marked, and "Cancel", on the dialog's container. Choosing one reports it
 * through [onChoose], and "Cancel" reports [onClose]. The radio group follows Compose's radio
 * button guide: each row is `selectable` with the RadioButton role, and the button itself takes no
 * click. The previews draw it without the dialog's window, whose scrim renders differently on the
 * Mac and on the workflow's Linux.
 */
@Composable
internal fun LimitDialogContent(
    chosen: StorageLimit,
    onChoose: (StorageLimit) -> Unit,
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
                text = stringResource(R.string.settings_limit_title),
                style = MaterialTheme.typography.headlineSmall,
                color = AlertDialogDefaults.titleContentColor,
                modifier = Modifier.padding(bottom = DewfallSpacing.md),
            )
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
