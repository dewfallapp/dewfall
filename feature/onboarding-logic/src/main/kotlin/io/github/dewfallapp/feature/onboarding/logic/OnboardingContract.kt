package io.github.dewfallapp.feature.onboarding.logic

import io.github.dewfallapp.core.model.BatteryUse
import io.github.dewfallapp.core.mvi.MviIntent
import io.github.dewfallapp.core.mvi.MviState

/** Onboarding's state. See the onboarding spec in openspec/ and docs/architecture.md#onboarding. */
sealed interface OnboardingState : MviState {
    /** Before the first read of whether onboarding ended. Nothing but the surface shows. */
    data object Reading : OnboardingState

    /**
     * The battery step shows. [canRunOvernight] is null until the first read of Dewfall's battery
     * setting, then true when Android neither optimizes nor restricts Dewfall's battery use.
     */
    data class BatteryStep(val canRunOvernight: Boolean?) : OnboardingState

    /** Onboarding ended, on this launch or an earlier one, so the app shows. */
    data object Ended : OnboardingState
}

/**
 * What happens in onboarding. "Open battery setting" changes no state, so it has no intent, like
 * the Takeout import's file picker.
 */
sealed interface OnboardingIntent : MviIntent {
    /** The stored flag said whether onboarding [ended]. */
    data class EndedRead(val ended: Boolean) : OnboardingIntent

    /**
     * The battery step reached the resumed state: it first showed, or the user came back to it,
     * such as from Android's Settings app. The ViewModel reads the battery setting.
     */
    data object StepShown : OnboardingIntent

    /** The battery setting read as [use]. */
    data class BatteryRead(val use: BatteryUse) : OnboardingIntent

    /** The user tapped Finish or "Skip for now", which do the same. */
    data object End : OnboardingIntent
}
