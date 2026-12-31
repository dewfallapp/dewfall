package io.github.dewfallapp.feature.settings.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import io.github.dewfallapp.core.designsystem.component.MessageSnackbar
import io.github.dewfallapp.core.designsystem.theme.DewfallSpacing
import io.github.dewfallapp.core.designsystem.theme.DewfallTheme
import io.github.dewfallapp.feature.settings.logic.DataMessage
import io.github.dewfallapp.feature.settings.logic.ImportCounts

// Previews of the Settings screen's "Your data" dialog and message, as SettingsPreviews.kt's note
// says.

/** The "Import data?" dialog with [counts], drawn without its window, as the limit's dialog is. */
@Composable
private fun ImportPreview(counts: ImportCounts, dynamicColor: Boolean) {
    DewfallTheme(dynamicColor = dynamicColor) {
        Surface(modifier = Modifier.fillMaxWidth()) {
            ImportDialogContent(
                counts = counts,
                onImport = {},
                onCancel = {},
                modifier = Modifier.padding(DewfallSpacing.lg),
            )
        }
    }
}

@Composable
internal fun ImportDialogPreview() {
    ImportPreview(ImportCounts(channels = 42, videos = 310, kept = 5), dynamicColor = false)
}

/** One of each, so each count shows its singular. */
@Composable
internal fun ImportDialogOnePreview() {
    ImportPreview(ImportCounts(channels = 1, videos = 1, kept = 1), dynamicColor = false)
}

@Composable
internal fun ImportDialogDynamicPreview() {
    ImportPreview(ImportCounts(channels = 42, videos = 310, kept = 5), dynamicColor = true)
}

/** The longest message, in the screen's MessageSnackbar. */
@Composable
private fun MessagePreview(dynamicColor: Boolean) {
    DewfallTheme(dynamicColor = dynamicColor) {
        Surface(modifier = Modifier.fillMaxWidth()) {
            MessageSnackbar(stringResource(DataMessage.NEWER.text))
        }
    }
}

@Composable
internal fun DataMessagePreview() {
    MessagePreview(dynamicColor = false)
}

@Composable
internal fun DataMessageDynamicPreview() {
    MessagePreview(dynamicColor = true)
}
