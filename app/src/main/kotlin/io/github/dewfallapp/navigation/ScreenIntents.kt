package io.github.dewfallapp.navigation

import android.content.Intent

/** The action of the intent that opens the app on the Settings screen. */
internal const val ACTION_OPEN_SETTINGS = "io.github.dewfallapp.action.OPEN_SETTINGS"

/** The action of the intent that opens the app on the Downloads screen. */
internal const val ACTION_OPEN_DOWNLOADS = "io.github.dewfallapp.action.OPEN_DOWNLOADS"

/**
 * The destination that an intent to MainActivity with [action] and [flags] opens: Settings or
 * Downloads for the wait for space's notification's two actions, and none for anything else, such
 * as the launcher's or SessionActivity's. An intent that Android delivers again, from the recent
 * apps (FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY) or to an activity recreated after a configuration
 * change or process death, which [restored] says, opens none, so it never moves the user from where
 * they went since. MainActivity is exported, as a launcher activity must be, so any app can send
 * these actions, but they only show Settings or Downloads at that destination's first screen. That
 * closes the screens the user had opened there, as a tap on the selected destination would, and
 * loses no user data.
 */
internal fun destinationOf(action: String?, flags: Int, restored: Boolean): Destination? =
    when {
        restored || flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0 -> null
        action == ACTION_OPEN_SETTINGS -> Destination.SETTINGS
        action == ACTION_OPEN_DOWNLOADS -> Destination.DOWNLOADS
        else -> null
    }
