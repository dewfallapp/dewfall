package io.github.dewfallapp.feature.onboarding.ui

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.dewfallapp.core.data.battery.BatteryUseReader
import io.github.dewfallapp.core.data.onboarding.OnboardingRepository
import io.github.dewfallapp.core.mvi.MviViewModel
import io.github.dewfallapp.feature.onboarding.logic.OnboardingIntent
import io.github.dewfallapp.feature.onboarding.logic.OnboardingReducer
import io.github.dewfallapp.feature.onboarding.logic.OnboardingState
import javax.inject.Inject
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** The key in the SavedStateHandle that says onboarding ended on this task's earlier process. */
internal const val ENDED_KEY = "onboarding_ended"

/**
 * Runs onboarding's work: the first read of whether it ended, a read of the battery setting each
 * time the step shows, and the write when it ends. It lives in the activity's ViewModelStore, so it
 * survives rotation. Once onboarding ended it keeps that in its SavedStateHandle, so a process that
 * Android ended starts in Ended, and the app's saved screens come back in the first frame. See
 * docs/architecture.md#onboarding.
 *
 * It takes no dispatcher: the repository's calls are main-safe, and the battery reader makes two
 * short calls into the system, once per resume.
 */
@HiltViewModel
internal class OnboardingViewModel
@Inject
constructor(
    private val repository: OnboardingRepository,
    private val battery: BatteryUseReader,
    private val savedState: SavedStateHandle,
) :
    MviViewModel<OnboardingState, OnboardingIntent, Nothing>(
        if (savedState.get<Boolean>(ENDED_KEY) == true) {
            OnboardingState.Ended
        } else {
            OnboardingState.Reading
        },
        OnboardingReducer,
    ) {

    /** Whether this ViewModel wrote that onboarding ended. Only the main thread touches it. */
    private var endWritten = false

    init {
        if (state.value == OnboardingState.Reading) {
            viewModelScope.launch {
                dispatch(OnboardingIntent.EndedRead(repository.ended.first()))
            }
        }
    }

    override fun runSideEffects(intent: OnboardingIntent) {
        if (state.value == OnboardingState.Ended) savedState[ENDED_KEY] = true
        when (intent) {
            is OnboardingIntent.EndedRead -> Unit
            OnboardingIntent.StepShown -> {
                if (state.value is OnboardingState.BatteryStep) {
                    dispatch(OnboardingIntent.BatteryRead(battery.read()))
                }
            }
            is OnboardingIntent.BatteryRead -> Unit
            OnboardingIntent.End -> {
                // End counts only on the step, so a second tap, or one before the step shows,
                // writes nothing.
                if (state.value == OnboardingState.Ended && !endWritten) {
                    endWritten = true
                    viewModelScope.launch { repository.end() }
                }
            }
        }
    }
}
