package io.github.dewfallapp

import android.app.job.JobScheduler
import androidx.compose.ui.semantics.LiveRegionMode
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
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkManager
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import io.github.dewfallapp.core.data.connection.ConnectionState
import io.github.dewfallapp.core.data.download.DownloadFiles
import io.github.dewfallapp.core.data.download.DownloadsRepository
import io.github.dewfallapp.core.database.SubtitleLineEntity
import io.github.dewfallapp.core.database.SubtitlesDao
import io.github.dewfallapp.core.database.SubtitlesState
import io.github.dewfallapp.core.database.VideoSubtitlesEntity
import io.github.dewfallapp.core.database.WatchStateDao
import io.github.dewfallapp.core.model.DownloadStatus
import io.github.dewfallapp.core.playback.PlaybackConnection
import io.github.dewfallapp.fake.FakeNetwork
import io.github.dewfallapp.fake.FakePhoneConnection
import io.github.dewfallapp.fake.StreamLinkCalls
import io.github.dewfallapp.fake.TestVideo
import io.github.dewfallapp.feature.inbox.ui.R as InboxR
import io.github.dewfallapp.feature.subtitlesearch.ui.R as SubtitleSearchR
import javax.inject.Inject
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.withTimeout
import org.junit.Rule
import org.junit.runner.RunWith

/** How long the test waits for a screen to show what it expects. */
private const val SCREEN_TIMEOUT_MS = 10_000L

/** How long the test waits for the player, as in OpenMomentTest. */
private const val PLAYBACK_TIMEOUT_MS = 60_000L

/** How long a download of the test video may take on a cold emulator, as in DownloadTest. */
private const val DOWNLOAD_TIMEOUT_MS = 60_000L

/** The matching line's start, half way into the 30 seconds, and the least position that counts. */
private const val MOMENT_MS = 15_000L
private const val AT_MOMENT_MS = 14_900L

/** The word the test searches, which only [LINES]' fifth line holds. */
private const val WORD = "swings"

/** Nine made-up lines, 3 seconds apart, so the match has more than 3 on each side. */
private val LINES =
    listOf(
        "The door opens.",
        "Nobody is inside yet.",
        "[Footsteps]",
        "Someone lights the first lamp.",
        "The lamp swings slowly across the reading room.",
        "Its shadow follows.",
        "Then the room is still.",
        "A chair is pulled out.",
        "And the reading starts.",
    )

/**
 * The saved subtitles screen of the transcript-search spec: a moment tapped while the phone is
 * offline and the video isn't on it opens the lines around it instead of the player, and plays from
 * its files when they are there. The connection is FakePhoneConnection's, so the emulator's own
 * network doesn't matter, and the YouTube layer is FakeYouTubeModule's. Each test saves [LINES] for
 * [TestVideo] and marks it watched, through the DAOs. No screen shows a link on YouTube's image
 * hosts. See docs/testing.md#emulator-tests.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class OfflineTextTest {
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
    @Inject lateinit var connection: FakePhoneConnection
    @Inject lateinit var linkCalls: StreamLinkCalls
    @Inject lateinit var playback: PlaybackConnection

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private val searchButton = context.getString(InboxR.string.inbox_search)
    private val title = context.getString(SubtitleSearchR.string.subtitle_text_title)
    private val offline = context.getString(SubtitleSearchR.string.subtitle_text_offline)
    private val offlineCard =
        context.getString(SubtitleSearchR.string.subtitle_text_card_offline, "00:15")
    private val networkCard = context.getString(SubtitleSearchR.string.subtitle_text_card, "00:15")
    private val gone = context.getString(SubtitleSearchR.string.subtitle_text_gone_title)

    private val savedAt: Instant = Clock.System.now()

    /** Starts with no download folders, which a debug build used by hand may have left. */
    @BeforeTest
    fun setUp() {
        hilt.inject()
        files.root.deleteRecursively()
    }

    /** So the next test starts the service with its own objects, with no job or files. */
    @AfterTest
    fun cleanUp() {
        compose.stopPlayback(playback)
        context.getSystemService(JobScheduler::class.java).cancelAll()
        WorkManager.getInstance(context).cancelAllWork().result.get()
        files.root.deleteRecursively()
    }

    @Test
    fun offlineAMomentShowsTheLinesAroundItAndGoesBackToTheResults() {
        saveSubtitles()
        goOffline()
        findMoment()

        tapMoment()

        waitForNode(hasText(title))
        waitForNode(hasText(offlineCard))
        assertEquals(1, count(hasText(offline, substring = true) and hasText(title)))
        // The match and 3 lines on each side, in order, each one item that isn't a button.
        val shown = lineNodes()
        assertEquals((1..7).map { spoken(it, matching = it == 4) }, shown.map { it.first })
        assertTrue(shown.none { it.second }, "A line can be tapped")
        assertEquals(0, count(hasContentDescription(playDescription())))
        val card = compose.onNode(hasText(offlineCard)).fetchSemanticsNode()
        assertEquals(
            LiveRegionMode.Polite,
            card.config.getOrNull(SemanticsProperties.LiveRegion),
        )
        assertEquals(0, linkCalls.countFor(TestVideo.id), "The tap asked for stream links")
        assertNull(currentVideo(), "The player holds a video")

        Espresso.pressBack()
        waitForNode(hasSetTextAction() and hasText(WORD))
        waitForNode(hasContentDescription(LINES[4], substring = true))
        assertEquals(0, count(hasText(title)))
    }

    @Test
    fun whenTheNetworkComesBackPlayFromStartsAtTheMoment() {
        saveSubtitles()
        goOffline()
        findMoment()
        tapMoment()
        waitForNode(hasText(offlineCard))

        network.setReachable(true)
        connection.state.value = ConnectionState.CONFIRMED

        waitForNode(hasText(networkCard))
        assertEquals(0, count(hasText(offline)))
        assertEquals(7, lineNodes().size)
        assertNull(currentVideo(), "The video opened by itself")

        compose.onNodeWithContentDescription(playDescription()).performClick()
        assertPlaysFromTheMoment()

        Espresso.pressBack()
        waitForNode(hasText(networkCard))
    }

    @Test
    fun anUnconfirmedNetworkOpensTheLinesWithTheButtonUntilItGoes() {
        saveSubtitles()
        connection.state.value = ConnectionState.UNCONFIRMED
        findMoment()

        tapMoment()

        waitForNode(hasText(networkCard))
        assertEquals(1, count(hasContentDescription(playDescription())))
        assertEquals(0, linkCalls.countFor(TestVideo.id), "The tap asked for stream links")

        connection.state.value = ConnectionState.NONE
        waitForNode(hasText(offlineCard))
        assertEquals(0, count(hasContentDescription(playDescription())))
    }

    @Test
    fun offlineADownloadedMomentPlaysFromItsFiles() {
        runBlocking {
            downloads.download(TestVideo.summary)
            withTimeout(DOWNLOAD_TIMEOUT_MS) {
                downloads.status(TestVideo.id).first { it is DownloadStatus.Downloaded }
            }
        }
        saveSubtitles()
        val links = linkCalls.countFor(TestVideo.id)
        goOffline()
        findMoment()

        tapMoment()

        assertPlaysFromTheMoment()
        assertEquals(links, linkCalls.countFor(TestVideo.id), "The player asked for the links")
        assertEquals(0, count(hasText(title)))
    }

    @Test
    fun subtitlesDeletedWhileTheyShowGoAtOnce() {
        saveSubtitles()
        goOffline()
        findMoment()
        tapMoment()
        waitForNode(hasText(offlineCard))

        runBlocking { subtitles.deleteOlderThan(savedAt + 1.days, maxTries = 6) }

        waitForNode(hasText(gone))
        assertEquals(0, count(hasText(offlineCard)))
        assertEquals(0, count(hasText(TestVideo.TITLE)))
        assertEquals(0, lineNodes().size)
    }

    @Test
    fun aRecreatedActivityKeepsTheLinesAndTheMatch() {
        saveSubtitles()
        goOffline()
        findMoment()
        tapMoment()
        waitForNode(hasText(offlineCard))

        compose.activityRule.scenario.recreate()

        waitForNode(hasText(offlineCard))
        assertEquals(
            (1..7).map { spoken(it, matching = it == 4) },
            lineNodes().map { it.first },
        )
    }

    /** Turns off the phone's connection and the fake YouTube with it. */
    private fun goOffline() {
        connection.state.value = ConnectionState.NONE
        network.setReachable(false)
    }

    /**
     * Saves [LINES] for the test video, 3 seconds apart from 3 seconds on, and marks it watched.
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
                savedAt = savedAt,
            ),
            LINES.mapIndexed { i, text ->
                SubtitleLineEntity(
                    videoId = id,
                    startMs = startMs(i),
                    endMs = startMs(i) + 2_000,
                    text = text,
                )
            },
        )
        watchStates.markWatched(id, savedAt)
    }

    private fun startMs(index: Int): Long = (index + 1) * 3_000L

    /** What a screen reader hears for the line at [index]. */
    private fun spoken(index: Int, matching: Boolean): String {
        val seconds = (startMs(index) / 1_000).toInt()
        val line =
            context.getString(
                SubtitleSearchR.string.subtitle_search_moment,
                spokenSeconds(seconds),
                LINES[index],
            )
        return if (matching) {
            context.getString(SubtitleSearchR.string.subtitle_text_matching_line, line)
        } else {
            line
        }
    }

    private fun spokenSeconds(seconds: Int): String =
        context.resources.getQuantityString(
            SubtitleSearchR.plurals.subtitle_search_spoken_seconds,
            seconds,
            seconds,
        )

    /** What a screen reader hears for the button: "Play from 15 seconds". */
    private fun playDescription(): String =
        context.getString(
            SubtitleSearchR.string.subtitle_text_play_from,
            spokenSeconds((MOMENT_MS / 1_000).toInt()),
        )

    /** Each shown line's description, from the top, and whether it can be tapped. */
    private fun lineNodes(): List<Pair<String, Boolean>> {
        val isLine =
            LINES.map { hasContentDescription(it, substring = true) }.reduce { a, b -> a or b }
        return compose
            .onAllNodes(isLine)
            .fetchSemanticsNodes()
            .sortedBy { it.positionInRoot.y }
            .map { node ->
                val description =
                    node.config.getOrNull(SemanticsProperties.ContentDescription)?.single()
                description.orEmpty() to (SemanticsActions.OnClick in node.config)
            }
    }

    /** Opens Search subtitles from the inbox and searches [WORD] until the moment shows. */
    private fun findMoment() {
        waitForNode(hasContentDescription(searchButton))
        compose.onNodeWithContentDescription(searchButton).performClick()
        compose.chooseSearchSubtitles()
        waitForNode(hasSetTextAction())
        compose.onNode(hasSetTextAction()).performTextInput(WORD)
        compose.onNode(hasSetTextAction()).performImeAction()
        waitForNode(hasContentDescription(LINES[4], substring = true))
    }

    private fun tapMoment() {
        compose.onNode(hasContentDescription(LINES[4], substring = true)).performClick()
    }

    /** Waits until the test video plays, and checks that its first seen position is the moment. */
    private fun assertPlaysFromTheMoment() {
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
        assertTrue((position ?: 0) >= AT_MOMENT_MS, "The video started at $position ms")
    }

    /** The playback ID that the player holds, or null with no item. */
    private fun currentVideo(): String? = compose.runOnUiThread {
        playback.player.value?.currentMediaItem?.mediaId
    }

    private fun count(matcher: SemanticsMatcher): Int =
        compose.onAllNodes(matcher).fetchSemanticsNodes().size

    /** Waits until a node matches [matcher], for up to [SCREEN_TIMEOUT_MS]. */
    private fun waitForNode(matcher: SemanticsMatcher) {
        compose.waitUntil(SCREEN_TIMEOUT_MS) { count(matcher) > 0 }
    }
}
