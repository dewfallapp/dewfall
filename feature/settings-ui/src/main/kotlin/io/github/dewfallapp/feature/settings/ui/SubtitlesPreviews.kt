package io.github.dewfallapp.feature.settings.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.dewfallapp.core.designsystem.theme.DewfallSpacing
import io.github.dewfallapp.core.designsystem.theme.DewfallTheme
import io.github.dewfallapp.core.model.SubtitleRetention

// Previews of the Settings screen's Subtitles card and its dialog, as SettingsPreviews.kt's note
// says.

/**
 * The Subtitles card's row alone, with [retention], which the whole screen's previews push below
 * their bottom edge.
 */
@Composable
private fun SubtitlesCardPreview(retention: SubtitleRetention?, dynamicColor: Boolean = false) {
    DewfallTheme(dynamicColor = dynamicColor) {
        Surface(modifier = Modifier.fillMaxWidth()) {
            SubtitlesRow(retention = retention, onClick = {})
        }
    }
}

@Composable
internal fun SubtitlesCardPreview() {
    SubtitlesCardPreview(SubtitleRetention.SIX_MONTHS)
}

@Composable
internal fun SubtitlesCardDynamicPreview() {
    SubtitlesCardPreview(SubtitleRetention.SIX_MONTHS, dynamicColor = true)
}

@Composable
internal fun SubtitlesCardForeverPreview() {
    SubtitlesCardPreview(SubtitleRetention.FOREVER)
}

@Composable
internal fun SubtitlesCardNotReadYetPreview() {
    SubtitlesCardPreview(null)
}

/** The "Keep subtitles for" dialog, drawn without its window, as ChoiceDialogContent says. */
@Composable
private fun RetentionDialogPreview(dynamicColor: Boolean) {
    DewfallTheme(dynamicColor = dynamicColor) {
        Surface(modifier = Modifier.fillMaxWidth()) {
            RetentionDialogContent(
                chosen = SubtitleRetention.ONE_YEAR,
                onChoose = {},
                onClose = {},
                modifier = Modifier.padding(DewfallSpacing.lg),
            )
        }
    }
}

@Composable
internal fun RetentionDialogPreview() {
    RetentionDialogPreview(dynamicColor = false)
}

@Composable
internal fun RetentionDialogDynamicPreview() {
    RetentionDialogPreview(dynamicColor = true)
}
