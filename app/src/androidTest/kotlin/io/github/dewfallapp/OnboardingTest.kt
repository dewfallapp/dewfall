package io.github.dewfallapp

import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.UninstallModules
import io.github.dewfallapp.core.data.battery.BatteryModule
import io.github.dewfallapp.core.data.battery.BatteryUseReader
import io.github.dewfallapp.core.data.settings.SettingsStore
import io.github.dewfallapp.core.model.BatteryUse
import io.github.dewfallapp.fake.OnboardingEndedKey
import io.github.dewfallapp.feature.onboarding.ui.R as OnboardingR
import javax.inject.Inject
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith

/** How long the test waits for a screen to show what it expects. */
private const val SCREEN_TIMEOUT_MS = 10_000L

/** A battery setting that each test sets before it starts MainActivity. */
private class FixedBatteryUse(@Volatile var use: BatteryUse) : BatteryUseReader {
    override fun read(): BatteryUse = use
}

/**
 * Onboarding on a launch before it ended. With the battery setting optimized, the battery step
 * shows its steps with no navigation bar, "Skip for now" shows the inbox, the store then says it
 * ended, and a recreated activity still shows the inbox. With it unrestricted, the step shows
 * "Dewfall can run overnight", and Finish shows the inbox. TestSettingsModule gives every test a
 * store where onboarding ended, so these tests write false to their own store before they start
 * MainActivity themselves. That write also proves that TestSettingsModule's key is the app's: with
 * another key, every other test would start on the battery step. BatteryModule is replaced with a
 * fixed setting, so the tests don't depend on the emulator's own. See
 * docs/testing.md#emulator-tests.
 */
@HiltAndroidTest
@UninstallModules(BatteryModule::class)
@RunWith(AndroidJUnit4::class)
class OnboardingTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)

    // An empty rule, so the test starts MainActivity only after its setup.
    @get:Rule(order = 1) val compose = createEmptyComposeRule()

    private val battery = FixedBatteryUse(BatteryUse.OPTIMIZED)

    @BindValue @JvmField val batteryReader: BatteryUseReader = battery

    @Inject @SettingsStore lateinit var store: DataStore<Preferences>

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    /** The navigation bar's Inbox item, not the inbox's own "Inbox" under "Dewfall". */
    private val inboxItem = hasText(context.getString(R.string.navigation_inbox)) and isSelectable()

    @BeforeTest
    fun setUp() {
        hilt.inject()
        runBlocking { store.edit { it[OnboardingEndedKey] = false } }
    }

    @Test
    fun skippingTheBatteryStepShowsTheInboxForGood() {
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            val title = context.getString(OnboardingR.string.onboarding_battery_title)
            waitFor(hasText(title))
            // The steps show once the setting is read, with the buttons under them.
            waitFor(hasText(context.getString(OnboardingR.string.onboarding_battery_skip)))
            assertEquals(0, compose.onAllNodes(inboxItem).fetchSemanticsNodes().size)

            compose
                .onNodeWithText(context.getString(OnboardingR.string.onboarding_battery_skip))
                .performClick()

            waitFor(inboxItem)
            assertEquals(0, compose.onAllNodes(hasText(title)).fetchSemanticsNodes().size)
            compose.waitUntil(SCREEN_TIMEOUT_MS) {
                runBlocking { store.data.first()[OnboardingEndedKey] == true }
            }

            scenario.recreate()

            waitFor(inboxItem)
            assertEquals(0, compose.onAllNodes(hasText(title)).fetchSemanticsNodes().size)
        }
    }

    @Test
    fun finishingWhenDewfallCanRunOvernightShowsTheInbox() {
        battery.use = BatteryUse.UNRESTRICTED
        ActivityScenario.launch(MainActivity::class.java).use {
            val title = context.getString(OnboardingR.string.onboarding_battery_title)
            waitFor(hasText(context.getString(OnboardingR.string.onboarding_battery_done_title)))
            assertEquals(
                0,
                compose
                    .onAllNodes(
                        hasText(context.getString(OnboardingR.string.onboarding_battery_skip)),
                    )
                    .fetchSemanticsNodes()
                    .size,
            )

            compose
                .onNodeWithText(context.getString(OnboardingR.string.onboarding_battery_finish))
                .performClick()

            waitFor(inboxItem)
            assertEquals(0, compose.onAllNodes(hasText(title)).fetchSemanticsNodes().size)
            compose.waitUntil(SCREEN_TIMEOUT_MS) {
                runBlocking { store.data.first()[OnboardingEndedKey] == true }
            }
        }
    }

    private fun waitFor(matcher: SemanticsMatcher) {
        compose.waitUntil(SCREEN_TIMEOUT_MS) {
            compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
