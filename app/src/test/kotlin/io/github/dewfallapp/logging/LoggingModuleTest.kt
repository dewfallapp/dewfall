package io.github.dewfallapp.logging

import io.github.dewfallapp.core.logging.LogLevel
import io.github.dewfallapp.core.logging.LogWriter
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * AGP creates unit tests for the debug build only, so the release choice is tested through minLevel
 * instead of BuildConfig.
 */
class LoggingModuleTest {
    @Test
    fun `debug builds keep every level`() {
        assertEquals(LogLevel.DEBUG, minLevel(debug = true))
    }

    @Test
    fun `release builds keep warnings and errors`() {
        assertEquals(LogLevel.WARN, minLevel(debug = false))
    }

    @Test
    fun `each line goes to both writers`() {
        val lines = mutableListOf<String>()
        val first = LogWriter { level, tag, text -> lines += "first $level $tag $text" }
        val second = LogWriter { level, tag, text -> lines += "second $level $tag $text" }

        bothWriters(first, second).write(LogLevel.WARN, "Dewfall.Downloads", "Download failed")

        assertEquals(
            listOf(
                "first WARN Dewfall.Downloads Download failed",
                "second WARN Dewfall.Downloads Download failed",
            ),
            lines,
        )
    }
}
