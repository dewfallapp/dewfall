package io.github.dewfallapp.feature.onboarding.ui

import androidx.compose.runtime.Composable
import io.github.dewfallapp.core.designsystem.theme.DewfallTheme
import io.github.dewfallapp.feature.onboarding.logic.batterySetupFor

// Previews of the battery step opened from Settings, with its back arrow, as BatteryStepPreviews.kt
// says of onboarding's own step. The @PreviewTest wrappers in src/screenshotTest render them.

private const val ANDROID_17 = 37

@Composable
private fun Preview(canRunOvernight: Boolean, dynamicColor: Boolean = false) {
    DewfallTheme(dynamicColor = dynamicColor) {
        BatteryStepScreen(
            canRunOvernight = canRunOvernight,
            setup = batterySetupFor(ANDROID_17),
            onOpenSetting = {},
            mode = StepMode.FromSettings(onBack = {}),
        )
    }
}

@Composable
internal fun FromSettingsStepsPreview() {
    Preview(canRunOvernight = false)
}

@Composable
internal fun FromSettingsStepsDynamicPreview() {
    Preview(canRunOvernight = false, dynamicColor = true)
}

@Composable
internal fun FromSettingsDonePreview() {
    Preview(canRunOvernight = true)
}

@Composable
internal fun FromSettingsDoneDynamicPreview() {
    Preview(canRunOvernight = true, dynamicColor = true)
}
