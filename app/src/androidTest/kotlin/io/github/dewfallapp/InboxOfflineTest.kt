package io.github.dewfallapp

import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import io.github.dewfallapp.core.data.connection.ConnectionState
import io.github.dewfallapp.core.data.subscriptions.SubscriptionsRepository
import io.github.dewfallapp.core.data.subscriptions.UploadsChecker
import io.github.dewfallapp.core.playback.PlaybackConnection
import io.github.dewfallapp.core.ui.R as CoreUiR
import io.github.dewfallapp.fake.FakeNetwork
import io.github.dewfallapp.fake.FakePhoneConnection
import io.github.dewfallapp.fake.TestVideo
import io.github.dewfallapp.feature.inbox.ui.R as InboxR
import javax.inject.Inject
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Rule
import org.junit.runner.RunWith

/** How long the test waits for a screen to show what it expects. */
private const val SCREEN_TIMEOUT_MS = 10_000L

/**
 * The inbox while the phone goes offline and online again, as the inbox spec's "The inbox says when
 * the phone is offline" and "An offline row says that it can't stream" say. The connection is
 * FakePhoneConnection's, so the emulator's own network doesn't matter. The inbox shows the test
 * video, which has no download. See docs/testing.md#emulator-tests.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class InboxOfflineTest {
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

    @Inject lateinit var subscriptions: SubscriptionsRepository
    @Inject lateinit var checker: UploadsChecker
    @Inject lateinit var connection: FakePhoneConnection
    @Inject lateinit var network: FakeNetwork
    @Inject lateinit var playback: PlaybackConnection

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private val check = context.getString(InboxR.string.inbox_check)
    private val banner = hasText(context.getString(InboxR.string.inbox_offline))
    private val row = hasText(TestVideo.TITLE)
    private val offlineRow =
        row and hasText(context.getString(CoreUiR.string.core_ui_cant_stream), substring = true)
    private val downloadButton =
        hasContentDescription(context.getString(CoreUiR.string.core_ui_download)) and
            hasAnyAncestor(row)

    /** Subscribes to the test video's channel and checks it, so the inbox shows the test video. */
    @BeforeTest
    fun setUp() {
        hilt.inject()
        runBlocking { subscriptions.subscribe(TestVideo.uploads.channel) }
        checker.start()
        waitForNode(row)
        waitForNode(downloadButton)
    }

    @AfterTest
    fun cleanUp() {
        compose.stopPlayback(playback)
    }

    @Test
    fun goingOfflineAndBackChangesTheBannerAndTheRow() {
        assertEquals(0, count(banner))
        assertEquals(0, count(offlineRow))

        connection.state.value = ConnectionState.NONE
        waitForNode(banner)
        waitForNode(offlineRow)
        assertEquals(0, count(downloadButton))
        // A screen reader reads the banner when it appears, and nothing from the row by itself.
        val region = compose.onNode(isLiveRegion and hasAnyDescendant(banner))
        assertEquals(
            LiveRegionMode.Polite,
            region.fetchSemanticsNode().config.getOrNull(SemanticsProperties.LiveRegion),
        )
        val rowNode = compose.onNode(offlineRow).fetchSemanticsNode()
        assertNull(rowNode.config.getOrNull(SemanticsProperties.LiveRegion))

        connection.state.value = ConnectionState.CONFIRMED
        waitForNode(downloadButton)
        assertEquals(0, count(banner))
        assertEquals(0, count(offlineRow))
    }

    /**
     * A screen reader reads a live region when it appears, so a new banner after each check is what
     * has it read again. The fake YouTube doesn't answer, as on a phone with no network.
     */
    @Test
    fun aCheckWhileOfflinePutsANewBannerInPlace() {
        network.setReachable(false)
        connection.state.value = ConnectionState.NONE
        waitForNode(banner)
        var shown = bannerId()

        repeat(2) {
            compose.onNode(hasContentDescription(check)).performClick()
            compose.waitUntil(SCREEN_TIMEOUT_MS) { count(banner) == 1 && bannerId() != shown }
            shown = bannerId()
        }

        // The app's own state, such as the tick of the check's line, leaves the banner alone.
        compose.waitForIdle()
        assertEquals(shown, bannerId())
    }

    @Test
    fun aNetworkThatAndroidHasNotConfirmedIsNotOffline() {
        connection.state.value = ConnectionState.NONE
        waitForNode(banner)

        connection.state.value = ConnectionState.UNCONFIRMED

        waitForNode(downloadButton)
        assertEquals(0, count(banner))
        assertEquals(0, count(offlineRow))
    }

    @Test
    fun aRowThatCannotStreamStillOpensItsVideo() {
        connection.state.value = ConnectionState.NONE
        waitForNode(offlineRow)

        compose.onNode(offlineRow).performClick()

        // The fake YouTube answers, as when Android is wrong about the connection.
        waitForNode(hasText(TestVideo.DESCRIPTION, substring = true))
        Espresso.pressBack()
        waitForNode(banner)
        waitForNode(offlineRow)
    }

    private val isLiveRegion = SemanticsMatcher.keyIsDefined(SemanticsProperties.LiveRegion)

    private fun bannerId(): Int =
        compose.onNode(isLiveRegion and hasAnyDescendant(banner)).fetchSemanticsNode().id

    private fun count(matcher: SemanticsMatcher): Int =
        compose.onAllNodes(matcher).fetchSemanticsNodes().size

    /** Waits until a node matches [matcher]. */
    private fun waitForNode(matcher: SemanticsMatcher) {
        compose.waitUntil(SCREEN_TIMEOUT_MS) { count(matcher) > 0 }
    }
}
