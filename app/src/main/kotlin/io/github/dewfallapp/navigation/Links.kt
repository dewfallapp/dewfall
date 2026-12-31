package io.github.dewfallapp.navigation

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.core.net.toUri

/**
 * Opens [address], an https link of the open-source licenses, in the app that the phone has for it,
 * such as a browser, through [start], and says whether there was one. Dewfall itself loads nothing.
 */
internal fun openLink(address: String, start: (Intent) -> Unit): Boolean =
    try {
        start(Intent(Intent.ACTION_VIEW, address.toUri()))
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
