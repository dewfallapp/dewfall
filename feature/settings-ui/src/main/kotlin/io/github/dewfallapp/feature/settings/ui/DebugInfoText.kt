package io.github.dewfallapp.feature.settings.ui

import io.github.dewfallapp.core.model.DebugInfo
import io.github.dewfallapp.core.model.RecordedError
import io.github.dewfallapp.feature.settings.logic.CopyMessage
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/** The first API level, Android 13, whose clipboard shows its own message after each copy. */
private const val CLIPBOARD_MESSAGE_API = 33

/**
 * The debug info in the parts that the dialog shows one under the other: the app and the phone, the
 * last crash, and the last errors, each error a part of its own. [word] gives a string resource
 * without its arguments, which this puts in with Locale.ROOT, so the digits are 0 to 9 on every
 * phone. See the debug-info spec in openspec/.
 */
internal fun debugInfoParts(info: DebugInfo, word: (Int) -> String): List<String> = buildList {
    val phone =
        listOf(
            word(R.string.settings_debug_app)
                .with(info.appVersion ?: word(R.string.settings_debug_app_not_set)),
            word(R.string.settings_debug_android).with(info.androidVersion, info.apiLevel),
            word(R.string.settings_debug_phone).with(info.phoneModel),
        )
    add(phone.joinToString("\n"))
    val crash = info.crash
    if (crash == null) {
        add(word(R.string.settings_debug_crash).with(word(R.string.settings_debug_none)))
    } else {
        add("${word(R.string.settings_debug_crash).with(ago(crash.age, word))}\n${crash.line}")
    }
    if (info.errors.isEmpty()) {
        add(word(R.string.settings_debug_no_errors))
    } else {
        add(word(R.string.settings_debug_errors))
        for (error in info.errors) {
            add("${ago(error.age, word)}\n${error.line}")
        }
    }
}

/** The text that "Copy" copies: the dialog's parts, with an empty line between them. */
internal fun debugInfoText(info: DebugInfo, word: (Int) -> String): String =
    debugInfoParts(info, word).joinToString("\n\n")

private val RecordedError.line: String
    get() = "$tag: $text"

/** [age] in its largest whole unit, such as "3 h ago", with no time that shows a time zone. */
private fun ago(age: Duration, word: (Int) -> String): String =
    when {
        age < 1.minutes -> word(R.string.settings_debug_just_now)
        age < 1.hours -> word(R.string.settings_debug_minutes).with(age.inWholeMinutes)
        age < 1.days -> word(R.string.settings_debug_hours).with(age.inWholeHours)
        else -> word(R.string.settings_debug_days).with(age.inWholeDays)
    }

private fun String.with(vararg values: Any): String = String.format(Locale.ROOT, this, *values)

/** The words of each message, as the debug-info spec has them. */
internal val CopyMessage.text: Int
    get() =
        when (this) {
            CopyMessage.COPIED -> R.string.settings_debug_copied
            CopyMessage.FAILED -> R.string.settings_debug_copy_failed
        }

/**
 * Runs [copy], which sets Android's clipboard, and returns the message to show after it on API
 * level [sdk], or null for none. Android 13 and later show their own message, so the app adds none,
 * as Android's copy and paste guide asks. Android can refuse a copy with an exception of its own.
 */
@Suppress("TooGenericExceptionCaught", "SwallowedException")
internal suspend fun copyMessage(sdk: Int, copy: suspend () -> Unit): CopyMessage? =
    try {
        copy()
        if (sdk < CLIPBOARD_MESSAGE_API) CopyMessage.COPIED else null
    } catch (e: CancellationException) {
        throw e
    } catch (e: RuntimeException) {
        CopyMessage.FAILED
    }
