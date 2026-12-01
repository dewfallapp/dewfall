package io.github.dewfallapp.feature.onboarding.logic

import io.github.dewfallapp.feature.onboarding.logic.BatteryStepText.CHOOSE_DONT_OPTIMIZE
import io.github.dewfallapp.feature.onboarding.logic.BatteryStepText.CHOOSE_UNRESTRICTED
import io.github.dewfallapp.feature.onboarding.logic.BatteryStepText.CHOOSE_UNRESTRICTED_SWITCH_FIRST
import io.github.dewfallapp.feature.onboarding.logic.BatteryStepText.IF_ALLOW_BACKGROUND_USAGE
import io.github.dewfallapp.feature.onboarding.logic.BatteryStepText.TAP_ALLOW_BACKGROUND_USAGE
import io.github.dewfallapp.feature.onboarding.logic.BatteryStepText.TAP_APP_BATTERY_USAGE
import io.github.dewfallapp.feature.onboarding.logic.BatteryStepText.TAP_BATTERY
import io.github.dewfallapp.feature.onboarding.logic.BatteryStepText.TAP_DEWFALL
import io.github.dewfallapp.feature.onboarding.logic.BatteryStepText.TAP_NOT_OPTIMIZED
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private val APP_INFO_FIRST = listOf(BatteryPage.APP_INFO, BatteryPage.OPTIMIZATION_LIST)
private val LIST_FIRST = listOf(BatteryPage.OPTIMIZATION_LIST, BatteryPage.APP_INFO)

private val ANDROID_10_AND_11 =
    BatterySetup(
        listOf(TAP_NOT_OPTIMIZED, TAP_DEWFALL, CHOOSE_DONT_OPTIMIZE),
        LIST_FIRST,
        DoneLine.NOT_OPTIMIZED,
    )
private val ANDROID_12 =
    BatterySetup(
        listOf(TAP_BATTERY, CHOOSE_UNRESTRICTED),
        APP_INFO_FIRST,
        DoneLine.SET_TO_UNRESTRICTED,
    )
private val ANDROID_13 =
    BatterySetup(
        listOf(TAP_APP_BATTERY_USAGE, CHOOSE_UNRESTRICTED),
        APP_INFO_FIRST,
        DoneLine.SET_TO_UNRESTRICTED,
    )
private val ANDROID_14 =
    BatterySetup(
        listOf(TAP_APP_BATTERY_USAGE, IF_ALLOW_BACKGROUND_USAGE, CHOOSE_UNRESTRICTED_SWITCH_FIRST),
        APP_INFO_FIRST,
        DoneLine.SET_TO_UNRESTRICTED,
    )
private val ANDROID_15_AND_LATER =
    BatterySetup(
        listOf(TAP_APP_BATTERY_USAGE, TAP_ALLOW_BACKGROUND_USAGE, CHOOSE_UNRESTRICTED_SWITCH_FIRST),
        APP_INFO_FIRST,
        DoneLine.SET_TO_UNRESTRICTED,
    )

class BatterySetupTest {
    @Test
    fun `Android 10 and 11 use the battery optimization list`() {
        assertEquals(ANDROID_10_AND_11, batterySetupFor(29))
        assertEquals(ANDROID_10_AND_11, batterySetupFor(30))
    }

    @Test
    fun `Android 12 and 12L tap Battery`() {
        assertEquals(ANDROID_12, batterySetupFor(31))
        assertEquals(ANDROID_12, batterySetupFor(32))
    }

    @Test
    fun `Android 13 taps App battery usage, then Unrestricted`() {
        assertEquals(ANDROID_13, batterySetupFor(33))
    }

    @Test
    fun `Android 14 covers both of its pages`() {
        assertEquals(ANDROID_14, batterySetupFor(34))
    }

    @Test
    fun `Android 15 and later go through Allow background usage`() {
        assertEquals(ANDROID_15_AND_LATER, batterySetupFor(35))
        assertEquals(ANDROID_15_AND_LATER, batterySetupFor(36))
        assertEquals(ANDROID_15_AND_LATER, batterySetupFor(37))
    }

    @Test
    fun `the first page that opens is the one opened`() {
        val tried = mutableListOf<BatteryPage>()

        val opened =
            openFirst(APP_INFO_FIRST) { page ->
                tried += page
                true
            }

        assertEquals(BatteryPage.APP_INFO, opened)
        assertEquals(listOf(BatteryPage.APP_INFO), tried)
    }

    @Test
    fun `a page the phone doesn't have falls back to the next`() {
        val tried = mutableListOf<BatteryPage>()

        val opened =
            openFirst(APP_INFO_FIRST) { page ->
                tried += page
                page != BatteryPage.APP_INFO
            }

        assertEquals(BatteryPage.OPTIMIZATION_LIST, opened)
        assertEquals(APP_INFO_FIRST, tried)
    }

    @Test
    fun `no page opens when the phone has neither`() {
        val tried = mutableListOf<BatteryPage>()

        val opened =
            openFirst(LIST_FIRST) { page ->
                tried += page
                false
            }

        assertNull(opened)
        assertEquals(LIST_FIRST, tried)
    }
}
