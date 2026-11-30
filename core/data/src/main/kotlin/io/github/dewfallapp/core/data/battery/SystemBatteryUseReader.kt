package io.github.dewfallapp.core.data.battery

import android.app.ActivityManager
import android.content.Context
import android.os.PowerManager
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.dewfallapp.core.model.BatteryUse
import io.github.dewfallapp.core.model.batteryUseOf
import javax.inject.Inject

/**
 * [BatteryUseReader] from Android's own answers: ActivityManager.isBackgroundRestricted and
 * PowerManager.isIgnoringBatteryOptimizations, both on every Android version Dewfall supports.
 * batteryUseOf in `:core:model` maps them, with JVM tests. The emulator checks in
 * docs/architecture.md#onboarding matched each answer to Android's labels. The class is public only
 * because BatteryModule, which binds it, is public for OnboardingTest; nothing outside `:core:data`
 * constructs it.
 */
class SystemBatteryUseReader
@Inject
internal constructor(@ApplicationContext private val context: Context) : BatteryUseReader {
    override fun read(): BatteryUse {
        val activities = context.getSystemService(ActivityManager::class.java)
        val power = context.getSystemService(PowerManager::class.java)
        return batteryUseOf(
            backgroundRestricted = activities.isBackgroundRestricted,
            ignoringOptimizations = power.isIgnoringBatteryOptimizations(context.packageName),
        )
    }
}
