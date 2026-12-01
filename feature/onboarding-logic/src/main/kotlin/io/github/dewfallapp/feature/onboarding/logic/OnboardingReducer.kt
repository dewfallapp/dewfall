package io.github.dewfallapp.feature.onboarding.logic

import io.github.dewfallapp.core.model.BatteryUse
import io.github.dewfallapp.core.mvi.Next
import io.github.dewfallapp.core.mvi.Reducer

/**
 * Onboarding's reducer. Only the first read of the stored flag picks between the battery step and
 * the app, so its later updates, such as the write that End makes, never bring the step back. The
 * battery setting counts only on the step, and End only ends it from the step. Onboarding has no
 * effects, so its effect type is Nothing.
 */
object OnboardingReducer : Reducer<OnboardingState, OnboardingIntent, Nothing> {
    override fun reduce(
        state: OnboardingState,
        intent: OnboardingIntent,
    ): Next<OnboardingState, Nothing> =
        Next(
            when (intent) {
                is OnboardingIntent.EndedRead -> {
                    if (state != OnboardingState.Reading) {
                        state
                    } else if (intent.ended) {
                        OnboardingState.Ended
                    } else {
                        OnboardingState.BatteryStep(canRunOvernight = null)
                    }
                }
                OnboardingIntent.StepShown -> state
                is OnboardingIntent.BatteryRead -> {
                    if (state is OnboardingState.BatteryStep) {
                        state.copy(canRunOvernight = intent.use == BatteryUse.UNRESTRICTED)
                    } else {
                        state
                    }
                }
                OnboardingIntent.End -> {
                    if (state is OnboardingState.BatteryStep) OnboardingState.Ended else state
                }
            },
        )
}
