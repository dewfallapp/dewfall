package io.github.dewfallapp.core.model

/**
 * How Android treats Dewfall's battery use in the background, as the user set it in Android's
 * Settings app. Only UNRESTRICTED keeps overnight downloads safe from Android's battery limits, as
 * docs/architecture.md#onboarding says. It holds no user data.
 */
enum class BatteryUse {
    /**
     * Dewfall is on Android's power allowlist: "Unrestricted" from Android 12, "Don't optimize" on
     * Android 10 and 11.
     */
    UNRESTRICTED,

    /** Android's default: it applies its usual power saving to Dewfall. */
    OPTIMIZED,

    /**
     * The user restricted Dewfall's background use, so its jobs don't run, even while the phone
     * charges.
     */
    RESTRICTED,
}

/**
 * The battery use that Android's two answers mean: whether the user restricted Dewfall in the
 * background ([backgroundRestricted], from ActivityManager.isBackgroundRestricted) and whether
 * Dewfall is on the power allowlist ([ignoringOptimizations], from
 * PowerManager.isIgnoringBatteryOptimizations). A restriction wins, because it stops jobs whatever
 * the allowlist says.
 */
fun batteryUseOf(backgroundRestricted: Boolean, ignoringOptimizations: Boolean): BatteryUse =
    when {
        backgroundRestricted -> BatteryUse.RESTRICTED
        ignoringOptimizations -> BatteryUse.UNRESTRICTED
        else -> BatteryUse.OPTIMIZED
    }
