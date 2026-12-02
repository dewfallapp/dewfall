package io.github.dewfallapp.feature.onboarding.ui

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.dewfallapp.feature.onboarding.logic.BatterySettingIntent
import io.github.dewfallapp.feature.onboarding.logic.batterySetupFor
import io.github.dewfallapp.feature.onboarding.logic.openFirst

/**
 * The battery step opened from Settings' "Battery setting" row: onboarding's step with a back
 * arrow, [onBack], in place of "Skip for now" and Finish. `:app` puts it on the Settings
 * destination's back stack, a second public composable of this module that ADR 0002's note of
 * December 2, 2026 records. See the onboarding spec in openspec/.
 */
@Composable
fun BatterySetting(onBack: () -> Unit, modifier: Modifier = Modifier) {
    BatterySettingRoute(onBack = onBack, modifier = modifier)
}

/**
 * Connects the step to its ViewModel, which lives in its back stack entry, and to Android's
 * Settings app. It reports each resume, so the setting is read again when the user comes back from
 * Settings.
 */
@Composable
internal fun BatterySettingRoute(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: BatterySettingViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val setup = remember { batterySetupFor(Build.VERSION.SDK_INT) }
    LifecycleResumeEffect(Unit) {
        viewModel.dispatch(BatterySettingIntent.Shown)
        onPauseOrDispose {}
    }
    BatteryStepScreen(
        canRunOvernight = state.canRunOvernight,
        setup = setup,
        onOpenSetting = { openFirst(setup.pages) { page -> context.openBatteryPage(page) } },
        mode = StepMode.FromSettings(onBack = onBack),
        modifier = modifier,
    )
}
