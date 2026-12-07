package io.github.dewfallapp

import android.app.job.JobScheduler
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkManager
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import io.github.dewfallapp.core.data.cleanup.RightAwayCleanup
import io.github.dewfallapp.core.data.download.DownloadFiles
import io.github.dewfallapp.core.database.DownloadDao
import io.github.dewfallapp.core.database.DownloadEntity
import io.github.dewfallapp.core.database.DownloadState
import io.github.dewfallapp.core.database.WatchStateDao
import io.github.dewfallapp.core.playback.PlaybackConnection
import io.github.dewfallapp.fake.TestVideo
import io.github.dewfallapp.feature.settings.ui.R as SettingsR
import java.io.File
import javax.inject.Inject
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.junit.Rule
import org.junit.runner.RunWith

/** How long the test waits for a screen to show what it expects. */
private const val SCREEN_TIMEOUT_MS = 10_000L

/**
 * "Right away" cleanup with the real settings, the real cleanup and an in-memory database: a
 * finished download marked watched, which the player doesn't hold, leaves the Downloads screen, and
 * its folder goes, once the user chooses "Right away" on the Settings screen.
 * DewfallTestApplication doesn't start RightAwayCleanup, so the test starts it. RoomCleanupTest and
 * RightAwayCleanupTest in `:core:data` cover the held video. See docs/testing.md#emulator-tests.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class RightAwayDownloadsTest {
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

    @Inject lateinit var downloadDao: DownloadDao

    @Inject lateinit var watchStateDao: WatchStateDao

    @Inject lateinit var files: DownloadFiles

    @Inject lateinit var rightAway: RightAwayCleanup

    @Inject lateinit var playback: PlaybackConnection

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private val downloadsLabel = context.getString(R.string.navigation_downloads)
    private val settingsLabel = context.getString(R.string.navigation_settings)
    private val rightAwayChoice = context.getString(SettingsR.string.settings_cleanup_right_away)

    /** Starts with no download folders, which a debug build used by hand may have left. */
    @BeforeTest
    fun setUp() {
        hilt.inject()
        files.root.deleteRecursively()
    }

    /** So the next test starts with no playback, no job and no files. */
    @AfterTest
    fun cleanUp() {
        compose.stopPlayback(playback)
        context.getSystemService(JobScheduler::class.java).cancelAll()
        WorkManager.getInstance(context).cancelAllWork().result.get()
        files.root.deleteRecursively()
    }

    @Test
    fun aWatchedDownloadGoesOnceRightAwayIsChosen() {
        val folder = watchedDownload()
        rightAway.start()
        bar(downloadsLabel).performClick()
        waitFor(hasText(TestVideo.TITLE))

        bar(settingsLabel).performClick()
        bar(settingsLabel).assertIsSelected()
        compose.onNode(hasText(rightAwayChoice) and isSelectable()).performScrollTo().performClick()
        waitFor(hasText(rightAwayChoice) and isSelectable() and isSelected())

        bar(downloadsLabel).performClick()
        compose.waitUntil(SCREEN_TIMEOUT_MS) {
            compose.onAllNodes(hasText(TestVideo.TITLE)).fetchSemanticsNodes().isEmpty()
        }
        compose.waitUntil(SCREEN_TIMEOUT_MS) { !folder.exists() }
        assertFalse(folder.exists())
    }

    /** A finished download of the test video, with a file in its folder, marked watched. */
    private fun watchedDownload(): File {
        val video = TestVideo.summary
        val folder = "folder-" + video.id.value
        val requested = Clock.System.now() - 10.minutes
        runBlocking {
            downloadDao.request(
                DownloadEntity(
                    videoId = video.id.value,
                    folder = folder,
                    title = video.title,
                    channelId = video.channelId.value,
                    channelName = video.channelName,
                    durationMs = video.duration?.inWholeMilliseconds,
                    publishedAt = null,
                    publishedApproximate = false,
                    kind = video.kind,
                    thumbnails = video.thumbnails,
                    state = DownloadState.DOWNLOADED,
                    failure = null,
                    requestedAt = requested,
                    videoItag = 18,
                    videoMime = "video/mp4",
                    videoBytes = 1_000,
                    audioItag = null,
                    audioMime = null,
                    audioBytes = null,
                    audioTrack = null,
                    downloadedBytes = 1_000,
                    youtubeTries = 0,
                    updatedAt = requested,
                ),
            )
            watchStateDao.markWatched(video.id.value, Clock.System.now())
        }
        return File(files.root, folder).apply {
            mkdirs()
            File(this, "media.mp4").writeBytes(ByteArray(1_000))
        }
    }

    private fun bar(label: String) = compose.onNode(hasText(label) and isSelectable())

    private fun waitFor(matcher: SemanticsMatcher) {
        compose.waitUntil(SCREEN_TIMEOUT_MS) {
            compose.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
