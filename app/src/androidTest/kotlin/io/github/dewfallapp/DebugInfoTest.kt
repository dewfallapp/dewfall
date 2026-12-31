package io.github.dewfallapp

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyChild
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import io.github.dewfallapp.core.data.debuginfo.ErrorRecorder
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.feature.settings.ui.R as SettingsR
import java.io.IOException
import java.util.Locale
import javax.inject.Inject
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Rule
import org.junit.runner.RunWith

/** How long the test waits for a screen to show what it expects. */
private const val SCREEN_TIMEOUT_MS = 10_000L

private const val COPIED_BEFORE = "copied before"

private const val COPIED_SINCE = "copied since"

private const val LINK = "https://www.youtube.com/watch?v=abcdefghijk"
private const val TITLE = "A private title"
private const val PATH = "/data/user/0/files/abcdefghijk.mp4"

/**
 * "Copy debug info" on the Settings screen, with the real recorder over a folder of the test's own:
 * the dialog shows a logged error and a recorded crash without their messages, "Copy" puts exactly
 * the shown text on the clipboard, and "Cancel" leaves the clipboard alone. The phone's language is
 * set to one with other digits, which the text doesn't use. The test never expects "none", because
 * a run of the app can log a warning of its own. See docs/testing.md#emulator-tests.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class DebugInfoTest {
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

    @Inject lateinit var logger: Logger

    @Inject lateinit var recorder: ErrorRecorder

    private val error = IllegalStateException("$LINK $TITLE", IOException("$PATH $TITLE"))

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private val settingsLabel = context.getString(R.string.navigation_settings)
    private val title = context.getString(SettingsR.string.settings_debug_title)
    private val intro = context.getString(SettingsR.string.settings_debug_intro)
    private val copy = context.getString(SettingsR.string.settings_debug_copy)
    private val cancel = context.getString(SettingsR.string.settings_debug_cancel)
    private val copied = context.getString(SettingsR.string.settings_debug_copied)

    private val locale = Locale.getDefault()

    @BeforeTest
    fun setUp() {
        hilt.inject()
        Locale.setDefault(Locale.forLanguageTag("ar-EG"))
        logger.withTag("Test").error("Debug info test", error = error)
        recorder.recordCrash(error)
        onClipboard { setPrimaryClip(ClipData.newPlainText(null, COPIED_BEFORE)) }
    }

    @AfterTest
    fun tearDown() {
        Locale.setDefault(locale)
    }

    @Test
    fun copyPutsTheShownTextOnTheClipboard() {
        openDialog()
        val shown = shownText()
        val api = Build.VERSION.SDK_INT
        assertTrue("Android version: ${Build.VERSION.RELEASE} (API $api)" in shown.lines())
        val exception = "java.lang.IllegalStateException"
        assertTrue("just now\nDewfall.Test: Debug info test\n$exception" in shown)
        assertTrue("Last crash: just now\nDewfall: App crashed\n$exception" in shown)
        assertEquals(2, shown.lines().count { it == "Caused by: java.io.IOException" })
        for (private in listOf(LINK, "abcdefghijk", TITLE, PATH)) {
            assertTrue(private !in shown)
        }

        compose.onNode(hasText(copy) and hasClickAction()).performClick()

        waitForNo(hasText(intro))
        compose.waitUntil(SCREEN_TIMEOUT_MS) { clipboardText() != COPIED_BEFORE }
        assertEquals(shown, clipboardText())
        if (api < Build.VERSION_CODES.TIRAMISU) {
            waitFor(hasText(copied))
        } else {
            compose.waitForIdle()
            compose.onNode(hasText(copied)).assertDoesNotExist()
        }
    }

    /** Below Android 13 the screen stops while the app's message shows, which starts it again. */
    @Test
    fun comingBackCopiesNothingAgain() {
        openDialog()
        compose.onNode(hasText(copy) and hasClickAction()).performClick()
        waitForNo(hasText(intro))
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) waitFor(hasText(copied))
        onClipboard { setPrimaryClip(ClipData.newPlainText(null, COPIED_SINCE)) }

        compose.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) waitFor(hasText(copied))
        compose.waitForIdle()
        assertEquals(COPIED_SINCE, clipboardText())
    }

    @Test
    fun cancelCopiesNothing() {
        openDialog()

        compose.onNode(hasText(cancel) and hasClickAction()).performClick()

        waitForNo(hasText(intro))
        assertEquals(COPIED_BEFORE, clipboardText())
    }

    private fun openDialog() {
        waitFor(hasText(settingsLabel) and isSelectable())
        compose.onNode(hasText(settingsLabel) and isSelectable()).performClick()
        compose.onNode(hasText(settingsLabel) and isSelectable()).assertIsSelected()
        val row = hasText(title) and hasClickAction()
        waitFor(row)
        compose.onNode(row).performScrollTo().performClick()
        waitFor(hasText(intro))
    }

    /** What the dialog shows under its title and its introduction, as the copied text joins it. */
    private fun shownText(): String {
        val body = compose.onNode(hasScrollAction() and hasAnyChild(hasText(intro)))
        val texts =
            body.fetchSemanticsNode().children.map { part ->
                part.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString("") {
                    it.text
                }
            }
        assertEquals(listOf(title, intro), texts.take(2))
        return texts.drop(2).joinToString("\n\n")
    }

    private fun clipboardText(): String? {
        var text: String? = null
        onClipboard { text = primaryClip?.getItemAt(0)?.text?.toString() }
        return text
    }

    private fun onClipboard(action: ClipboardManager.() -> Unit) {
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            context.getSystemService(ClipboardManager::class.java).action()
        }
    }

    private fun waitFor(matcher: SemanticsMatcher) {
        compose.waitUntil(SCREEN_TIMEOUT_MS) {
            compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitForNo(matcher: SemanticsMatcher) {
        compose.waitUntil(SCREEN_TIMEOUT_MS) {
            compose.onAllNodes(matcher).fetchSemanticsNodes().isEmpty()
        }
    }
}
