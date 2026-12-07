package io.github.dewfallapp.navigation

import android.content.Intent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Which destination an intent to MainActivity opens, for the wait for space's notification. */
class ScreenIntentsTest {
    private val fresh = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP

    @Test
    fun `each of the notification's actions opens its destination`() {
        assertEquals(Destination.SETTINGS, destinationOf(ACTION_OPEN_SETTINGS, fresh, false))
        assertEquals(Destination.DOWNLOADS, destinationOf(ACTION_OPEN_DOWNLOADS, fresh, false))
    }

    @Test
    fun `the launcher's intent, an unknown action and none open no destination`() {
        assertNull(destinationOf(Intent.ACTION_MAIN, fresh, false))
        assertNull(destinationOf("io.github.dewfallapp.action.OPEN_CHANNELS", fresh, false))
        assertNull(destinationOf(null, 0, false))
    }

    @Test
    fun `an intent from the recent apps opens no destination`() {
        val fromHistory = fresh or Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY

        assertNull(destinationOf(ACTION_OPEN_SETTINGS, fromHistory, false))
        assertNull(destinationOf(ACTION_OPEN_DOWNLOADS, fromHistory, false))
    }

    @Test
    fun `a recreated activity opens no destination again`() {
        assertNull(destinationOf(ACTION_OPEN_SETTINGS, fresh, true))
        assertNull(destinationOf(ACTION_OPEN_DOWNLOADS, fresh, true))
    }
}
