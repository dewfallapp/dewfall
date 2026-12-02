package io.github.dewfallapp.feature.onboarding.logic

import io.github.dewfallapp.core.model.BatteryUse
import io.github.dewfallapp.core.mvi.Next
import io.github.dewfallapp.core.mvi.Reducer

/**
 * The reducer of the battery step opened from Settings. Each read of the setting replaces the last,
 * so the step follows the setting both ways. Shown changes nothing here: the ViewModel reads the
 * setting. It has no effects, so its effect type is Nothing.
 */
object BatterySettingReducer : Reducer<BatterySettingState, BatterySettingIntent, Nothing> {
    override fun reduce(
        state: BatterySettingState,
        intent: BatterySettingIntent,
    ): Next<BatterySettingState, Nothing> =
        Next(
            when (intent) {
                BatterySettingIntent.Shown -> state
                is BatterySettingIntent.BatteryRead -> {
                    state.copy(canRunOvernight = intent.use == BatteryUse.UNRESTRICTED)
                }
            },
        )
}
