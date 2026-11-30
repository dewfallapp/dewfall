package io.github.dewfallapp.feature.onboarding.logic

/**
 * One numbered step on the battery step's card, in the words of Android's Settings app. `-ui` maps
 * each to its string resource. See the table in docs/architecture.md#onboarding.
 */
enum class BatteryStepText {
    /** "Tap App battery usage." */
    TAP_APP_BATTERY_USAGE,

    /** "Tap Allow background usage. Tap the words, not the switch." */
    TAP_ALLOW_BACKGROUND_USAGE,

    /** "If you see Allow background usage, tap the words, not the switch." */
    IF_ALLOW_BACKGROUND_USAGE,

    /** "Tap Battery." */
    TAP_BATTERY,

    /** "Choose Unrestricted." */
    CHOOSE_UNRESTRICTED,

    /**
     * "Choose Unrestricted. If it's greyed out, turn on Allow background usage first.", for the
     * page that greys out Optimized and Unrestricted while Dewfall is Restricted.
     */
    CHOOSE_UNRESTRICTED_SWITCH_FIRST,

    /** "Tap Not optimized, then All apps." */
    TAP_NOT_OPTIMIZED,

    /** "Tap Dewfall." */
    TAP_DEWFALL,

    /** "Choose Don't optimize, then Done." */
    CHOOSE_DONT_OPTIMIZE,
}

/** A page of Android's Settings app that "Open battery setting" can open. */
enum class BatteryPage {
    /** Android's App info page for Dewfall, ACTION_APPLICATION_DETAILS_SETTINGS. */
    APP_INFO,

    /** Android's list of battery optimization, ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS. */
    OPTIMIZATION_LIST,
}

/** The line under "Dewfall can run overnight", in the words of the phone's Android version. */
enum class DoneLine {
    /** "Battery use for Dewfall is set to Unrestricted.", from Android 12. */
    SET_TO_UNRESTRICTED,

    /** "Android doesn't optimize Dewfall's battery use.", on Android 10 and 11. */
    NOT_OPTIMIZED,
}

/**
 * What the battery step shows and opens on one Android version: its [steps] in order, the [pages]
 * to try in order, and its [doneLine].
 */
data class BatterySetup(
    val steps: List<BatteryStepText>,
    val pages: List<BatteryPage>,
    val doneLine: DoneLine,
)

// Android's API levels, which Build.VERSION_CODES names, as plain numbers, because this module has
// no Android.
private const val ANDROID_12 = 31
private const val ANDROID_13 = 33
private const val ANDROID_14 = 34
private const val ANDROID_15 = 35

/**
 * The battery setup for API level [sdkInt], as Android's Settings app words it on that version.
 * Every Android 14 build reports 34, but 14's page changed in its QPR2 update, so its steps cover
 * both pages. From 14 QPR2 on, that page greys out Unrestricted while Dewfall is Restricted, until
 * its own Allow background usage switch is on, so the last step says so. See
 * docs/architecture.md#onboarding.
 */
fun batterySetupFor(sdkInt: Int): BatterySetup =
    when {
        sdkInt >= ANDROID_15 -> {
            appInfoFirst(
                BatteryStepText.TAP_APP_BATTERY_USAGE,
                BatteryStepText.TAP_ALLOW_BACKGROUND_USAGE,
                BatteryStepText.CHOOSE_UNRESTRICTED_SWITCH_FIRST,
            )
        }
        sdkInt == ANDROID_14 -> {
            appInfoFirst(
                BatteryStepText.TAP_APP_BATTERY_USAGE,
                BatteryStepText.IF_ALLOW_BACKGROUND_USAGE,
                BatteryStepText.CHOOSE_UNRESTRICTED_SWITCH_FIRST,
            )
        }
        sdkInt >= ANDROID_13 -> {
            appInfoFirst(
                BatteryStepText.TAP_APP_BATTERY_USAGE,
                BatteryStepText.CHOOSE_UNRESTRICTED,
            )
        }
        sdkInt >= ANDROID_12 -> {
            appInfoFirst(BatteryStepText.TAP_BATTERY, BatteryStepText.CHOOSE_UNRESTRICTED)
        }
        else -> {
            BatterySetup(
                steps =
                    listOf(
                        BatteryStepText.TAP_NOT_OPTIMIZED,
                        BatteryStepText.TAP_DEWFALL,
                        BatteryStepText.CHOOSE_DONT_OPTIMIZE,
                    ),
                pages = listOf(BatteryPage.OPTIMIZATION_LIST, BatteryPage.APP_INFO),
                doneLine = DoneLine.NOT_OPTIMIZED,
            )
        }
    }

/** A setup from Android 12 on: App info first, then the list, and the Unrestricted line. */
private fun appInfoFirst(vararg steps: BatteryStepText) =
    BatterySetup(
        steps = steps.toList(),
        pages = listOf(BatteryPage.APP_INFO, BatteryPage.OPTIMIZATION_LIST),
        doneLine = DoneLine.SET_TO_UNRESTRICTED,
    )

/**
 * Opens the first of [pages] that [open] can open, in order, and returns it, or null when none can.
 * [open] returns false for a page the phone doesn't have.
 */
fun openFirst(pages: List<BatteryPage>, open: (BatteryPage) -> Boolean): BatteryPage? =
    pages.firstOrNull(open)
