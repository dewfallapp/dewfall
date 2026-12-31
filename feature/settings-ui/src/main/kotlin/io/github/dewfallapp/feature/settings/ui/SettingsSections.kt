package io.github.dewfallapp.feature.settings.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import io.github.dewfallapp.core.designsystem.R as DesignR
import io.github.dewfallapp.core.designsystem.theme.DewfallSpacing
import io.github.dewfallapp.core.model.StorageLimit
import io.github.dewfallapp.core.ui.fileSizeText
import io.github.dewfallapp.feature.settings.logic.SettingsIntent
import io.github.dewfallapp.feature.settings.logic.SettingsState

/** "Overnight downloads" with its card. */
@Composable
internal fun OvernightSection(state: SettingsState, actions: SettingsActions) {
    Column {
        SectionTitle(R.string.settings_overnight)
        Card {
            WifiRow()
            LimitRow(
                limit = state.limit,
                onClick = { actions.onIntent(SettingsIntent.OpenLimit) },
            )
            OpeningRow(
                title = R.string.settings_battery_title,
                text = R.string.settings_battery_text,
                open = R.string.settings_battery_open,
                onClick = actions.onOpenBatterySetting,
            )
        }
    }
}

/** "About" with its card. */
@Composable
internal fun AboutSection(onOpenLicenses: () -> Unit) {
    Column {
        SectionTitle(R.string.settings_about)
        Card {
            OpeningRow(
                title = R.string.settings_licenses_title,
                text = R.string.settings_licenses_text,
                open = R.string.settings_licenses_open,
                onClick = onOpenLicenses,
            )
        }
    }
}

/** A section's title, a heading for screen readers. */
@Composable
internal fun SectionTitle(title: Int) {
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
internal fun Card(content: @Composable () -> Unit) {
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
 * A row that opens a screen, such as "Battery setting": its [title] and [text], with the chevron at
 * its end. A screen reader reads it as one item that can be activated, with its click label,
 * [open], which says what the chevron shows, so the chevron itself is skipped, as on the Channels
 * screen's rows.
 */
@Composable
private fun OpeningRow(title: Int, text: Int, open: Int, onClick: () -> Unit) {
    val label = stringResource(open)
    SettingRow(
        modifier = Modifier.clickable(role = Role.Button, onClickLabel = label, onClick = onClick),
    ) {
        RowText(title = stringResource(title), text = stringResource(text))
        Icon(
            painter = painterResource(DesignR.drawable.ic_chevron_right),
            contentDescription = label,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}
