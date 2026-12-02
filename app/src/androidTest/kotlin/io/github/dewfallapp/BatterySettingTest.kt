package io.github.dewfallapp

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.UninstallModules
import io.github.dewfallapp.core.data.battery.BatteryModule
import io.github.dewfallapp.core.data.battery.BatteryUseReader
import io.github.dewfallapp.core.model.BatteryUse
import io.github.dewfallapp.feature.onboarding.ui.R as OnboardingR
import io.github.dewfallapp.feature.settings.ui.R as SettingsR
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Rule
import org.junit.runner.RunWith

/** How long the test waits for a screen to show what it expects. */
private const val SCREEN_TIMEOUT_MS = 10_000L

/** A battery setting the test sets, so the test doesn't depend on the emulator's own. */
private class SetBatteryUse(@Volatile var use: BatteryUse) : BatteryUseReader {
    override fun read(): BatteryUse = use
}

/**
 * The battery step opened from Settings' "Battery setting" row: its back arrow in place of "Skip
 * for now" and Finish, no navigation bar, and the way back to Settings. BatteryModule is replaced
 * with a fixed setting, as OnboardingTest does, and onboarding has ended through
 * TestSettingsModule. See docs/testing.md#emulator-tests.
 */
@HiltAndroidTest
@UninstallModules(BatteryModule::class)
@RunWith(AndroidJUnit4::class)
class BatterySettingTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)

    /** An UnconfinedTestDispatcher, for the reason SearchThenPlayTest's rule gives. */
    // UnconfinedTestDispatcher is still marked experimental.
    @OptIn(ExperimentalCoroutinesApi::class)
    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>(UnconfinedTestDispatcher())

    private val battery = SetBatteryUse(BatteryUse.OPTIMIZED)

    @BindValue @JvmField val batteryReader: BatteryUseReader = battery

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private val settingsLabel = context.getString(R.string.navigation_settings)
    private val row = context.getString(SettingsR.string.settings_battery_title)
    private val heading = context.getString(OnboardingR.string.onboarding_battery_title)
    private val open = context.getString(OnboardingR.string.onboarding_battery_open)
    private val skip = context.getString(OnboardingR.string.onboarding_battery_skip)
    private val finish = context.getString(OnboardingR.string.onboarding_battery_finish)
    private val done = context.getString(OnboardingR.string.onboarding_battery_done_title)
    private val back = context.getString(OnboardingR.string.onboarding_battery_back)

    @BeforeTest
    fun setUp() {
        hilt.inject()
    }

    @Test
    fun theRowOpensTheStepWithABackArrowAndBackReturnsToSettings() {
        openStep()

        waitFor(hasText(open))
        compose.onNode(hasText(skip)).assertDoesNotExist()
        compose.onNode(hasText(settingsLabel) and isSelectable()).assertDoesNotExist()

        compose.onNodeWithContentDescription(back).performClick()

        waitFor(hasText(row, substring = true) and hasClickAction())
        compose.onNode(hasText(settingsLabel) and isSelectable()).assertIsSelected()
    }

    @Test
    fun onceDewfallCanRunOvernightTheStepShowsNoButton() {
        battery.use = BatteryUse.UNRESTRICTED
        openStep()

        waitFor(hasText(done))
        compose.onNode(hasText(finish)).assertDoesNotExist()
        compose.onNode(hasText(open)).assertDoesNotExist()
    }

    private fun openStep() {
        waitFor(hasText(settingsLabel) and isSelectable())
        compose.onNode(hasText(settingsLabel) and isSelectable()).performClick()
        waitFor(hasText(row, substring = true) and hasClickAction())
        compose.onNode(hasText(row, substring = true) and hasClickAction()).performClick()
        waitFor(hasText(heading))
    }

    private fun waitFor(matcher: SemanticsMatcher) {
        compose.waitUntil(SCREEN_TIMEOUT_MS) {
            compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
