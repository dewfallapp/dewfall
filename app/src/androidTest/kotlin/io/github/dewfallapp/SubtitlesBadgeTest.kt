package io.github.dewfallapp

import android.app.job.JobScheduler
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasNoClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkManager
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import io.github.dewfallapp.core.database.SubtitleLineEntity
import io.github.dewfallapp.core.database.SubtitlesDao
import io.github.dewfallapp.core.database.SubtitlesState
import io.github.dewfallapp.core.database.VideoSubtitlesEntity
import io.github.dewfallapp.core.playback.PlaybackConnection
import io.github.dewfallapp.core.ui.R as CoreUiR
import io.github.dewfallapp.fake.TestVideo
import io.github.dewfallapp.feature.player.ui.R as PlayerR
import javax.inject.Inject
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Rule
import org.junit.runner.RunWith

/** How long the test waits for a screen to show what it expects. */
private const val SCREEN_TIMEOUT_MS = 10_000L

/**
 * The video screen's "CC" badge of the player spec, which comes and goes with the saved subtitles
 * while the screen is open. The fake YouTube layer gives no subtitles, so the test saves a made-up
 * line itself, through the DAO, into the in-memory database. See docs/testing.md#emulator-tests.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class SubtitlesBadgeTest {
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

    @Inject lateinit var subtitles: SubtitlesDao
    @Inject lateinit var playback: PlaybackConnection

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private val publishLine =
        hasText(
            context.resources.getQuantityString(PlayerR.plurals.player_published_weeks_ago, 3, 3),
        )
    private val badge =
        hasContentDescription(
            context.getString(CoreUiR.string.core_ui_subtitles_badge_description),
        )

    private val savedAt: Instant = Clock.System.now()

    @BeforeTest
    fun setUp() {
        hilt.inject()
    }

    /** So the next test starts with no playback, no job and no work. */
    @AfterTest
    fun cleanUp() {
        compose.stopPlayback(playback)
        context.getSystemService(JobScheduler::class.java).cancelAll()
        WorkManager.getInstance(context).cancelAllWork().result.get()
    }

    @Test
    fun theBadgeComesAndGoesInThePublishLinesOwnItem() {
        openTestVideo()
        waitForNode(publishLine)
        assertEquals(0, count(badge))
        // A screen reader's focus stays on an item for as long as its ID is the same.
        val item = compose.onNode(publishLine).fetchSemanticsNode().id

        saveSubtitles()

        waitForNode(badge)
        assertEquals(1, count(badge))
        compose
            .onNode(badge)
            .assert(publishLine)
            .assert(hasNoClickAction())
            .assert(SemanticsMatcher.keyNotDefined(SemanticsProperties.LiveRegion))
        assertEquals(item, compose.onNode(badge).fetchSemanticsNode().id)

        runBlocking { subtitles.deleteOlderThan(savedAt + 1.days, maxTries = 6) }

        compose.waitUntil(SCREEN_TIMEOUT_MS) { count(badge) == 0 }
        assertEquals(item, compose.onNode(publishLine).fetchSemanticsNode().id)
    }

    /** Opens the test video's screen from Search YouTube. */
    private fun openTestVideo() {
        compose.openSearchFromInbox()
        compose.onNode(hasSetTextAction()).performTextInput(TestVideo.QUERY)
        compose.onNode(hasSetTextAction()).performImeAction()
        waitForNode(hasText(TestVideo.TITLE))
        compose.onNodeWithText(TestVideo.TITLE).performClick()
    }

    /** Saves one made-up line for the test video, as the app does after a watch or a download. */
    private fun saveSubtitles() = runBlocking {
        val id = TestVideo.id.value
        subtitles.want(id)
        subtitles.save(
            VideoSubtitlesEntity(
                videoId = id,
                state = SubtitlesState.SAVED,
                languageTag = "en",
                autoGenerated = false,
                title = TestVideo.TITLE,
                channelName = TestVideo.CHANNEL_NAME,
                durationMs = 30_000,
                savedAt = savedAt,
            ),
            listOf(
                SubtitleLineEntity(
                    videoId = id,
                    startMs = 3_000,
                    endMs = 5_000,
                    text = "The door opens.",
                ),
            ),
        )
    }

    private fun count(matcher: SemanticsMatcher): Int =
        compose.onAllNodes(matcher).fetchSemanticsNodes().size

    /** Waits until a node matches [matcher], for up to [SCREEN_TIMEOUT_MS]. */
    private fun waitForNode(matcher: SemanticsMatcher) {
        compose.waitUntil(SCREEN_TIMEOUT_MS) { count(matcher) > 0 }
    }
}
