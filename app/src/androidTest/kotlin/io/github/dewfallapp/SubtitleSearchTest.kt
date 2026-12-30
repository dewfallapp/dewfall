package io.github.dewfallapp

import android.os.SystemClock
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import io.github.dewfallapp.core.database.SubtitleLineEntity
import io.github.dewfallapp.core.database.SubtitlesDao
import io.github.dewfallapp.core.database.SubtitlesState
import io.github.dewfallapp.core.database.VideoSubtitlesEntity
import io.github.dewfallapp.core.database.WatchStateDao
import io.github.dewfallapp.fake.CountingSubtitleSearchDao
import io.github.dewfallapp.fake.SearchCalls
import io.github.dewfallapp.feature.inbox.ui.R as InboxR
import io.github.dewfallapp.feature.subtitlesearch.ui.R as SubtitleSearchR
import io.github.dewfallapp.feature.youtubesearch.ui.R as YouTubeSearchR
import javax.inject.Inject
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Rule
import org.junit.runner.RunWith

/** How long the test waits for a screen to show what it expects. */
private const val SCREEN_TIMEOUT_MS = 10_000L

/** Longer than the screen's 300 ms wait after typing, so a search that would run has run. */
private const val AFTER_TYPING_MS = 1_000L

/** A made-up watched video with saved subtitles, which no other test knows. */
private const val VIDEO_ID = "sUbTiTlE0aa"
private const val TITLE = "How reading rooms were lit before electric lamps"
private const val CHANNEL_NAME = "Larkspur Lectures"
private const val LINE = "Pale plaster walls threw the light back down onto the desks."
private const val WORD = "plaster"
private const val NO_MATCH = "lighthouse"

/**
 * Search subtitles, from the inbox's search button through the "Choosing a search" sheet, with a
 * watched video whose subtitles are saved in the emulator tests' own database. The row has no
 * thumbnail links and no channel ID, so no screen shows a link on YouTube's image hosts. It finds a
 * line by a word and goes back to the inbox, hands a search with no result to Search YouTube
 * without sending it, and keeps its text through a recreated activity without searching again. The
 * YouTube layer is FakeYouTubeModule's. See docs/testing.md#emulator-tests.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class SubtitleSearchTest {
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
    @Inject lateinit var watchStates: WatchStateDao
    @Inject lateinit var subtitleSearches: CountingSubtitleSearchDao
    @Inject lateinit var youTubeSearches: SearchCalls

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private val searchButton = context.getString(InboxR.string.inbox_search)
    private val inboxLabel = context.getString(R.string.navigation_inbox)
    private val back = context.getString(SubtitleSearchR.string.subtitle_search_back)
    private val noResults =
        context.getString(SubtitleSearchR.string.subtitle_search_no_results_title)
    private val noMatchInOneVideo =
        context.resources.getQuantityString(
            SubtitleSearchR.plurals.subtitle_search_no_results_body,
            1,
            1,
            NO_MATCH,
        )
    private val youTubeInstead =
        context.getString(SubtitleSearchR.string.subtitle_search_youtube_instead)
    private val youTubeBack = context.getString(YouTubeSearchR.string.youtube_search_back)
    private val youTubeIntro = context.getString(YouTubeSearchR.string.youtube_search_intro_title)
    private val covered =
        context.resources.getQuantityString(SubtitleSearchR.plurals.subtitle_search_covered, 1, 1)

    /**
     * Saves the video's subtitles and marks it watched, through the DAOs, so nothing is fetched.
     */
    @BeforeTest
    fun setUp() {
        hilt.inject()
        runBlocking {
            subtitles.want(VIDEO_ID)
            subtitles.save(
                VideoSubtitlesEntity(
                    videoId = VIDEO_ID,
                    state = SubtitlesState.SAVED,
                    languageTag = "en",
                    autoGenerated = false,
                    title = TITLE,
                    channelName = CHANNEL_NAME,
                    durationMs = 4_440_000,
                    savedAt = Clock.System.now(),
                ),
                listOf(
                    SubtitleLineEntity(
                        videoId = VIDEO_ID,
                        startMs = 1_104_000,
                        endMs = 1_108_000,
                        text = LINE,
                    ),
                ),
            )
            watchStates.markWatched(VIDEO_ID, Clock.System.now())
        }
    }

    @Test
    fun findsALineOfAWatchedVideoAndGoesBackToTheInbox() {
        openSubtitleSearch()
        waitFor(hasText(covered))

        search(WORD)
        waitFor(hasContentDescription(LINE, substring = true))
        waitFor(hasText(TITLE))

        compose.onNodeWithContentDescription(back).performClick()
        waitFor(hasText(inboxLabel) and isSelectable())
    }

    @Test
    fun searchYouTubeInsteadTakesTheTextAndSendsNothing() {
        openSubtitleSearch()
        search(NO_MATCH)
        waitFor(hasText(noResults))
        waitFor(hasText(noMatchInOneVideo))

        compose.onNodeWithText(youTubeInstead).performClick()
        waitFor(hasSetTextAction() and hasText(NO_MATCH))
        // Search YouTube shows its screen as before a search, and the fake layer got no search.
        waitFor(hasText(youTubeIntro))
        SystemClock.sleep(AFTER_TYPING_MS)
        compose.waitForIdle()
        assertEquals(0, youTubeSearches.count, "Search YouTube sent the start text")

        // Back returns to Search subtitles, which still shows its search.
        compose.onNodeWithContentDescription(youTubeBack).performClick()
        waitFor(hasText(noResults))
        waitFor(hasSetTextAction() and hasText(NO_MATCH))
    }

    @Test
    fun aRecreatedActivityKeepsTheTextAndDoesNotSearchAgain() {
        openSubtitleSearch()
        search(WORD)
        waitFor(hasContentDescription(LINE, substring = true))
        SystemClock.sleep(AFTER_TYPING_MS)
        compose.waitForIdle()
        val searches = subtitleSearches.searchCount
        assertTrue(searches > 0, "the search never reached the database")

        // Saves the activity's state and builds it again from that state, as a rotation does.
        compose.activityRule.scenario.recreate()
        waitFor(hasSetTextAction() and hasText(WORD))
        waitFor(hasContentDescription(LINE, substring = true))
        SystemClock.sleep(AFTER_TYPING_MS)
        compose.waitForIdle()
        assertEquals(searches, subtitleSearches.searchCount, "the screen searched again")
    }

    /** Opens Search subtitles from the inbox's search button and the sheet. */
    private fun openSubtitleSearch() {
        waitFor(hasContentDescription(searchButton))
        compose.onNodeWithContentDescription(searchButton).performClick()
        compose.chooseSearchSubtitles()
        waitFor(hasSetTextAction())
    }

    /** Types [text] in the field and presses the keyboard's search key. */
    private fun search(text: String) {
        compose.onNode(hasSetTextAction()).performTextInput(text)
        compose.onNode(hasSetTextAction()).performImeAction()
    }

    /** Waits until a node matches [matcher], for up to [SCREEN_TIMEOUT_MS]. */
    private fun waitFor(matcher: SemanticsMatcher) {
        compose.waitUntil(SCREEN_TIMEOUT_MS) {
            compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
