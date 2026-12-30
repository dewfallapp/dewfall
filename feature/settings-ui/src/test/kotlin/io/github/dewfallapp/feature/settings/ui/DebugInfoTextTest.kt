package io.github.dewfallapp.feature.settings.ui

import io.github.dewfallapp.core.logging.LogLevel
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.DebugInfo
import io.github.dewfallapp.core.model.RecordedError
import io.github.dewfallapp.feature.settings.logic.CopyMessage
import java.io.IOException
import java.util.Locale
import kotlin.coroutines.cancellation.CancellationException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.test.runTest

/** The words of strings.xml, which the screenshots and DebugInfoTest in `:app` show for real. */
private val WORDS =
    mapOf(
        R.string.settings_debug_app to "Dewfall version: %s",
        R.string.settings_debug_app_not_set to "not set",
        R.string.settings_debug_android to "Android version: %1\$s (API %2\$d)",
        R.string.settings_debug_phone to "Phone model: %s",
        R.string.settings_debug_crash to "Last crash: %s",
        R.string.settings_debug_errors to "Last errors:",
        R.string.settings_debug_no_errors to "Last errors: none",
        R.string.settings_debug_none to "none",
        R.string.settings_debug_just_now to "just now",
        R.string.settings_debug_minutes to "%d min ago",
        R.string.settings_debug_hours to "%d h ago",
        R.string.settings_debug_days to "%d d ago",
    )

private val NOTHING_WRONG =
    DebugInfo(
        appVersion = "1.0.0",
        androidVersion = "16",
        apiLevel = 36,
        phoneModel = "Google Pixel 9",
        crash = null,
        errors = emptyList(),
    )

private fun text(info: DebugInfo): String = debugInfoText(info, WORDS::getValue)

class DebugInfoTextTest {
    @Test
    fun `nothing recorded says none`() {
        assertEquals(
            """
            Dewfall version: 1.0.0
            Android version: 16 (API 36)
            Phone model: Google Pixel 9

            Last crash: none

            Last errors: none
            """
                .trimIndent(),
            text(NOTHING_WRONG),
        )
    }

    @Test
    fun `the crash comes before the errors, each with its age, tag and text`() {
        val info =
            NOTHING_WRONG.copy(
                appVersion = null,
                crash =
                    RecordedError(2.days, "Dewfall", "App crashed\na.b.C\n  at a.b.C.run(C.kt:1)"),
                errors =
                    listOf(
                        RecordedError(5.seconds, "Dewfall.Downloads", "Download failed"),
                        RecordedError(3.hours, "Dewfall.YouTube", "YouTube call failed\na.b.D"),
                    ),
            )

        assertEquals(
            """
            Dewfall version: not set
            Android version: 16 (API 36)
            Phone model: Google Pixel 9

            Last crash: 2 d ago
            Dewfall: App crashed
            a.b.C
              at a.b.C.run(C.kt:1)

            Last errors:

            just now
            Dewfall.Downloads: Download failed

            3 h ago
            Dewfall.YouTube: YouTube call failed
            a.b.D
            """
                .trimIndent(),
            text(info),
        )
    }

    @Test
    fun `no message of an exception or its cause reaches the copied text`() {
        val link = "https://www.youtube.com/watch?v=abcdefghijk"
        val title = "A very private title"
        val path = "/data/user/0/files/abcdefghijk.mp4"
        val error = IllegalStateException("$link $title", IOException("$path $title $link"))
        val lines = mutableListOf<RecordedError>()
        val log =
            Logger({ _, tag, text -> lines += RecordedError(1.hours, tag, text) }, LogLevel.WARN)
        log.warn("Failed", error = error)
        log.error("App crashed", error = error)

        val text = text(NOTHING_WRONG.copy(crash = lines[1], errors = listOf(lines[0])))

        assertEquals(2, text.split("Caused by: java.io.IOException\n").size - 1)
        assertTrue("App crashed\njava.lang.IllegalStateException\n" in text)
        for (private in listOf(link, "abcdefghijk", title, path)) {
            assertFalse(private in text)
        }
    }

    @Test
    fun `an age shows in its largest whole unit`() {
        val ages =
            mapOf(
                Duration.ZERO to "just now",
                59.seconds to "just now",
                1.minutes to "1 min ago",
                1.hours - 1.seconds to "59 min ago",
                1.hours to "1 h ago",
                1.days - 1.seconds to "23 h ago",
                1.days to "1 d ago",
                7.days to "7 d ago",
            )
        for ((age, words) in ages) {
            val info = NOTHING_WRONG.copy(crash = RecordedError(age, "Dewfall", "App crashed"))

            assertEquals(
                "Last crash: $words\nDewfall: App crashed",
                debugInfoParts(info, WORDS::getValue)[1],
            )
        }
    }

    @Test
    fun `the digits are 0 to 9 in a language with others`() {
        val info = NOTHING_WRONG.copy(crash = RecordedError(5.minutes, "Dewfall", "App crashed"))
        val expected = text(info)
        val before = Locale.getDefault()
        try {
            Locale.setDefault(Locale.forLanguageTag("ar-EG"))
            // The locale does have digits of its own.
            assertNotEquals("5", String.format(Locale.getDefault(), "%d", 5))

            assertEquals(expected, text(info))
        } finally {
            Locale.setDefault(before)
        }
    }

    @Test
    fun `only Android 12L and earlier show the app's message after a copy`() = runTest {
        var copies = 0

        assertEquals(CopyMessage.COPIED, copyMessage(sdk = 29) { copies++ })
        assertEquals(CopyMessage.COPIED, copyMessage(sdk = 32) { copies++ })
        assertNull(copyMessage(sdk = 33) { copies++ })
        assertEquals(3, copies)
    }

    @Test
    fun `a clipboard that refuses says so on every version`() = runTest {
        for (sdk in listOf(29, 37)) {
            assertEquals(CopyMessage.FAILED, copyMessage(sdk) { throw SecurityException() })
        }
    }

    @Test
    fun `a cancelled copy stays cancelled`() = runTest {
        assertFailsWith<CancellationException> {
            copyMessage(sdk = 37) { throw CancellationException() }
        }
    }
}
