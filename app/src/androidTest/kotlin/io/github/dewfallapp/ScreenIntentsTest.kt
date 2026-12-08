package io.github.dewfallapp

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.dewfallapp.navigation.ScreensModule
import io.github.dewfallapp.playback.PlaybackModule
import kotlin.test.Test
import kotlin.test.assertNotEquals
import org.junit.runner.RunWith

/**
 * Checks that the wait for space's notification's two PendingIntents and SessionActivity's, which
 * the media and download notifications use, are three different ones, so none replaces another.
 * PendingIntent equality ignores extras, so they differ by action and request code. Nothing here
 * posts a notification or opens the app.
 */
@RunWith(AndroidJUnit4::class)
class ScreenIntentsTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun theThreePendingIntentsDiffer() {
        val screens = ScreensModule.provideAppScreens()
        val settings = screens.settings(context)
        val downloads = screens.downloads(context)
        val session = PlaybackModule.provideSessionActivity().pendingIntent(context)

        assertNotEquals(settings, downloads)
        assertNotEquals(settings, session)
        assertNotEquals(downloads, session)
    }
}
