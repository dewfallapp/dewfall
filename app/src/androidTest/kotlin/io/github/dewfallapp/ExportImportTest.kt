package io.github.dewfallapp

import android.app.Activity
import android.app.Instrumentation.ActivityResult
import android.app.job.JobScheduler
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.ComposeUiTestConfig
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.Intents.intended
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.espresso.intent.matcher.IntentMatchers.hasExtra
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkManager
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import io.github.dewfallapp.core.data.cleanup.CleanupSettingsRepository
import io.github.dewfallapp.core.data.cleanup.RightAwayCleanup
import io.github.dewfallapp.core.data.download.DownloadFiles
import io.github.dewfallapp.core.data.storage.StorageLimitRepository
import io.github.dewfallapp.core.data.subscriptions.SubscriptionsRepository
import io.github.dewfallapp.core.database.DownloadDao
import io.github.dewfallapp.core.database.DownloadEntity
import io.github.dewfallapp.core.database.DownloadState
import io.github.dewfallapp.core.database.WatchStateDao
import io.github.dewfallapp.core.model.Channel
import io.github.dewfallapp.core.model.ChannelId
import io.github.dewfallapp.core.model.StorageLimit
import io.github.dewfallapp.core.model.WatchedCleanup
import io.github.dewfallapp.core.playback.PlaybackConnection
import io.github.dewfallapp.fake.FakeSubtitles
import io.github.dewfallapp.fake.TestVideo
import io.github.dewfallapp.feature.settings.ui.R as SettingsR
import java.io.File
import javax.inject.Inject
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import org.hamcrest.Matchers.allOf
import org.hamcrest.Matchers.startsWith
import org.junit.Rule
import org.junit.runner.RunWith

/** How long the test waits for a screen to show what it expects. */
private const val SCREEN_TIMEOUT_MS = 10_000L

/**
 * How long the test gives "Right away" cleanup to delete the download after an import has ended,
 * which it must not do. The same test then waits as long for cleanup to delete it under "Right
 * away", so the time is long enough for cleanup to act.
 */
private const val CLEANUP_SETTLE_MS = 3_000L

/**
 * Made-up channels in a channel ID's form, never real channels', with names that no other screen
 * shows.
 */
private val CHANNELS =
    listOf(
        Channel(ChannelId("UCexporttest000000000001"), "Made-up Pottery", emptyList(), ""),
        Channel(ChannelId("UCexporttest000000000002"), "Made-up Orchard", emptyList(), ""),
    )

/**
 * Exports two subscriptions and a storage limit of 20 GB from the Settings screen, removes them as
 * a cleared app would have none, and imports the file back: the "Import data?" dialog counts them,
 * and "Import" brings both channels and the limit back. Espresso-Intents answers the system file
 * pickers with one made-up file in the app's cache folder, so no other app opens, and the real
 * pickers are the hand check's, as docs/testing.md says. The YouTube layer is FakeYouTubeModule's,
 * which the export and import never call, the database is TestDatabaseModule's and the settings are
 * TestSettingsModule's, both empty for every test. A second test imports a file set to "Never" that
 * marks a downloaded video watched into a phone on "Right away", and checks that the download stays
 * and that no subtitles are asked for. See docs/testing.md#emulator-tests.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class ExportImportTest {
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

    @Inject lateinit var limits: StorageLimitRepository

    @Inject lateinit var cleanupSettings: CleanupSettingsRepository

    @Inject lateinit var downloadDao: DownloadDao

    @Inject lateinit var watchStateDao: WatchStateDao

    @Inject lateinit var files: DownloadFiles

    @Inject lateinit var rightAway: RightAwayCleanup

    @Inject lateinit var playback: PlaybackConnection

    @Inject lateinit var subtitles: FakeSubtitles

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val file = File(context.cacheDir, "export-import-test.json")

    @BeforeTest
    fun setUp() {
        hilt.inject()
        file.delete()
        files.root.deleteRecursively()
        Intents.init()
        val picked = Intent().setData(Uri.fromFile(file))
        intending(hasAction(Intent.ACTION_CREATE_DOCUMENT))
            .respondWith(ActivityResult(Activity.RESULT_OK, picked))
        intending(hasAction(Intent.ACTION_OPEN_DOCUMENT))
            .respondWith(ActivityResult(Activity.RESULT_OK, picked))
    }

    /** So the next test starts with no playback, no job and no files. */
    @AfterTest
    fun tearDown() {
        Intents.release()
        file.delete()
        compose.stopPlayback(playback)
        context.getSystemService(JobScheduler::class.java).cancelAll()
        WorkManager.getInstance(context).cancelAllWork().result.get()
        files.root.deleteRecursively()
    }

    @Test
    fun anExportImportsBackIntoAClearedApp() {
        runBlocking {
            for (channel in CHANNELS) {
                subscriptions.subscribe(channel)
            }
            limits.set(StorageLimit.GB_20)
        }
        openSettings()

        export()
        waitForActivityFocus()
        intended(
            allOf(
                hasAction(Intent.ACTION_CREATE_DOCUMENT),
                hasExtra(Intent.EXTRA_TITLE, startsWith("dewfall-data-")),
            ),
        )
        val text = file.readText()
        for (channel in CHANNELS) {
            assertTrue(channel.id.value in text, "The file holds ${channel.id.value}")
        }

        runBlocking {
            for (channel in CHANNELS) {
                subscriptions.unsubscribe(channel.id)
            }
            limits.set(StorageLimit.DEFAULT)
        }
        pickFileToImport()
        compose.onNode(hasText(counts(channels = CHANNELS.size))).assertExists()
        confirmImport()
        // Checked once the dialog has closed: Intents keeps every intent since init.
        waitForActivityFocus()
        intended(hasAction(Intent.ACTION_OPEN_DOCUMENT))

        val subscribed = runBlocking { subscriptions.subscribedChannels().first() }
        assertEquals(
            CHANNELS.map { it.id to it.name }.toSet(),
            subscribed.map { it.channel.id to it.channel.name }.toSet(),
        )
        assertEquals(StorageLimit.GB_20, runBlocking { limits.limit.first() })
    }

    /**
     * The import saves the file's "Never" before its watched mark, so "Right away" cleanup, chosen
     * on the phone, never deletes the download that the mark is for. Choosing "Right away" again
     * afterwards does delete it, which shows that the mark came in and counts for cleanup.
     */
    @Test
    fun anImportSetToNeverKeepsTheDownloadItMarksWatched() {
        val watched = Clock.System.now()
        val folder = downloadedVideo(requested = watched - 10.minutes)
        val id = TestVideo.summary.id.value
        runBlocking {
            cleanupSettings.setWatched(WatchedCleanup.NEVER)
            watchStateDao.markWatched(id, watched)
        }
        rightAway.start()
        openSettings()
        export()

        runBlocking {
            // Older than the file's mark, so the import's merge keeps the file's.
            watchStateDao.markUnwatched(id, watched - 1.minutes)
            cleanupSettings.setWatched(WatchedCleanup.RIGHT_AWAY)
        }
        pickFileToImport()
        confirmImport()

        assertEquals(
            WatchedCleanup.NEVER,
            runBlocking { cleanupSettings.settings.first().watched },
        )
        // Only a timeout means the folder stayed, so any other failure still fails the test.
        assertFailsWith<ComposeTimeoutException>("The download's folder is still there") {
            compose.waitUntil(CLEANUP_SETTLE_MS) { !folder.exists() }
        }
        // Read after that wait, because the app launches the save after a mark in the background.
        assertEquals(0, subtitles.trackCount, "The import asked for the video's subtitles")

        runBlocking { cleanupSettings.setWatched(WatchedCleanup.RIGHT_AWAY) }
        compose.waitUntil(CLEANUP_SETTLE_MS) { !folder.exists() }
    }

    /** Taps "Export data" and waits for its message. */
    private fun export() {
        row(SettingsR.string.settings_data_export_title).performScrollTo().performClick()
        waitFor(hasText(context.getString(SettingsR.string.settings_data_exported)))
    }

    /** Taps "Import data" once the export's message has gone, and waits for the dialog. */
    private fun pickFileToImport() {
        // The message shows over the bottom of the screen, where "Import data" sits once scrolled
        // to, so a tap there would land on the message until it goes.
        waitForNo(hasText(context.getString(SettingsR.string.settings_data_exported)))
        row(SettingsR.string.settings_data_import_title).performScrollTo().performClick()
        waitFor(hasText(context.getString(SettingsR.string.settings_data_confirm_title)))
    }

    /** Taps the dialog's "Import" and waits for the import's message. */
    private fun confirmImport() {
        compose
            .onNode(
                hasText(context.getString(SettingsR.string.settings_data_confirm_import)) and
                    hasClickAction(),
            )
            .performClick()
        waitFor(hasText(context.getString(SettingsR.string.settings_data_imported)))
    }

    /**
     * A finished download of the test video, requested at [requested], with a file in its folder,
     * as RightAwayDownloadsTest writes one.
     */
    private fun downloadedVideo(requested: Instant): File {
        val video = TestVideo.summary
        val folder = "folder-" + video.id.value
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
        }
        return File(files.root, folder).apply {
            mkdirs()
            File(this, "media.mp4").writeBytes(ByteArray(1_000))
        }
    }

    private fun openSettings() {
        val settings = hasText(context.getString(R.string.navigation_settings)) and isSelectable()
        waitFor(settings)
        compose.onNode(settings).performClick()
        compose.onNode(settings).assertIsSelected()
    }

    /** The "Your data" row whose title is [title]. */
    private fun row(title: Int) =
        compose.onNode(hasText(context.getString(title), substring = true) and hasClickAction())

    /** The dialog's text for [channels] channels and no videos, as the screen writes it. */
    private fun counts(channels: Int): String {
        val resources = context.resources
        return context.getString(
            SettingsR.string.settings_data_confirm_text,
            resources.getQuantityString(
                SettingsR.plurals.settings_data_confirm_channels,
                channels,
                channels,
            ),
            resources.getQuantityString(SettingsR.plurals.settings_data_confirm_videos, 0, 0),
            resources.getQuantityString(SettingsR.plurals.settings_data_confirm_kept, 0, 0),
        )
    }

    /**
     * Waits until the activity's window has focus, before an Espresso call such as `intended`.
     * Espresso picks one root and then waits up to 10 s for that root's focus, and its default
     * matcher takes a dialog only once the dialog has focus. So a call made just after a dialog
     * shows can pick the activity's window, which gets no focus while the dialog is open (#354).
     * See RootViewPicker and RootMatchers.DEFAULT in Espresso 3.7.0. Once the activity's window has
     * focus, no dialog has it, so none matches through the dialog branch, and the activity's
     * window, which the subwindow branch matches, is ready when Espresso picks it.
     */
    private fun waitForActivityFocus() {
        compose.waitUntil(SCREEN_TIMEOUT_MS) {
            compose.runOnUiThread { compose.activity.hasWindowFocus() }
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
