package io.github.dewfallapp.feature.onboarding.ui

import io.github.dewfallapp.core.data.battery.BatteryUseReader
import io.github.dewfallapp.core.model.BatteryUse
import io.github.dewfallapp.feature.onboarding.logic.BatterySettingIntent
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain

/** A battery setting the test sets, which counts its reads. */
private class SetBattery(var use: BatteryUse) : BatteryUseReader {
    var reads = 0

    override fun read(): BatteryUse {
        reads++
        return use
    }
}

/**
 * Tests the work BatterySettingViewModel runs: a read of the battery setting on each Shown, which
 * fills the state both ways. The reducer's own tests cover the state changes.
 */
// setMain, resetMain and UnconfinedTestDispatcher are still marked experimental.
@OptIn(ExperimentalCoroutinesApi::class)
class BatterySettingViewModelTest {
    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `nothing is read before the step shows`() {
        val battery = SetBattery(BatteryUse.OPTIMIZED)
        val viewModel = BatterySettingViewModel(battery)

        assertEquals(0, battery.reads)
        assertNull(viewModel.state.value.canRunOvernight)
    }

    @Test
    fun `each time the step shows, the setting is read again, both ways`() {
        val battery = SetBattery(BatteryUse.OPTIMIZED)
        val viewModel = BatterySettingViewModel(battery)

        viewModel.dispatch(BatterySettingIntent.Shown)
        assertEquals(false, viewModel.state.value.canRunOvernight)

        battery.use = BatteryUse.UNRESTRICTED
        viewModel.dispatch(BatterySettingIntent.Shown)
        assertEquals(true, viewModel.state.value.canRunOvernight)

        battery.use = BatteryUse.RESTRICTED
        viewModel.dispatch(BatterySettingIntent.Shown)
        assertEquals(false, viewModel.state.value.canRunOvernight)
        assertEquals(3, battery.reads)
    }
}
