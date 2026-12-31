package io.github.dewfallapp

import android.app.Activity
import android.app.Instrumentation.ActivityResult
import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.Intents.intended
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.espresso.intent.matcher.IntentMatchers.hasData
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import io.github.dewfallapp.feature.licenses.ui.R as LicensesR
import io.github.dewfallapp.feature.settings.ui.R as SettingsR
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.time.Duration
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Rule
import org.junit.runner.RunWith

/** How long the test waits for a screen to show what it expects. */
private const val SCREEN_TIMEOUT_MS = 10_000L

private const val RHINO = "Rhino"

/** The source of the version whose notices the app ships. */
private const val RHINO_SOURCE = "https://github.com/mozilla/rhino/tree/Rhino1_8_1_Release"

/**
 * The open-source licenses, from Settings through the list to Rhino's text and back, with the files
 * that the app really ships. A tap on a link starts Android's view action with its address, which
 * Espresso-Intents answers, so no browser opens and nothing is loaded, and without an app for it
 * the message shows. See docs/testing.md#emulator-tests.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class LicensesTest {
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

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private val settingsLabel = context.getString(R.string.navigation_settings)
    private val row = context.getString(SettingsR.string.settings_licenses_title)
    private val source = context.getString(LicensesR.string.licenses_source)
    private val noApp = context.getString(LicensesR.string.licenses_no_app)
    private val back = context.getString(LicensesR.string.licenses_back)

    @BeforeTest
    fun setUp() {
        hilt.inject()
        Intents.init()
    }

    @AfterTest
    fun tearDown() {
        Intents.release()
    }

    @Test
    fun rhinoShowsItsNoticesAndBackReturnsToTheList() {
        openRhino()
        for (text in
            listOf("Lucent Technologies", "V8 project authors", "Mozilla Public License")) {
            compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text, true))
        }

        compose.onNode(hasContentDescription(back)).performClick()
        waitFor(hasText(RHINO) and hasClickAction())

        compose.onNode(hasContentDescription(back)).performClick()
        waitFor(hasText(settingsLabel) and isSelectable())
    }

    @Test
    fun aTapOnTheSourceOpensItsAddressOutsideDewfall() {
        intending(hasAction(Intent.ACTION_VIEW))
            .respondWith(ActivityResult(Activity.RESULT_CANCELED, null))
        openRhino()

        compose.onNode(hasText(source) and hasClickAction()).performClick()

        compose.waitForIdle()
        intended(hasData(RHINO_SOURCE))
        compose.onNode(hasText(noApp)).assertDoesNotExist()
    }

    @Test
    fun withoutAnAppForALinkTheMessageShows() {
        intending(hasAction(Intent.ACTION_VIEW)).respondWithFunction {
            throw ActivityNotFoundException()
        }
        openRhino()

        compose.onNode(hasText(source) and hasClickAction()).performClick()

        waitFor(hasText(noApp))
        waitFor(hasText(RHINO_SOURCE, substring = true))
    }

    private fun openRhino() {
        waitFor(hasText(settingsLabel) and isSelectable())
        compose.onNode(hasText(settingsLabel) and isSelectable()).performClick()
        waitFor(hasText(row) and hasClickAction())
        compose.onNode(hasText(row) and hasClickAction()).performScrollTo().performClick()
        waitFor(hasText("Dewfall") and hasClickAction())
        val rhino = hasText(RHINO) and hasClickAction()
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(rhino)
        compose.onNode(rhino).performClick()
        waitFor(hasText(source) and hasClickAction())
    }

    private fun waitFor(matcher: SemanticsMatcher) {
        compose.waitUntil(SCREEN_TIMEOUT_MS) {
            compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
