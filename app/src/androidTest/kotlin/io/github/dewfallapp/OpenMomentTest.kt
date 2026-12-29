package io.github.dewfallapp

import android.app.job.JobScheduler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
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
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.media3.common.Player
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkManager
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import io.github.dewfallapp.core.data.download.DownloadFiles
import io.github.dewfallapp.core.data.download.DownloadsRepository
import io.github.dewfallapp.core.database.SubtitleLineEntity
import io.github.dewfallapp.core.database.SubtitlesDao
import io.github.dewfallapp.core.database.SubtitlesState
import io.github.dewfallapp.core.database.VideoSubtitlesEntity
import io.github.dewfallapp.core.database.WatchStateDao
import io.github.dewfallapp.core.model.DownloadStatus
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.core.playback.PlaybackConnection
import io.github.dewfallapp.fake.FakeNetwork
import io.github.dewfallapp.fake.StreamLinkCalls
import io.github.dewfallapp.fake.TestVideo
import io.github.dewfallapp.feature.inbox.ui.R as InboxR
import io.github.dewfallapp.feature.player.ui.R as PlayerR
import io.github.dewfallapp.feature.subtitlesearch.ui.R as SubtitleSearchR
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import javax.inject.Inject
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.withTimeout
import org.junit.Rule
import org.junit.runner.RunWith

/** How long the test waits for a screen to show what it expects. */
private const val SCREEN_TIMEOUT_MS = 10_000L

/**
 * How long the test waits for the player: the service's start, the links and the first frames on a
 * cold emulator that draws in software.
 */
private const val PLAYBACK_TIMEOUT_MS = 60_000L

/** How long a playback that already plays may take to reach the moment after the tap. */
private const val SEEK_TIMEOUT_MS = 10_000L

/** How long a pause's save may take to reach the database. */
private const val SAVE_TIMEOUT_MS = 10_000L

/** How long a download of the test video may take on a cold emulator, as in DownloadTest. */
private const val DOWNLOAD_TIMEOUT_MS = 60_000L

/** The moment's start: the line's start in the saved subtitles, half way into the 30 seconds. */
private const val MOMENT_MS = 15_000L

/**
 * The least position that counts as the moment. A tenth of a second under it allows for a seek that
 * lands on the sample just before the line's start.
 */
private const val AT_MOMENT_MS = 14_900L

/**
 * The position saved before aMomentStreamsFromItsTimeAndItsStopReplacesTheSavedPosition opens the
 * moment: past the moment, and under the 27 of 30 seconds that count as watched. A start from the
 * saved position lands here, not at the moment.
 */
private const val SAVED_MS = 25_000L

/**
 * How much further a video plays, as the test's MediaController reports it, before a test pauses it
 * and waits for a stored position. On a slow emulator the player's own position falls behind the
 * controller's, as ResumeTest's PLAYED_MARGIN_MS explains.
 */
private const val PLAYED_MARGIN_MS = 3_000L

/** Where the streamed test pauses: past the moment, and well short of [SAVED_MS]. */
private const val PAUSE_AFTER_MS = MOMENT_MS + PLAYED_MARGIN_MS

/** The least position that the pause in the mini player's test must save. */
private const val PLAYED_MS = 1_000L

/** The line at the moment, and a word of it to search for. */
private const val LINE = "The lamp swings slowly across the reading room."
private const val WORD = "swings"

/**
 * Tapping a moment in Search subtitles opens the video at its time, as the transcript-search and
 * player specs say: streamed, from the files when downloaded, on the playback that the mini player
 * already holds, paused or still loading, and from the moment again after a failed start offline. A
 * screen reader hears a moment as one button, whose action opens it too. Each test saves subtitles
 * for [TestVideo] with a line at [MOMENT_MS] and marks it watched, through the DAOs, so nothing is
 * fetched. The saved subtitles have no thumbnail links, and the test video's details have none, so
 * no screen shows a link on YouTube's image hosts. The YouTube layer is FakeYouTubeModule's. See
 * docs/testing.md#emulator-tests.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class OpenMomentTest {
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
    @Inject lateinit var downloads: DownloadsRepository
    @Inject lateinit var files: DownloadFiles
    @Inject lateinit var network: FakeNetwork
    @Inject lateinit var linkCalls: StreamLinkCalls
    @Inject lateinit var playback: PlaybackConnection

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private val searchButton = context.getString(InboxR.string.inbox_search)

    /** When the setup marked the video watched. */
    private val watchedAt: Instant = Clock.System.now()

    /** Every position stored for the test video while [recordStoredPositions] runs. */
    private val storedPositions = ConcurrentLinkedQueue<Long>()

    private var recorder: Job? = null

    /** Starts with no download folders, which a debug build used by hand may have left. */
    @BeforeTest
    fun setUp() {
        hilt.inject()
        files.root.deleteRecursively()
    }

    /** So the next test starts the service with its own objects, with no job, hold or files. */
    @AfterTest
    fun cleanUp() {
        recorder?.cancel()
        network.linkHold?.countDown()
        compose.stopPlayback(playback)
        context.getSystemService(JobScheduler::class.java).cancelAll()
        WorkManager.getInstance(context).cancelAllWork().result.get()
        files.root.deleteRecursively()
    }

    @Test
    fun aMomentStreamsFromItsTimeAndItsStopReplacesTheSavedPosition() {
        saveSubtitles()
        runBlocking { watchStates.savePosition(TestVideo.id.value, SAVED_MS, watchedAt) }
        openSubtitleSearchAndFind()

        tapMoment()

        assertAtMoment(firstPlayingMs())

        // The stop of a playback opened at a moment saves where it stopped, and the mark stays.
        compose.waitUntil(PLAYBACK_TIMEOUT_MS) { playsPast(PAUSE_AFTER_MS) }
        compose.runOnUiThread { playback.player.value?.pause() }
        compose.waitUntil(SAVE_TIMEOUT_MS) { storedMs() in (MOMENT_MS + 1) until SAVED_MS }
        val stored = runBlocking { watchStates.watchState(TestVideo.id.value).first() }
        assertNotNull(stored)
        assertTrue(stored.positionMs < SAVED_MS, "The stop saved ${stored.positionMs} ms")
        assertEquals(
            watchedAt.toEpochMilliseconds(),
            stored.watchedAt?.toEpochMilliseconds(),
            "The watched mark changed",
        )
    }

    @Test
    fun aMomentIsOneButtonWhoseActionPlaysFromHere() {
        saveSubtitles()
        openSubtitleSearchAndFind()
        val time =
            context.resources.getQuantityString(
                SubtitleSearchR.plurals.subtitle_search_spoken_seconds,
                15,
                15,
            )
        val description =
            context.getString(SubtitleSearchR.string.subtitle_search_moment, time, LINE)
        val playLabel = context.getString(SubtitleSearchR.string.subtitle_search_play_from_here)

        // A screen reader hears the moment as one node: its time in words and its line, a button,
        // and the action "Play from here", which opens the video at the moment.
        val moment = compose.onNode(hasContentDescription(LINE, substring = true))
        val node = moment.fetchSemanticsNode()
        assertEquals(
            listOf(description),
            node.config.getOrNull(SemanticsProperties.ContentDescription),
        )
        assertEquals(Role.Button, node.config.getOrNull(SemanticsProperties.Role))
        assertEquals(playLabel, node.config.getOrNull(SemanticsActions.OnClick)?.label)
        moment.performSemanticsAction(SemanticsActions.OnClick)

        assertAtMoment(firstPlayingMs())
    }

    @Test
    fun aDownloadedMomentPlaysFromItsFiles() {
        download()
        saveSubtitles()
        // The download asked for the links once, before the moment opens.
        val links = linkCalls.countFor(TestVideo.id)
        openSubtitleSearchAndFind()

        tapMoment()

        assertAtMoment(firstPlayingMs())
        assertEquals(links, linkCalls.countFor(TestVideo.id), "The player asked for the links")
    }

    @Test
    fun aMomentOfTheVideoPausedInTheMiniPlayerSeeksTheSamePlayback() {
        saveSubtitles()
        playFromSearchYouTube()
        compose.waitUntil(PLAYBACK_TIMEOUT_MS) { playsPast(PLAYED_MS + PLAYED_MARGIN_MS) }
        compose.runOnUiThread { playback.player.value?.pause() }
        compose.waitUntil(SAVE_TIMEOUT_MS) { storedMs() >= PLAYED_MS }
        val playbackId = currentPlaybackId()
        val links = linkCalls.countFor(TestVideo.id)

        minimizeToInbox()
        openSubtitleSearchAndFind()
        recordStoredPositions()
        val seeks = recordSeeks()
        tapMoment()

        compose.waitUntil(SEEK_TIMEOUT_MS) { playsPast(AT_MOMENT_MS) }
        assertEquals(setOf(MOMENT_MS), compose.runOnUiThread { seeks.toSet() })
        assertEquals(playbackId, currentPlaybackId(), "A new playback replaced the paused one")
        assertEquals(links, linkCalls.countFor(TestVideo.id), "The tap asked for new links")
        assertFalse(MOMENT_MS in storedPositions, "A seek saved the moment while paused")
    }

    @Test
    fun aMomentOfTheVideoStillLoadingInTheMiniPlayerSeeksOnceItLoads() {
        saveSubtitles()
        val hold = CountDownLatch(1)
        network.linkHold = hold
        playFromSearchYouTube()
        minimizeToInbox()
        compose.waitUntil(SCREEN_TIMEOUT_MS) { currentPlaybackId() != null }
        compose.runOnUiThread { playback.player.value?.pause() }
        val playbackId = currentPlaybackId()

        openSubtitleSearchAndFind()
        recordStoredPositions()
        val seeks = recordSeeks()
        tapMoment()
        hold.countDown()

        // The links load only now, so this wait includes the playback's first load.
        compose.waitUntil(PLAYBACK_TIMEOUT_MS) { playsPast(AT_MOMENT_MS) }
        // That wait is long enough to play on to the moment, so only the seek shows the jump.
        assertEquals(setOf(MOMENT_MS), compose.runOnUiThread { seeks.toSet() })
        assertEquals(playbackId, currentPlaybackId(), "A new playback replaced the loading one")
        assertEquals(1, linkCalls.countFor(TestVideo.id), "The tap started a new playback")
        assertFalse(MOMENT_MS in storedPositions, "A seek saved the moment while paused")
    }

    @Test
    fun aMomentThatFailsOfflineStartsFromItsTimeOnTryAgain() {
        saveSubtitles()
        openSubtitleSearchAndFind()

        network.setReachable(false)
        tapMoment()
        val unreachable = compose.activity.getString(PlayerR.string.player_failed_network)
        val tryAgain = compose.activity.getString(PlayerR.string.player_try_again)
        waitForNode(hasText(unreachable))
        assertEquals(1, compose.onAllNodes(hasText(unreachable)).fetchSemanticsNodes().size)
        assertEquals(1, compose.onAllNodes(hasText(tryAgain)).fetchSemanticsNodes().size)

        network.setReachable(true)
        val firstReady = recordFirstReady()
        compose.onNodeWithText(tryAgain).performClick()

        compose.waitUntil(PLAYBACK_TIMEOUT_MS) { compose.runOnUiThread { firstReady() != null } }
        val startedAt = compose.runOnUiThread { firstReady() }
        assertTrue(
            startedAt != null && startedAt >= AT_MOMENT_MS,
            "Try again started at $startedAt ms, not at the moment",
        )
    }

    /**
     * Saves the test video's subtitles, with [LINE] at [MOMENT_MS], and marks it watched at
     * [watchedAt], so Search subtitles finds the line.
     */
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
                savedAt = watchedAt,
            ),
            listOf(
                SubtitleLineEntity(
                    videoId = id,
                    startMs = MOMENT_MS,
                    endMs = MOMENT_MS + 3_000,
                    text = LINE,
                ),
            ),
        )
        watchStates.markWatched(id, watchedAt)
    }

    /** Downloads [TestVideo] and waits until it is Downloaded, as PlayFromFilesTest does. */
    private fun download() = runBlocking {
        downloads.download(TestVideo.summary)
        withTimeout(DOWNLOAD_TIMEOUT_MS) {
            downloads.status(TestVideo.id).first { it is DownloadStatus.Downloaded }
        }
    }

    /** Opens the test video from Search YouTube's results, so it plays in the video screen. */
    private fun playFromSearchYouTube() {
        compose.openSearchFromInbox()
        compose.onNode(hasSetTextAction()).performTextInput(TestVideo.QUERY)
        compose.onNode(hasSetTextAction()).performImeAction()
        waitForNode(hasText(TestVideo.TITLE))
        compose.onNodeWithText(TestVideo.TITLE).performClick()
    }

    /** Minimizes the video screen, then closes Search YouTube, so the inbox shows. */
    private fun minimizeToInbox() {
        Espresso.pressBack()
        waitForNode(hasSetTextAction())
        Espresso.pressBack()
        waitForNode(hasContentDescription(searchButton))
    }

    /** Opens Search subtitles from the inbox and searches [WORD] until the moment shows. */
    private fun openSubtitleSearchAndFind() {
        waitForNode(hasContentDescription(searchButton))
        compose.onNodeWithContentDescription(searchButton).performClick()
        compose.chooseSearchSubtitles()
        waitForNode(hasSetTextAction())
        compose.onNode(hasSetTextAction()).performTextInput(WORD)
        compose.onNode(hasSetTextAction()).performImeAction()
        waitForNode(hasContentDescription(LINE, substring = true))
    }

    private fun tapMoment() {
        compose.onNode(hasContentDescription(LINE, substring = true)).performClick()
    }

    /**
     * Waits until the player plays the test video, and returns its position at that first look, so
     * a start elsewhere can't pass by playing on to the moment. It reads the position in the same
     * main-thread call that sees it play.
     */
    private fun firstPlayingMs(): Long {
        var position: Long? = null
        compose.waitUntil(PLAYBACK_TIMEOUT_MS) {
            compose.runOnUiThread {
                playback.failure.value?.let { fail("Playback failed: $it") }
                val player = playback.player.value
                val videoId = player?.currentMediaItem?.mediaId?.let(playback::videoOf)
                if (player != null && videoId == TestVideo.id && player.isPlaying) {
                    position = player.currentPosition
                }
                position != null
            }
        }
        return assertNotNull(position)
    }

    /**
     * Records the position of the player's first ready state with an item from now on, so a start
     * elsewhere can't pass by playing on to the moment. Call it while the player is connected.
     * Returns a reader of that position, which is null until then. Call the reader on the main
     * thread.
     */
    private fun recordFirstReady(): () -> Long? {
        var firstReadyMs: Long? = null
        compose.runOnUiThread {
            val player = assertNotNull(playback.player.value, "The player is gone")
            player.addListener(
                object : Player.Listener {
                    override fun onPlaybackStateChanged(playbackState: Int) {
                        if (
                            playbackState == Player.STATE_READY &&
                                firstReadyMs == null &&
                                player.currentMediaItem != null
                        ) {
                            firstReadyMs = player.currentPosition
                            player.removeListener(this)
                        }
                    }
                },
            )
        }
        return { firstReadyMs }
    }

    /**
     * Records where each seek of the player goes from now on, so playing on to the moment can't
     * pass for a jump there. The controller reports one seekTo twice, so ScreenPlaybackTest, not
     * this list, checks that there is one. Call it while the player is connected, and read the list
     * on the main thread.
     */
    private fun recordSeeks(): List<Long> {
        val seeks = mutableListOf<Long>()
        compose.runOnUiThread {
            assertNotNull(playback.player.value, "The player is gone")
                .addListener(
                    object : Player.Listener {
                        override fun onPositionDiscontinuity(
                            oldPosition: Player.PositionInfo,
                            newPosition: Player.PositionInfo,
                            reason: Int,
                        ) {
                            if (reason == Player.DISCONTINUITY_REASON_SEEK) {
                                seeks += newPosition.positionMs
                            }
                        }
                    },
                )
        }
        return seeks
    }

    /** Checks that [startedAt] is the moment: not the start, and not the saved position. */
    private fun assertAtMoment(startedAt: Long?) {
        assertTrue(
            startedAt != null && startedAt >= AT_MOMENT_MS && startedAt < SAVED_MS,
            "The video started at $startedAt ms, not at the moment",
        )
    }

    /** Records every position stored for the test video from now on, in [storedPositions]. */
    private fun recordStoredPositions() {
        recorder =
            CoroutineScope(Dispatchers.IO).launch {
                watchStates.watchState(TestVideo.id.value).collect { state ->
                    state?.let { storedPositions.add(it.positionMs) }
                }
            }
    }

    /** The test video's stored position in milliseconds, or 0 when it has none. */
    private fun storedMs(): Long = runBlocking {
        watchStates.watchState(TestVideo.id.value).first()?.positionMs ?: 0L
    }

    /** The player's current playback ID, or null with no item. */
    private fun currentPlaybackId(): String? = compose.runOnUiThread {
        playback.player.value?.currentMediaItem?.mediaId
    }

    /**
     * Whether the player plays the test video past [positionMs]. A failure ends the test at once,
     * instead of after the timeout.
     */
    private fun playsPast(positionMs: Long): Boolean = compose.runOnUiThread {
        playback.failure.value?.let { fail("Playback failed: $it") }
        val player = playback.player.value ?: return@runOnUiThread false
        val videoId: VideoId? = player.currentMediaItem?.mediaId?.let(playback::videoOf)
        videoId == TestVideo.id && player.isPlaying && player.currentPosition >= positionMs
    }

    /** Waits until a node matches [matcher], for up to [SCREEN_TIMEOUT_MS]. */
    private fun waitForNode(matcher: SemanticsMatcher) {
        compose.waitUntil(SCREEN_TIMEOUT_MS) {
            compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
