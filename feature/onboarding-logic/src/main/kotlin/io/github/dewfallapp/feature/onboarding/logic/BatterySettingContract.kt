package io.github.dewfallapp.feature.onboarding.logic

import io.github.dewfallapp.core.model.BatteryUse
import io.github.dewfallapp.core.mvi.MviIntent
import io.github.dewfallapp.core.mvi.MviState

/**
 * The state of the battery step opened from Settings: [canRunOvernight] is null before the first
 * read of Dewfall's battery setting, then true when Android neither optimizes nor restricts it. It
 * never ends anything, unlike onboarding's own step. See the onboarding spec in openspec/.
 */
data class BatterySettingState(val canRunOvernight: Boolean? = null) : MviState

/** What happens on the battery step opened from Settings. */
sealed interface BatterySettingIntent : MviIntent {
    /** The step reached the resumed state, so the ViewModel reads the battery setting. */
    data object Shown : BatterySettingIntent

    /** The battery setting read as [use]. */
    data class BatteryRead(val use: BatteryUse) : BatterySettingIntent
}
