package io.github.dewfallapp.feature.onboarding.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.net.toUri
import io.github.dewfallapp.feature.onboarding.logic.BatteryPage

/**
 * Opens [page] in Android's Settings app, and returns false when the phone has no such page.
 * Neither page needs a permission.
 */
internal fun Context.openBatteryPage(page: BatteryPage): Boolean {
    val intent =
        when (page) {
            BatteryPage.APP_INFO -> {
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    ("package:$packageName").toUri(),
                )
            }
            BatteryPage.OPTIMIZATION_LIST -> {
                Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            }
        }
    return try {
        startActivity(intent)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}
