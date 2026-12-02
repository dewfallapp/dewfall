package io.github.dewfallapp.feature.onboarding.ui

import androidx.compose.runtime.Composable
import io.github.dewfallapp.core.designsystem.theme.DewfallTheme
import io.github.dewfallapp.feature.onboarding.logic.batterySetupFor

// Previews of the battery step on each group of Android versions, by API level. The @PreviewTest
// wrappers in src/screenshotTest carry their @Preview annotations and render them as screenshot
// tests. They use Dewfall's own palette, so the images don't depend on a wallpaper, except the
// dynamic color previews, whose wrappers name a fixed one. See docs/testing.md#screenshot-tests.

private const val ANDROID_10 = 29
private const val ANDROID_12 = 31
private const val ANDROID_13 = 33
private const val ANDROID_14 = 34
private const val ANDROID_17 = 37

@Composable
private fun Preview(sdkInt: Int, canRunOvernight: Boolean?, dynamicColor: Boolean = false) {
    DewfallTheme(dynamicColor = dynamicColor) {
        BatteryStepScreen(
            canRunOvernight = canRunOvernight,
            setup = batterySetupFor(sdkInt),
            onOpenSetting = {},
            mode = StepMode.Onboarding(onEnd = {}),
        )
    }
}

@Composable
internal fun StepsPreview() {
    Preview(ANDROID_17, canRunOvernight = false)
}

@Composable
internal fun StepsDynamicPreview() {
    Preview(ANDROID_17, canRunOvernight = false, dynamicColor = true)
}

@Composable
internal fun StepsAndroid14Preview() {
    Preview(ANDROID_14, canRunOvernight = false)
}

@Composable
internal fun StepsAndroid13Preview() {
    Preview(ANDROID_13, canRunOvernight = false)
}

@Composable
internal fun StepsAndroid12Preview() {
    Preview(ANDROID_12, canRunOvernight = false)
}

@Composable
internal fun StepsAndroid10Preview() {
    Preview(ANDROID_10, canRunOvernight = false)
}

@Composable
internal fun DonePreview() {
    Preview(ANDROID_17, canRunOvernight = true)
}

@Composable
internal fun DoneDynamicPreview() {
    Preview(ANDROID_17, canRunOvernight = true, dynamicColor = true)
}

@Composable
internal fun DoneAndroid10Preview() {
    Preview(ANDROID_10, canRunOvernight = true)
}

@Composable
internal fun NotReadYetPreview() {
    Preview(ANDROID_17, canRunOvernight = null)
}
