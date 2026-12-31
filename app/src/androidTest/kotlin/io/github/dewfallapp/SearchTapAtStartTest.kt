package io.github.dewfallapp

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.room3.immediateTransaction
import androidx.room3.useWriterConnection
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import io.github.dewfallapp.core.data.subscriptions.SubscriptionsRepository
import io.github.dewfallapp.core.data.subscriptions.UploadsChecker
import io.github.dewfallapp.core.database.DewfallDatabase
import io.github.dewfallapp.core.model.UploadsCheck
import io.github.dewfallapp.core.ui.R as CoreUiR
import io.github.dewfallapp.fake.FakeNetwork
import io.github.dewfallapp.fake.TestVideo
import io.github.dewfallapp.feature.inbox.ui.R as InboxR
import java.util.concurrent.CountDownLatch
import javax.inject.Inject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Rule
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith

/** How long the test waits for a screen to show what it expects. */
private const val SCREEN_TIMEOUT_MS = 10_000L

/**
 * Taps the place where the inbox's search button shows before "Check for new videos" comes, once it
 * came (#363). It comes when the inbox's first read ends, just before the finger lands or while it
 * is down, while the app checks by itself, or when the user subscribes to a first channel. Each
 * time the search button has to be where it was, the "Choosing a search" sheet has to open, and a
 * tap may start no check for new videos. The first read is held with a write transaction, because
 * the in-memory database has one connection. See docs/testing.md#emulator-tests.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class SearchTapAtStartTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)

    /** Ends the held read once it completes. */
    private val answer = CompletableDeferred<Unit>()

    /** Subscribes to the test channel and holds the database, before the activity starts. */
    @get:Rule(order = 1)
    val heldRead =
        object : ExternalResource() {
            override fun before() {
                hilt.inject()
                // A check that started leaves its failure in the checker's state.
                network.youTubeReachable = false
                runBlocking { subscriptions.subscribe(TestVideo.uploads.channel) }
                val held = CompletableDeferred<Unit>()
                CoroutineScope(Dispatchers.IO).launch {
                    database.useWriterConnection { connection ->
                        connection.immediateTransaction {
                            held.complete(Unit)
                            answer.await()
                        }
                    }
                }
                runBlocking { held.await() }
            }

            override fun after() {
                answer.complete(Unit)
            }
        }

    /** An UnconfinedTestDispatcher, for the reason SearchThenPlayTest's rule gives. */
    // UnconfinedTestDispatcher is still marked experimental.
    @OptIn(ExperimentalCoroutinesApi::class)
    @get:Rule(order = 2)
    val compose =
        createAndroidComposeRule<MainActivity>(
            ComposeUiTestConfig(
                effectContext = UnconfinedTestDispatcher(),
                testTimeout = Duration.INFINITE,
            ),
        )

    @Inject lateinit var subscriptions: SubscriptionsRepository

    @Inject lateinit var database: DewfallDatabase

    @Inject lateinit var checker: UploadsChecker

    @Inject lateinit var network: FakeNetwork

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private val search = hasContentDescription(context.getString(InboxR.string.inbox_search))
    private val check = hasContentDescription(context.getString(InboxR.string.inbox_check))

    @Test
    fun aTapJustAfterTheReadEndsOpensTheSheet() {
        val place = placeOfSearch()

        endTheRead()
        compose.onRoot().performTouchInput { click(place.center) }

        assertOnlyTheSheetOpened()
        assertEquals(place, placeOf(search), "The search button moved")
    }

    @Test
    fun aTapDuringWhichTheReadEndsOpensTheSheet() {
        val place = placeOfSearch()

        compose.onRoot().performTouchInput { down(place.center) }
        endTheRead()
        // A finger moves a little before it lifts, and a press ends when a move is off its button.
        compose.onRoot().performTouchInput {
            move()
            up()
        }

        assertOnlyTheSheetOpened()
        assertEquals(place, placeOf(search), "The search button moved")
    }

    @Test
    fun aTapJustAfterSubscribingToAFirstChannelOpensTheSheet() {
        endTheRead()
        runBlocking { subscriptions.unsubscribe(TestVideo.channelId) }
        waitFor(hasText(context.getString(InboxR.string.inbox_no_channels_title)))
        val place = placeOfSearch()

        runBlocking { subscriptions.subscribe(TestVideo.uploads.channel) }
        waitFor(check)
        compose.onRoot().performTouchInput { click(place.center) }

        assertOnlyTheSheetOpened()
        assertEquals(place, placeOf(search), "The search button moved")
    }

    /**
     * At a large font, the title wraps while a check runs, which could move the button down. In the
     * app, only its own check can run this early. [UploadsChecker.start] stands in for it, because
     * the top bar shows both the same.
     */
    @Test
    fun aTapWhileTheAppChecksByItselfOpensTheSheet() {
        val hold = CountDownLatch(1)
        network.uploadsHold = hold
        try {
            // It runs from here on, and waits for the held read first.
            checker.start()
            waitFor(hasText(context.getString(InboxR.string.inbox_checking)))
            val place = placeOfSearch()

            endTheRead()
            compose.onRoot().performTouchInput { click(place.center) }

            waitFor(hasText(context.getString(CoreUiR.string.core_ui_search_youtube_line)))
            assertEquals(UploadsCheck(running = true), checker.state.value, "The check ended")
            assertEquals(place, placeOf(search), "The search button moved")
        } finally {
            hold.countDown()
        }
    }

    /** The search button's place while "Check for new videos" doesn't show. */
    private fun placeOfSearch(): Rect {
        waitFor(search)
        compose.onNode(check).assertDoesNotExist()
        return placeOf(search)
    }

    private fun placeOf(matcher: SemanticsMatcher): Rect =
        compose.onNode(matcher).fetchSemanticsNode().boundsInRoot

    /** Lets the read go on, and waits for what it brings, "Check for new videos". */
    private fun endTheRead() {
        answer.complete(Unit)
        waitFor(check)
    }

    private fun assertOnlyTheSheetOpened() {
        compose.waitForIdle()
        assertEquals(UploadsCheck(), checker.state.value, "A check for new videos started")
        waitFor(hasText(context.getString(CoreUiR.string.core_ui_search_youtube_line)))
    }

    /** Waits until a node matches [matcher], for up to [SCREEN_TIMEOUT_MS]. */
    private fun waitFor(matcher: SemanticsMatcher) {
        compose.waitUntil(SCREEN_TIMEOUT_MS) {
            compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
