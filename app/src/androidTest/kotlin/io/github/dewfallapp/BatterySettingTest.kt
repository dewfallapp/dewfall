package io.github.dewfallapp

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.UninstallModules
import io.github.dewfallapp.core.data.battery.BatteryModule
import io.github.dewfallapp.core.data.battery.BatteryUseReader
import io.github.dewfallapp.core.designsystem.theme.DewfallSpacing
import io.github.dewfallapp.core.model.BatteryUse
import io.github.dewfallapp.core.playback.PlaybackConnection
import io.github.dewfallapp.fake.TestVideo
import io.github.dewfallapp.feature.onboarding.ui.R as OnboardingR
import io.github.dewfallapp.feature.player.ui.R as PlayerR
import io.github.dewfallapp.feature.settings.ui.R as SettingsR
import javax.inject.Inject
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Rule
import org.junit.runner.RunWith

/** How long the test waits for a screen to show what it expects. */
private const val SCREEN_TIMEOUT_MS = 10_000L

/** How long the test waits for a video to play, on a cold emulator that draws in software. */
private const val PLAYBACK_TIMEOUT_MS = 60_000L

/** How far, in pixels, an edge may pass another and still count as above it, for rounding. */
private const val TOLERANCE_PX = 1f

/** The height of the mini player's progress line, above its row, as MiniPlayer.kt draws it. */
private val MiniPlayerLine = 2.dp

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
    val compose =
        createAndroidComposeRule<MainActivity>(
            ComposeUiTestConfig(
                effectContext = UnconfinedTestDispatcher(),
                testTimeout = Duration.INFINITE,
            ),
        )

    private val battery = SetBatteryUse(BatteryUse.OPTIMIZED)

    @BindValue @JvmField val batteryReader: BatteryUseReader = battery

    @Inject lateinit var playback: PlaybackConnection

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private val settingsLabel = context.getString(R.string.navigation_settings)
    private val row = context.getString(SettingsR.string.settings_battery_title)
    private val heading = context.getString(OnboardingR.string.onboarding_battery_title)
    private val open = context.getString(OnboardingR.string.onboarding_battery_open)
    private val skip = context.getString(OnboardingR.string.onboarding_battery_skip)
    private val finish = context.getString(OnboardingR.string.onboarding_battery_finish)
    private val done = context.getString(OnboardingR.string.onboarding_battery_done_title)
    private val back = context.getString(OnboardingR.string.onboarding_battery_back)
    private val closePlayer = context.getString(PlayerR.string.mini_player_close)

    @BeforeTest
    fun setUp() {
        hilt.inject()
    }

    /** So the next test starts the service with its own objects. */
    @AfterTest
    fun stop() {
        compose.stopPlayback(playback)
    }

    @Test
    fun theStepFromSettingsKeepsItsButtonAboveTheMiniPlayer() {
        // A video from Search YouTube, through the fake YouTube layer and media, minimized.
        compose.openSearchFromInbox()
        compose.onNode(hasSetTextAction()).performTextInput(TestVideo.LONG_QUERY)
        compose.onNode(hasSetTextAction()).performImeAction()
        waitFor(hasText(TestVideo.OTHER_TITLE))
        compose.onNode(hasText(TestVideo.OTHER_TITLE)).performClick()
        waitFor(hasText(TestVideo.DESCRIPTION))
        compose.waitUntil(PLAYBACK_TIMEOUT_MS) {
            compose.runOnUiThread { playback.player.value?.isPlaying == true }
        }
        Espresso.pressBack()
        waitFor(hasContentDescription(closePlayer))
        // Back from Search YouTube to the inbox, where the navigation bar shows again.
        Espresso.pressBack()

        openStep()
        waitFor(hasText(open))

        // Only the mini player shows the video's title on the step.
        val button = compose.onNode(hasText(open) and hasClickAction()).fetchSemanticsNode()
        val title = compose.onNode(hasText(TestVideo.OTHER_TITLE)).fetchSemanticsNode()
        val close = compose.onNode(hasContentDescription(closePlayer)).fetchSemanticsNode()
        // The row's tallest child starts at the row's top, under the bar's progress line and the
        // row's top padding, which have no node of their own, so the bar's top edge is that far up.
        val rowTop = minOf(title.wholeBounds().top, close.wholeBounds().top)
        val aboveRow = with(compose.density) { (MiniPlayerLine + DewfallSpacing.sm).toPx() }
        val miniPlayerTop = rowTop - aboveRow
        assertTrue(
            button.wholeBounds().bottom <= miniPlayerTop + TOLERANCE_PX,
            "Open battery setting reaches under the mini player",
        )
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

    /** Where the node is in the window, whole, not clipped to its parent. */
    private fun SemanticsNode.wholeBounds(): Rect = Rect(positionInRoot, size.toSize())

    private fun waitFor(matcher: SemanticsMatcher) {
        compose.waitUntil(SCREEN_TIMEOUT_MS) {
            compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
