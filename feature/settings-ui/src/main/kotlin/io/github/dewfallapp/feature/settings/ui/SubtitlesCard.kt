package io.github.dewfallapp.feature.settings.ui

import androidx.compose.foundation.clickable
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import io.github.dewfallapp.core.model.SubtitleRetention
import java.text.NumberFormat
import java.util.Locale

// Internal rather than private, because the inline retentionLabel reads them.

/** The months of "3 months". */
internal const val MONTHS_IN_THREE = 3

/** The months of "6 months". */
internal const val MONTHS_IN_SIX = 6

/** The years of "1 year". */
internal const val YEARS_IN_ONE = 1

/**
 * "Keep subtitles for", its text and the chosen [retention] at its end, or no time before the read.
 * A screen reader reads it as one item that opens the dialog, as the storage limit's row.
 */
@Composable
internal fun SubtitlesRow(retention: SubtitleRetention?, onClick: () -> Unit) {
    SettingRow(modifier = Modifier.clickable(role = Role.Button, onClick = onClick)) {
        RowText(
            title = stringResource(R.string.settings_subtitles_title),
            text = stringResource(R.string.settings_subtitles_text),
        )
        if (retention != null) {
            Text(
                text = retentionText(retention),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * The "Keep subtitles for" dialog, a BasicAlertDialog whose window holds [RetentionDialogContent].
 * "Cancel", the back gesture and a tap outside report [onClose].
 */
// BasicAlertDialog is still marked experimental.
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RetentionDialog(
    chosen: SubtitleRetention,
    onChoose: (SubtitleRetention) -> Unit,
    onClose: () -> Unit,
) {
    BasicAlertDialog(onDismissRequest = onClose) {
        RetentionDialogContent(chosen = chosen, onChoose = onChoose, onClose = onClose)
    }
}

/**
 * The dialog's body: [ChoiceDialogContent] with "Keep subtitles for" and the four choices, the
 * shortest first and "Forever" last, as the storage limit's dialog orders its own.
 */
@Composable
internal fun RetentionDialogContent(
    chosen: SubtitleRetention,
    onChoose: (SubtitleRetention) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ChoiceDialogContent(
        title = stringResource(R.string.settings_subtitles_title),
        choices = SubtitleRetention.entries,
        chosen = chosen,
        label = { retentionText(it) },
        onChoose = onChoose,
        onClose = onClose,
        modifier = modifier,
    )
}

/** How [retention] reads, such as "6 months", in the phone's language and number format. */
@Composable
internal fun retentionText(retention: SubtitleRetention): String {
    val locale = LocalConfiguration.current.locales[0]
    val forever = stringResource(R.string.settings_subtitles_forever)
    return retentionLabel(retention, locale, forever) { id, quantity, number ->
        pluralStringResource(id, quantity, number)
    }
}

/**
 * How [retention] reads: [forever] for Forever, and otherwise the plural resource of its months or
 * years, which [plural] looks up for the count, with the count written in [locale]'s digits, as the
 * storage limit's "10 GB" is. [plural] takes the resource, the quantity that picks its form, and
 * the number to put in it.
 */
internal inline fun retentionLabel(
    retention: SubtitleRetention,
    locale: Locale,
    forever: String,
    plural: (id: Int, quantity: Int, number: String) -> String,
): String {
    val (id, count) =
        when (retention) {
            SubtitleRetention.THREE_MONTHS -> R.plurals.settings_subtitles_months to MONTHS_IN_THREE
            SubtitleRetention.SIX_MONTHS -> R.plurals.settings_subtitles_months to MONTHS_IN_SIX
            SubtitleRetention.ONE_YEAR -> R.plurals.settings_subtitles_years to YEARS_IN_ONE
            SubtitleRetention.FOREVER -> return forever
        }
    return plural(id, count, NumberFormat.getIntegerInstance(locale).format(count))
}
