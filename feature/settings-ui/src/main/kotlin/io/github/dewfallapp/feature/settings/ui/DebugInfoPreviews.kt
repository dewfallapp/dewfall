package io.github.dewfallapp.feature.settings.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import io.github.dewfallapp.core.designsystem.theme.DewfallSpacing
import io.github.dewfallapp.core.designsystem.theme.DewfallTheme
import io.github.dewfallapp.core.model.DebugInfo
import io.github.dewfallapp.core.model.RecordedError
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

// Previews of the Settings screen's "Copy debug info" dialog, as SettingsPreviews.kt's note says.

private val NothingRecorded =
    DebugInfo(
        appVersion = "1.0.0",
        androidVersion = "16",
        apiLevel = 36,
        phoneModel = "Google Pixel 9",
        crash = null,
        errors = emptyList(),
    )

private const val CRASH =
    "App crashed\njava.lang.IllegalStateException\n" +
        "  at io.github.dewfallapp.feature.settings.ui.Example.run(Example.kt:12)"

/** A build with no version name, a crash, and a failed download after the call that broke. */
private val Recorded =
    NothingRecorded.copy(
        appVersion = null,
        crash = RecordedError(5.minutes, "Dewfall", CRASH),
        errors =
            listOf(
                RecordedError(3.hours, "Dewfall.Downloads", "Download failed reason=YOUTUBE"),
                RecordedError(3.hours, "Dewfall.YouTube", "YouTube call failed error=BROKEN"),
            ),
    )

/** A crash with more frames than any window shows. */
private val LongCrash =
    Recorded.copy(
        crash =
            RecordedError(
                5.minutes,
                "Dewfall",
                CRASH + "\n  at io.github.dewfallapp.Example.run(Example.kt:34)".repeat(30),
            ),
    )

/** The dialog with [info], drawn without its window, as the limit's dialog is. */
@Composable
private fun DebugInfoPreview(info: DebugInfo, dynamicColor: Boolean = false) {
    DewfallTheme(dynamicColor = dynamicColor) {
        Surface(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(DewfallSpacing.lg)) {
                DebugInfoDialogContent(info = info, onCopy = {}, onCancel = {})
            }
        }
    }
}

@Composable
internal fun DebugInfoNothingPreview() {
    DebugInfoPreview(NothingRecorded)
}

@Composable
internal fun DebugInfoRecordedPreview() {
    DebugInfoPreview(Recorded)
}

@Composable
internal fun DebugInfoRecordedDynamicPreview() {
    DebugInfoPreview(Recorded, dynamicColor = true)
}

/** In a short window, where the text scrolls and both buttons still show. */
@Composable
internal fun DebugInfoLongCrashPreview() {
    DebugInfoPreview(LongCrash)
}
