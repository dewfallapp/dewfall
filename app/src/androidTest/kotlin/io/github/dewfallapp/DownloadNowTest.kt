package io.github.dewfallapp

import android.app.job.JobScheduler
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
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
import dagger.hilt.android.testing.BindValue
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import dagger.hilt.android.testing.UninstallModules
import io.github.dewfallapp.core.data.download.DownloadFiles
import io.github.dewfallapp.core.data.download.DownloadScheduler
import io.github.dewfallapp.core.data.subscriptions.SubscriptionsRepository
import io.github.dewfallapp.core.data.subscriptions.UploadsChecker
import io.github.dewfallapp.core.database.DownloadDao
import io.github.dewfallapp.core.database.DownloadEntity
import io.github.dewfallapp.core.database.DownloadState
import io.github.dewfallapp.core.download.DownloadSchedulerModule
import io.github.dewfallapp.core.playback.PlaybackConnection
import io.github.dewfallapp.core.ui.R as CoreUiR
import io.github.dewfallapp.fake.HeldScheduler
import io.github.dewfallapp.fake.TestVideo
import javax.inject.Inject
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Rule
import org.junit.runner.RunWith

/** How long the test waits for a screen to show what it expects. */
private const val SCREEN_TIMEOUT_MS = 10_000L

/**
 * "Download now" on a download that the app queued by itself and that still waits, in the inbox and
 * on the video screen's chip, as the background-sync spec's "A download of the app's that the user
 * touches becomes the user's" says. HeldScheduler replaces DownloadSchedulerModule's scheduler and
 * starts no run, as in WaitingChipTest, so nothing claims the row, and the test reads it as the tap
 * left it: still WAITING, now the user's. It writes the app's row straight into the database,
 * because the app queues rows only after its own check, which no test runs. See
 * docs/testing.md#emulator-tests.
 */
@HiltAndroidTest
@UninstallModules(DownloadSchedulerModule::class)
@RunWith(AndroidJUnit4::class)
class DownloadNowTest {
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

    private val held = HeldScheduler()

    /** Hilt binds the field's declared type, so it is DownloadScheduler, not HeldScheduler. */
    @BindValue @JvmField val scheduler: DownloadScheduler = held

    @Inject lateinit var subscriptions: SubscriptionsRepository

    @Inject lateinit var checker: UploadsChecker

    @Inject lateinit var files: DownloadFiles

    @Inject lateinit var playback: PlaybackConnection

    @Inject lateinit var downloadDao: DownloadDao

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private val downloadNow = context.getString(CoreUiR.string.core_ui_download_now)

    private val waiting = context.getString(CoreUiR.string.core_ui_download_waiting)

    /**
     * Starts with no download folders, which a debug build used by hand may have left, and with no
     * job or work, so a job that an earlier test left can't claim this test's row.
     */
    @BeforeTest
    fun setUp() {
        hilt.inject()
        cancelRuns()
        files.root.deleteRecursively()
    }

    /** So the next test starts with no playback, no job and no files. */
    @AfterTest
    fun cleanUp() {
        compose.stopPlayback(playback)
        cancelRuns()
        files.root.deleteRecursively()
    }

    @Test
    fun theInboxsDownloadNowMakesTheAppsWaitingDownloadTheUsers() {
        queueTestVideo(byApp = true)
        showTestVideoInTheInbox()
        val button = hasContentDescription(downloadNow) and hasAnyAncestor(hasText(TestVideo.TITLE))
        waitForNode(button)
        // The row's words stay true, and the button is a node of its own.
        compose.onNode(hasText(TestVideo.TITLE)).assert(hasText(waiting, substring = true))
        val before = held.starts

        compose.onNode(button).assert(hasClickAction()).performClick()

        compose.waitUntil(SCREEN_TIMEOUT_MS) { rowOfTestVideo()?.byApp == false }
        assertEquals(DownloadState.WAITING, rowOfTestVideo()?.state)
        compose.waitUntil(SCREEN_TIMEOUT_MS) { held.starts > before }
        // Now the user's, its row offers nothing more.
        compose.waitUntil(SCREEN_TIMEOUT_MS) {
            compose.onAllNodes(button).fetchSemanticsNodes().isEmpty()
        }
    }

    @Test
    fun theInboxOffersNothingForTheUsersWaitingDownload() {
        queueTestVideo(byApp = false)
        showTestVideoInTheInbox()
        compose.waitUntil(SCREEN_TIMEOUT_MS) {
            compose
                .onAllNodes(hasText(TestVideo.TITLE) and hasText(waiting, substring = true))
                .fetchSemanticsNodes()
                .isNotEmpty()
        }

        compose
            .onNode(hasContentDescription(downloadNow) and hasAnyAncestor(hasText(TestVideo.TITLE)))
            .assertDoesNotExist()
    }

    @Test
    fun theVideoScreensChipDownloadsTheAppsWaitingDownloadNow() {
        queueTestVideo(byApp = true)
        openTestVideo()
        waitForNode(hasText(waiting))
        // A screen reader hears the chip's words and the action "Download now".
        compose.onNodeWithText(waiting).assert(hasClickLabel(downloadNow))
        val before = held.starts

        compose.onNodeWithText(waiting).performClick()

        compose.waitUntil(SCREEN_TIMEOUT_MS) { rowOfTestVideo()?.byApp == false }
        assertEquals(DownloadState.WAITING, rowOfTestVideo()?.state)
        compose.waitUntil(SCREEN_TIMEOUT_MS) { held.starts > before }
    }

    /**
     * A waiting download of the test video, which the app queued by itself when [byApp], else the
     * user asked for. It has no bytes or formats yet.
     */
    private fun queueTestVideo(byApp: Boolean) {
        val video = TestVideo.summary
        val queued = Clock.System.now() - 1.hours
        val row =
            DownloadEntity(
                videoId = video.id.value,
                folder = "folder-" + video.id.value,
                title = video.title,
                channelId = video.channelId.value,
                channelName = video.channelName,
                durationMs = video.duration?.inWholeMilliseconds,
                publishedAt = null,
                publishedApproximate = false,
                kind = video.kind,
                thumbnails = video.thumbnails,
                state = DownloadState.WAITING,
                failure = null,
                requestedAt = queued,
                videoItag = null,
                videoMime = null,
                videoBytes = null,
                audioItag = null,
                audioMime = null,
                audioTrack = null,
                audioBytes = null,
                downloadedBytes = 0,
                youtubeTries = 0,
                updatedAt = queued,
                byApp = byApp,
            )
        assertTrue(runBlocking { downloadDao.insertIfAbsent(row) } != -1L)
        assertEquals(byApp, rowOfTestVideo()?.byApp)
        assertEquals(DownloadState.WAITING, rowOfTestVideo()?.state)
    }

    private fun rowOfTestVideo() = runBlocking { downloadDao.row(TestVideo.id.value) }

    /** Subscribes to the test video's channel and checks it, so the inbox shows the test video. */
    private fun showTestVideoInTheInbox() {
        runBlocking { subscriptions.subscribe(TestVideo.uploads.channel) }
        checker.start()
        waitForNode(hasText(TestVideo.TITLE))
    }

    /** Opens the test video's screen from Search YouTube. */
    private fun openTestVideo() {
        compose.openSearchFromInbox()
        compose.onNode(hasSetTextAction()).performTextInput(TestVideo.QUERY)
        compose.onNode(hasSetTextAction()).performImeAction()
        waitForNode(hasText(TestVideo.TITLE))
        compose.onNodeWithText(TestVideo.TITLE).performClick()
    }

    /** A node whose click action a screen reader announces as [label]. */
    private fun hasClickLabel(label: String) =
        SemanticsMatcher("has the click label \"$label\"") {
            it.config.getOrNull(SemanticsActions.OnClick)?.label == label
        }

    /** Cancels every job and every WorkManager work. */
    private fun cancelRuns() {
        context.getSystemService(JobScheduler::class.java).cancelAll()
        WorkManager.getInstance(context).cancelAllWork().result.get()
    }

    /** Waits until a node matches [matcher], for up to [timeoutMs]. */
    private fun waitForNode(matcher: SemanticsMatcher, timeoutMs: Long = SCREEN_TIMEOUT_MS) {
        compose.waitUntil(timeoutMs) {
            compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
