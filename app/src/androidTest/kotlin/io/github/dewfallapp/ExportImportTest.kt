package io.github.dewfallapp

import android.app.Activity
import android.app.Instrumentation.ActivityResult
import android.content.Intent
import android.net.Uri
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
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import io.github.dewfallapp.core.data.storage.StorageLimitRepository
import io.github.dewfallapp.core.data.subscriptions.SubscriptionsRepository
import io.github.dewfallapp.core.model.Channel
import io.github.dewfallapp.core.model.ChannelId
import io.github.dewfallapp.core.model.StorageLimit
import io.github.dewfallapp.feature.settings.ui.R as SettingsR
import java.io.File
import javax.inject.Inject
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration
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
 * TestSettingsModule's, both empty for every test. See docs/testing.md#emulator-tests.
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

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val file = File(context.cacheDir, "export-import-test.json")

    @BeforeTest
    fun setUp() {
        hilt.inject()
        file.delete()
        Intents.init()
        val picked = Intent().setData(Uri.fromFile(file))
        intending(hasAction(Intent.ACTION_CREATE_DOCUMENT))
            .respondWith(ActivityResult(Activity.RESULT_OK, picked))
        intending(hasAction(Intent.ACTION_OPEN_DOCUMENT))
            .respondWith(ActivityResult(Activity.RESULT_OK, picked))
    }

    @AfterTest
    fun tearDown() {
        Intents.release()
        file.delete()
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

        row(SettingsR.string.settings_data_export_title).performScrollTo().performClick()

        waitFor(hasText(context.getString(SettingsR.string.settings_data_exported)))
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
        // The message shows over the bottom of the screen, where "Import data" sits once scrolled
        // to, so a tap there would land on the message until it goes.
        waitForNo(hasText(context.getString(SettingsR.string.settings_data_exported)))
        row(SettingsR.string.settings_data_import_title).performScrollTo().performClick()

        waitFor(hasText(context.getString(SettingsR.string.settings_data_confirm_title)))
        intended(hasAction(Intent.ACTION_OPEN_DOCUMENT))
        compose.onNode(hasText(counts(channels = CHANNELS.size))).assertExists()
        compose
            .onNode(
                hasText(context.getString(SettingsR.string.settings_data_confirm_import)) and
                    hasClickAction(),
            )
            .performClick()

        waitFor(hasText(context.getString(SettingsR.string.settings_data_imported)))
        val subscribed = runBlocking { subscriptions.subscribedChannels().first() }
        assertEquals(
            CHANNELS.map { it.id to it.name }.toSet(),
            subscribed.map { it.channel.id to it.channel.name }.toSet(),
        )
        assertEquals(StorageLimit.GB_20, runBlocking { limits.limit.first() })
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
