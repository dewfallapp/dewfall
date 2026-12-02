package io.github.dewfallapp.feature.onboarding.ui

import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.dewfallapp.core.data.battery.BatteryUseReader
import io.github.dewfallapp.core.mvi.MviViewModel
import io.github.dewfallapp.feature.onboarding.logic.BatterySettingIntent
import io.github.dewfallapp.feature.onboarding.logic.BatterySettingReducer
import io.github.dewfallapp.feature.onboarding.logic.BatterySettingState
import javax.inject.Inject

/**
 * Runs the battery step opened from Settings: a read of Dewfall's battery setting each time the
 * step shows, as OnboardingViewModel's StepShown does. It never ends or restarts onboarding. It
 * takes no dispatcher: the reader makes two short calls into the system, once per resume.
 */
@HiltViewModel
internal class BatterySettingViewModel @Inject constructor(private val battery: BatteryUseReader) :
    MviViewModel<BatterySettingState, BatterySettingIntent, Nothing>(
        BatterySettingState(),
        BatterySettingReducer,
    ) {
    override fun runSideEffects(intent: BatterySettingIntent) {
        if (intent == BatterySettingIntent.Shown) {
            dispatch(BatterySettingIntent.BatteryRead(battery.read()))
        }
    }
}
