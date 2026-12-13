package io.github.dewfallapp

import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import io.github.dewfallapp.core.data.cleanup.CleanupSettingsRepository
import io.github.dewfallapp.core.data.storage.StorageLimitRepository
import io.github.dewfallapp.core.data.subtitles.SubtitleRetentionRepository
import io.github.dewfallapp.core.model.CleanupSettings
import io.github.dewfallapp.core.model.StorageLimit
import io.github.dewfallapp.core.model.SubtitleRetention
import io.github.dewfallapp.core.model.WatchedCleanup
import io.github.dewfallapp.core.ui.R as CoreUiR
import io.github.dewfallapp.feature.downloads.ui.R as DownloadsR
import io.github.dewfallapp.feature.settings.ui.R as SettingsR
import java.text.NumberFormat
import javax.inject.Inject
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Rule
import org.junit.runner.RunWith

/** How long the test waits for a screen to show what it expects. */
private const val SCREEN_TIMEOUT_MS = 10_000L

/**
 * The Settings screen with the real repository and TestSettingsModule's store: the navigation bar's
 * Settings destination, the storage limit's dialog, a choice that the Downloads card then shows,
 * the Cleanup card's choice and switch, which stay after the activity is made again, the "Keep
 * subtitles for" dialog, whose choice stays after the activity is made again too, and the back
 * gesture to the inbox. See docs/testing.md#emulator-tests.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class SettingsTest {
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

    @Inject lateinit var limits: StorageLimitRepository

    @Inject lateinit var cleanup: CleanupSettingsRepository

    @Inject lateinit var retention: SubtitleRetentionRepository

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private val inboxLabel = context.getString(R.string.navigation_inbox)
    private val downloadsLabel = context.getString(R.string.navigation_downloads)
    private val settingsLabel = context.getString(R.string.navigation_settings)
    private val limitTitle = context.getString(SettingsR.string.settings_limit_title)
    private val wifiTitle = context.getString(SettingsR.string.settings_wifi_title)
    private val cancel = context.getString(SettingsR.string.settings_limit_cancel)
    private val storage = context.getString(DownloadsR.string.downloads_storage)
    private val afterAWeek = context.getString(SettingsR.string.settings_cleanup_after_a_week)
    private val nextNight = context.getString(SettingsR.string.settings_cleanup_next_night)
    private val clearUnwatched =
        context.getString(SettingsR.string.settings_cleanup_unwatched_title)
    private val subtitlesTitle = context.getString(SettingsR.string.settings_subtitles_title)
    private val forever = context.getString(SettingsR.string.settings_subtitles_forever)
    private val sixMonths =
        context.resources.getQuantityString(
            SettingsR.plurals.settings_subtitles_months,
            6,
            NumberFormat.getIntegerInstance(context.resources.configuration.locales[0]).format(6),
        )

    @BeforeTest
    fun setUp() {
        hilt.inject()
    }

    @Test
    fun choosingALimitSavesItAndTheDownloadsCardShowsIt() {
        openSettings()
        waitFor(hasText(limitTitle, substring = true) and hasText(gigabytes(10), substring = true))

        compose.onNode(hasText(limitTitle, substring = true) and hasClickAction()).performClick()
        waitFor(hasText(cancel))
        compose.onNode(hasText(gigabytes(20)) and isSelectable()).performClick()

        waitFor(hasText(gigabytes(20), substring = true) and hasClickAction())
        assertEquals(StorageLimit.GB_20, runBlocking { limits.limit.first() })

        bar(downloadsLabel).performClick()
        // The card shows the new limit after the slash, and a screen reader reads it "of" the limit
        // "used" in the card's one description, which replaces the shown words for it, so they are
        // found in the unmerged tree only.
        val spokenLimit =
            context.getString(DownloadsR.string.downloads_storage_spoken, "", gigabytes(20))
        val heading = context.getString(DownloadsR.string.downloads_storage_card, storage, "")
        waitFor(
            hasContentDescription(heading, substring = true) and
                hasContentDescription(spokenLimit, substring = true),
        )
        waitForShown(hasText(storage))
        waitForShown(hasText(" / " + gigabytes(20), substring = true))
    }

    @Test
    fun cancelChangesNothing() {
        openSettings()
        compose.waitUntil(SCREEN_TIMEOUT_MS) {
            compose
                .onAllNodes(hasText(limitTitle, substring = true) and hasClickAction())
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
        compose.onNode(hasText(limitTitle, substring = true) and hasClickAction()).performClick()
        waitFor(hasText(cancel))
        compose.onNode(hasText(gigabytes(10)) and isSelectable()).assertIsSelected()
        // The dialog's body scrolls, so a window too short for it keeps "Cancel" in reach.
        compose.onNode(hasScrollAction() and hasAnyDescendant(hasText(cancel))).assertExists()

        compose.onNode(hasText(cancel)).performClick()

        waitForNo(hasText(cancel))
        assertEquals(StorageLimit.DEFAULT, runBlocking { limits.limit.first() })
    }

    @Test
    fun cleanupChoicesAreSavedAndStayAfterTheActivityIsMadeAgain() {
        openSettings()
        waitFor(hasText(nextNight) and isSelectable() and isSelected())

        compose.onNode(hasText(afterAWeek) and isSelectable()).performScrollTo().performClick()
        compose
            .onNode(hasText(clearUnwatched, substring = true) and isToggleable())
            .performScrollTo()
            .performClick()
        waitFor(hasText(afterAWeek) and isSelectable() and isSelected())
        // The two writes finish in the app-wide scope, maybe after the screen shows them.
        val chosen = CleanupSettings(WatchedCleanup.AFTER_A_WEEK, clearUnwatched = true)
        compose.waitUntil(SCREEN_TIMEOUT_MS) { runBlocking { cleanup.settings.first() } == chosen }
        assertEquals(chosen, runBlocking { cleanup.settings.first() })

        compose.activityRule.scenario.recreate()

        waitFor(hasText(afterAWeek) and isSelectable() and isSelected())
        compose
            .onNode(hasText(clearUnwatched, substring = true) and isToggleable())
            .performScrollTo()
            .assertIsOn()
    }

    @Test
    fun aSubtitleChoiceIsSavedAndStaysAfterTheActivityIsMadeAgain() {
        openSettings()
        val row = hasText(subtitlesTitle, substring = true) and hasClickAction()
        waitFor(row and hasText(forever, substring = true))

        compose.onNode(row).performScrollTo().performClick()
        waitFor(hasText(cancel))
        compose.onNode(hasText(forever) and isSelectable()).assertIsSelected()
        compose.onNode(hasText(sixMonths) and isSelectable()).performClick()

        waitForNo(hasText(cancel))
        waitFor(row and hasText(sixMonths, substring = true))
        // The write finishes in the app-wide scope, maybe after the row shows it.
        compose.waitUntil(SCREEN_TIMEOUT_MS) {
            runBlocking { retention.retention.first() } == SubtitleRetention.SIX_MONTHS
        }
        assertEquals(SubtitleRetention.SIX_MONTHS, runBlocking { retention.retention.first() })

        compose.activityRule.scenario.recreate()

        waitFor(row and hasText(sixMonths, substring = true))
    }

    @Test
    fun theWifiRowIsNoControlAndBackShowsTheInbox() {
        openSettings()
        waitFor(hasText(wifiTitle, substring = true))
        compose
            .onNode(hasText(wifiTitle, substring = true) and hasClickAction())
            .assertDoesNotExist()

        Espresso.pressBack()

        waitFor(hasText(inboxLabel) and isSelectable() and isSelected())
    }

    private fun openSettings() {
        waitFor(hasText(settingsLabel) and isSelectable())
        bar(settingsLabel).performClick()
        bar(settingsLabel).assertIsSelected()
    }

    private fun bar(label: String) = compose.onNode(hasText(label) and isSelectable())

    /** [number] gigabytes, as the screens write it. */
    private fun gigabytes(number: Int): String =
        context.getString(
            CoreUiR.string.core_ui_size_gb,
            NumberFormat.getNumberInstance(context.resources.configuration.locales[0])
                .format(number),
        )

    private fun waitFor(matcher: SemanticsMatcher) {
        compose.waitUntil(SCREEN_TIMEOUT_MS) {
            compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
        }
    }

    /**
     * Waits for [matcher] in the unmerged tree, which still holds the words a description replaces.
     */
    private fun waitForShown(matcher: SemanticsMatcher) {
        compose.waitUntil(SCREEN_TIMEOUT_MS) {
            compose.onAllNodes(matcher, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitForNo(matcher: SemanticsMatcher) {
        compose.waitUntil(SCREEN_TIMEOUT_MS) {
            compose.onAllNodes(matcher).fetchSemanticsNodes().isEmpty()
        }
    }
}
