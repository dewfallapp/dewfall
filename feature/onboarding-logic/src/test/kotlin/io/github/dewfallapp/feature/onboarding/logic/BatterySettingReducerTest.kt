package io.github.dewfallapp.feature.onboarding.logic

import io.github.dewfallapp.core.model.BatteryUse
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Every state the step from Settings can be in. */
private val ALL_STATES =
    listOf(
        BatterySettingState(canRunOvernight = null),
        BatterySettingState(canRunOvernight = false),
        BatterySettingState(canRunOvernight = true),
    )

private fun reduce(state: BatterySettingState, intent: BatterySettingIntent) =
    BatterySettingReducer.reduce(state, intent)

class BatterySettingReducerTest {
    @Test
    fun `the step starts before the first read`() {
        assertEquals(null, BatterySettingState().canRunOvernight)
    }

    @Test
    fun `only Unrestricted lets Dewfall run overnight, from every state`() {
        for (state in ALL_STATES) {
            assertEquals(
                true,
                reduce(state, BatterySettingIntent.BatteryRead(BatteryUse.UNRESTRICTED))
                    .state
                    .canRunOvernight,
            )
            assertEquals(
                false,
                reduce(state, BatterySettingIntent.BatteryRead(BatteryUse.OPTIMIZED))
                    .state
                    .canRunOvernight,
            )
            assertEquals(
                false,
                reduce(state, BatterySettingIntent.BatteryRead(BatteryUse.RESTRICTED))
                    .state
                    .canRunOvernight,
            )
        }
    }

    @Test
    fun `Shown changes nothing`() {
        for (state in ALL_STATES) {
            assertEquals(state, reduce(state, BatterySettingIntent.Shown).state)
        }
    }

    @Test
    fun `no intent has an effect`() {
        for (state in ALL_STATES) {
            assertTrue(reduce(state, BatterySettingIntent.Shown).effects.isEmpty())
            assertTrue(
                reduce(state, BatterySettingIntent.BatteryRead(BatteryUse.OPTIMIZED))
                    .effects
                    .isEmpty(),
            )
        }
    }
}
