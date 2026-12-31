package io.github.dewfallapp.core.logging

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

private const val MAX = 8_000

/** An error with [frames] stack frames, about 100 characters each. */
private fun errorWith(frames: Int, cause: Throwable? = null): Throwable =
    IllegalStateException("https://example.com/secret", cause).apply {
        stackTrace =
            Array(frames) {
                StackTraceElement("a.package.with.a.long.name.SomeClass$it", "run", "Some.kt", it)
            }
    }

private fun shortened(error: Throwable, max: Int = MAX): String =
    shortenLogText("App crashed\n${errorSummary(error)}", max)

class ShortenLogTextTest {
    @Test
    fun `a text that fits stays as it is`() {
        val text = "Failed\n${errorSummary(errorWith(frames = 40))}"

        assertEquals(text, shortenLogText(text, text.length))
    }

    @Test
    fun `a long text keeps the first frames of each error, every cause and a count`() {
        var error: Throwable = UnsupportedOperationException()
        error.stackTrace = errorWith(frames = 40).stackTrace
        repeat(10) { error = errorWith(frames = 40, cause = error) }

        val text = shortened(error)

        assertTrue(text.length <= MAX)
        val lines = text.lines()
        assertEquals("App crashed", lines[0])
        assertEquals("java.lang.IllegalStateException", lines[1])
        assertTrue(lines[2].startsWith("  at a.package.with.a.long.name.SomeClass0.run("))
        assertEquals(9, lines.count { it == "Caused by: java.lang.IllegalStateException" })
        assertEquals(1, lines.count { it == "Caused by: java.lang.UnsupportedOperationException" })
        // Each of the 11 errors has as many frames left as the others, and says how many it lost.
        val kept = lines.count { it.startsWith("  at ") } / 11
        assertTrue(kept > 0)
        assertEquals(11, lines.count { it == "  ... ${40 - kept} more frames" })
        // One more frame for each error wouldn't have fitted.
        assertTrue(text.length + 11 * lines[2].length > MAX)
    }

    @Test
    fun `a chain past the limit of causes still says so`() {
        var error = errorWith(frames = 30)
        repeat(15) { error = errorWith(frames = 30, cause = error) }

        val text = shortened(error)

        assertTrue(text.length <= MAX)
        assertEquals("More causes not shown", text.lines().last())
    }

    @Test
    fun `a chain that loops still says where`() {
        // Made without a cause, because one that is given, even null, can't be set later.
        val first = IllegalStateException()
        first.stackTrace = errorWith(frames = 90).stackTrace
        val second = errorWith(frames = 90, cause = first)
        first.initCause(second)

        val text = shortened(second, max = 2_000)

        assertTrue(text.length <= 2_000)
        assertEquals("Caused by: java.lang.IllegalStateException, shown above", text.lines().last())
    }

    @Test
    fun `class names that are too long are cut at a line, and the last line says so`() {
        var error = errorWith(frames = 30)
        repeat(10) { error = errorWith(frames = 30, cause = error) }

        val text = shortened(error, max = 200)

        assertTrue(text.length <= 200)
        assertEquals("... shortened", text.lines().last())
        assertEquals("java.lang.IllegalStateException", text.lines()[1])
    }

    @Test
    fun `one line that is too long is cut`() {
        val text = shortenLogText("x".repeat(MAX + 1), MAX)

        assertEquals(MAX, text.length)
        assertTrue(text.endsWith("x\n... shortened"))
    }
}
