package io.github.dewfallapp.feature.onboarding.logic

import io.github.dewfallapp.core.model.BatteryUse
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private val STEP_UNREAD = OnboardingState.BatteryStep(canRunOvernight = null)
private val STEP_CANT = OnboardingState.BatteryStep(canRunOvernight = false)
private val STEP_CAN = OnboardingState.BatteryStep(canRunOvernight = true)

/** Every state onboarding can be in. */
private val ALL_STATES =
    listOf(OnboardingState.Reading, STEP_UNREAD, STEP_CANT, STEP_CAN, OnboardingState.Ended)

private fun reduce(state: OnboardingState, intent: OnboardingIntent) =
    OnboardingReducer.reduce(state, intent)

class OnboardingReducerTest {
    @Test
    fun `a flag that says ended shows the app`() {
        assertEquals(
            OnboardingState.Ended,
            reduce(OnboardingState.Reading, OnboardingIntent.EndedRead(ended = true)).state,
        )
    }

    @Test
    fun `a flag that says not ended shows the step before the setting is read`() {
        assertEquals(
            STEP_UNREAD,
            reduce(OnboardingState.Reading, OnboardingIntent.EndedRead(ended = false)).state,
        )
    }

    @Test
    fun `the flag counts only while reading`() {
        for (state in ALL_STATES - OnboardingState.Reading) {
            for (ended in listOf(true, false)) {
                assertEquals(state, reduce(state, OnboardingIntent.EndedRead(ended)).state)
            }
        }
    }

    @Test
    fun `after End, the write's own update keeps the app`() {
        val ended = reduce(STEP_CAN, OnboardingIntent.End).state

        assertEquals(OnboardingState.Ended, ended)
        assertEquals(OnboardingState.Ended, reduce(ended, OnboardingIntent.EndedRead(true)).state)
        assertEquals(OnboardingState.Ended, reduce(ended, OnboardingIntent.EndedRead(false)).state)
    }

    @Test
    fun `showing the step changes nothing`() {
        for (state in ALL_STATES) {
            assertEquals(state, reduce(state, OnboardingIntent.StepShown).state)
        }
    }

    @Test
    fun `only unrestricted lets the step say Dewfall can run overnight`() {
        for (step in listOf(STEP_UNREAD, STEP_CANT, STEP_CAN)) {
            assertEquals(
                STEP_CAN,
                reduce(step, OnboardingIntent.BatteryRead(BatteryUse.UNRESTRICTED)).state,
            )
            assertEquals(
                STEP_CANT,
                reduce(step, OnboardingIntent.BatteryRead(BatteryUse.OPTIMIZED)).state,
            )
            assertEquals(
                STEP_CANT,
                reduce(step, OnboardingIntent.BatteryRead(BatteryUse.RESTRICTED)).state,
            )
        }
    }

    @Test
    fun `the setting counts only on the step`() {
        for (state in listOf(OnboardingState.Reading, OnboardingState.Ended)) {
            for (use in BatteryUse.entries) {
                assertEquals(state, reduce(state, OnboardingIntent.BatteryRead(use)).state)
            }
        }
    }

    @Test
    fun `End on the step ends onboarding, whatever the setting`() {
        for (step in listOf(STEP_UNREAD, STEP_CANT, STEP_CAN)) {
            assertEquals(OnboardingState.Ended, reduce(step, OnboardingIntent.End).state)
        }
    }

    @Test
    fun `End before the step or after it changes nothing`() {
        assertEquals(
            OnboardingState.Reading,
            reduce(OnboardingState.Reading, OnboardingIntent.End).state,
        )
        assertEquals(
            OnboardingState.Ended,
            reduce(OnboardingState.Ended, OnboardingIntent.End).state,
        )
    }

    @Test
    fun `no intent gives an effect`() {
        val intents =
            listOf(
                OnboardingIntent.EndedRead(true),
                OnboardingIntent.EndedRead(false),
                OnboardingIntent.StepShown,
                OnboardingIntent.BatteryRead(BatteryUse.UNRESTRICTED),
                OnboardingIntent.End,
            )
        for (state in ALL_STATES) {
            for (intent in intents) {
                assertTrue(reduce(state, intent).effects.isEmpty())
            }
        }
    }
}
