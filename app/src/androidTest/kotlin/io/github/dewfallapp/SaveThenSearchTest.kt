package io.github.dewfallapp

import android.app.job.JobScheduler
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkManager
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import io.github.dewfallapp.core.data.download.DownloadFiles
import io.github.dewfallapp.core.data.download.DownloadsRepository
import io.github.dewfallapp.core.data.watch.WatchStateRepository
import io.github.dewfallapp.core.database.SubtitlesDao
import io.github.dewfallapp.core.database.SubtitlesState
import io.github.dewfallapp.core.model.DownloadStatus
import io.github.dewfallapp.core.model.SubtitleLine
import io.github.dewfallapp.core.playback.PlaybackConnection
import io.github.dewfallapp.fake.FakeSubtitles
import io.github.dewfallapp.fake.TestVideo
import io.github.dewfallapp.feature.inbox.ui.R as InboxR
import io.github.dewfallapp.feature.player.ui.R as PlayerR
import io.github.dewfallapp.feature.subtitlesearch.ui.R as SubtitleSearchR
import javax.inject.Inject
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.withTimeout
import org.junit.Rule
import org.junit.runner.RunWith

/** How long the test waits for a screen to show what it expects, or for a save to land. */
private const val SCREEN_TIMEOUT_MS = 10_000L

/** How long a download of the test video may take on a cold emulator, as in DownloadTest. */
private const val DOWNLOAD_TIMEOUT_MS = 60_000L

/** How long the test gives a second fetch of saved lines to come, which it must not. */
private const val REFETCH_SETTLE_MS = 3_000L

/** The moment's start: the line's start in the saved subtitles, half way into the 30 seconds. */
private const val MOMENT_MS = 15_000L

/** The least position that counts as the moment, as in OpenMomentTest. */
private const val AT_MOMENT_MS = 14_900L

/** The line at the moment, and a word that only it holds. */
private const val LINE = "The lamp swings slowly across the reading room."
private const val WORD = "swings"

/**
 * Subtitles from their save to the moment they open, with nothing written by the test itself: the
 * app fetches the test video's lines from the fake layer after "Mark as watched" or after its
 * download, saves them, finds a word of them in Search subtitles and plays from its line. Every
 * other test of Search subtitles writes its rows through the DAOs. The YouTube layer is
 * FakeYouTubeModule's, with lines from FakeSubtitles. See docs/testing.md#emulator-tests.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class SaveThenSearchTest {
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

    @Inject lateinit var remoteSubtitles: FakeSubtitles
    @Inject lateinit var subtitles: SubtitlesDao
    @Inject lateinit var watchStates: WatchStateRepository
    @Inject lateinit var downloads: DownloadsRepository
    @Inject lateinit var files: DownloadFiles
    @Inject lateinit var playback: PlaybackConnection

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    /** Starts with no download folders, which a debug build used by hand may have left. */
    @BeforeTest
    fun setUp() {
        hilt.inject()
        files.root.deleteRecursively()
        remoteSubtitles.give(
            TestVideo.id,
            listOf(
                SubtitleLine(2.seconds, 5.seconds, "Good evening, and welcome."),
                SubtitleLine(MOMENT_MS.milliseconds, 18.seconds, LINE),
            ),
        )
    }

    /** So the next test starts with no playback, no job, no work and no files. */
    @AfterTest
    fun cleanUp() {
        compose.stopPlayback(playback)
        context.getSystemService(JobScheduler::class.java).cancelAll()
        WorkManager.getInstance(context).cancelAllWork().result.get()
        files.root.deleteRecursively()
    }

    @Test
    fun aVideoMarkedWatchedIsSavedFoundAndOpensAtItsMoment() {
        playFromSearchYouTube()
        // Plays before the mark, so the pause below can't come before the player is there.
        compose.firstPlayingMs(playback, TestVideo.id)
        val markWatched = context.getString(PlayerR.string.player_mark_watched)
        waitFor(hasText(markWatched))
        compose.onNodeWithText(markWatched).performClick()
        val leftAt = compose.runOnUiThread {
            val player = assertNotNull(playback.player.value, "The player is gone")
            player.pause()
            player.currentPosition
        }
        assertTrue(
            leftAt < AT_MOMENT_MS,
            "The video was left at $leftAt ms, so a resume could pass for the moment",
        )
        waitUntilSaved()
        closePlayerAndGoToInbox()

        compose.searchSubtitlesFromInbox(WORD)
        waitFor(hasContentDescription(LINE, substring = true))
        waitFor(hasText(TestVideo.TITLE))
        compose.tapMoment(LINE)

        val startedAt = compose.firstPlayingMs(playback, TestVideo.id)
        assertTrue(startedAt >= AT_MOMENT_MS, "The video started at $startedAt ms")
    }

    @Test
    fun aDownloadedVideosLinesAreFoundOnceItIsWatched() {
        runBlocking {
            downloads.download(TestVideo.summary)
            withTimeout(DOWNLOAD_TIMEOUT_MS) {
                downloads.status(TestVideo.id).first { it is DownloadStatus.Downloaded }
            }
        }
        waitUntilSaved()

        compose.searchSubtitlesFromInbox(WORD)
        waitFor(hasText(context.getString(SubtitleSearchR.string.subtitle_search_no_results_title)))

        runBlocking { watchStates.markWatched(TestVideo.id) }

        waitFor(hasContentDescription(LINE, substring = true))
        waitFor(hasText(TestVideo.TITLE))
        // Only a timeout means no second fetch came, because the app would launch it in the
        // background.
        assertFailsWith<ComposeTimeoutException>("The mark fetched the saved lines again") {
            compose.waitUntil(REFETCH_SETTLE_MS) { remoteSubtitles.lineCount != 1 }
        }
    }

    /** Waits until the app has saved the test video's subtitles, and checks what it saved. */
    private fun waitUntilSaved() {
        val id = TestVideo.id.value
        compose.waitUntil(SCREEN_TIMEOUT_MS) {
            runBlocking { subtitles.state(id) }?.state == SubtitlesState.SAVED
        }
        val row = assertNotNull(runBlocking { subtitles.state(id) })
        assertEquals(TestVideo.TITLE, row.title)
        assertEquals(TestVideo.channelId.value, row.channelId)
        assertEquals(TestVideo.CHANNEL_NAME, row.channelName)
        val saved = runBlocking { subtitles.lines(id) }
        assertEquals(listOf(2_000L, MOMENT_MS), saved.map { it.startMs })
        assertEquals(LINE, saved.last().text)
    }

    /** Opens the test video from Search YouTube's results, so it plays in the video screen. */
    private fun playFromSearchYouTube() {
        compose.openSearchFromInbox()
        compose.onNode(hasSetTextAction()).performTextInput(TestVideo.QUERY)
        compose.onNode(hasSetTextAction()).performImeAction()
        waitFor(hasText(TestVideo.TITLE))
        compose.onNodeWithText(TestVideo.TITLE).performClick()
    }

    /**
     * Minimizes the video, closes the mini player, and goes back to the inbox, so the moment starts
     * a new playback instead of seeking the old one.
     */
    private fun closePlayerAndGoToInbox() {
        Espresso.pressBack()
        val close = context.getString(PlayerR.string.mini_player_close)
        waitFor(hasContentDescription(close))
        compose.onNodeWithContentDescription(close).performClick()
        compose.waitUntil(SCREEN_TIMEOUT_MS) {
            compose.runOnUiThread { playback.player.value?.currentMediaItem == null }
        }
        waitFor(hasSetTextAction())
        Espresso.pressBack()
        waitFor(hasContentDescription(context.getString(InboxR.string.inbox_search)))
    }

    /** Waits until a node matches [matcher], for up to [SCREEN_TIMEOUT_MS]. */
    private fun waitFor(matcher: SemanticsMatcher) {
        compose.waitUntil(SCREEN_TIMEOUT_MS) {
            compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
