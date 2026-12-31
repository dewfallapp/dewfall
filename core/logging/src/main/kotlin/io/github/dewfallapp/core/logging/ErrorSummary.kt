package io.github.dewfallapp.core.logging

import java.util.Collections
import java.util.IdentityHashMap

/** The most stack frames written for each error in a summary. */
private const val MAX_FRAMES = 30

/** The most causes written after the error itself. */
private const val MAX_CAUSES = 10

/** What a line with a stack frame starts with. */
private const val FRAME_START = "  at "

/** What the line that counts the frames left out starts with, before the count. */
private const val LEFT_OUT_START = "  ... "

/** What the line that counts the frames left out ends with, after the count. */
private const val LEFT_OUT_END = " more frames"

/** The last line of a text whose end was cut, because its class names alone were too long. */
private const val SHORTENED = "\n... shortened"

/**
 * Describes [error] for a log line: the class name of the error and of each cause, each followed by
 * its stack frames. It never writes a message, a localized message or toString(), because libraries
 * put URLs, IDs and search text in them. Suppressed errors are left out. See ADR 0007.
 *
 * It writes at most [MAX_FRAMES] frames for each error and at most [MAX_CAUSES] causes. In a chain
 * that loops, the first repeated cause is named once more, and the summary ends there.
 */
internal fun errorSummary(error: Throwable): String {
    // Compared by identity, so an error class with its own equals can't hide a loop.
    val written = Collections.newSetFromMap(IdentityHashMap<Throwable, Boolean>())
    written += error
    val causes = mutableListOf<Throwable>()
    var next = error.cause
    while (next != null && next !in written && causes.size < MAX_CAUSES) {
        causes += next
        written += next
        next = next.cause
    }
    // Null at the end of the chain. Otherwise a repeated cause, or the first one past the limit.
    val stoppedAt = next
    val lines = buildList {
        addError(error)
        for (cause in causes) {
            addError(cause, prefix = "Caused by: ")
        }
        if (stoppedAt != null) {
            if (stoppedAt in written) {
                add("Caused by: ${stoppedAt.javaClass.name}, shown above")
            } else {
                add("More causes not shown")
            }
        }
    }
    return lines.joinToString("\n")
}

/** Adds the class name of [error] after [prefix], then its stack frames, one line each. */
private fun MutableList<String>.addError(error: Throwable, prefix: String = "") {
    add("$prefix${error.javaClass.name}")
    val frames = error.stackTrace
    for (frame in frames.take(MAX_FRAMES)) {
        add("$FRAME_START${frame.describe()}")
    }
    if (frames.size > MAX_FRAMES) add(leftOut(frames.size - MAX_FRAMES))
}

private fun leftOut(count: Int): String = "$LEFT_OUT_START$count$LEFT_OUT_END"

/**
 * [text], a log line that a [Logger] built, in at most [maxChars] characters. A text that is longer
 * loses stack frames, the last ones of each error, with the same number kept for each, as many as
 * fit. The class name of the error and of every cause stays, and under each a line counts the
 * frames left out, [errorSummary]'s own included. Should the class names alone be too long, the end
 * is cut and the last line says so.
 */
fun shortenLogText(text: String, maxChars: Int): String {
    if (text.length <= maxChars) return text
    val lines = text.split('\n')
    val shorter =
        (MAX_FRAMES downTo 0)
            .asSequence()
            .map { frames -> withFrames(lines, frames) }
            .firstOrNull { it.length <= maxChars }
    return shorter ?: withFrames(lines, frames = 0).cutAt(maxChars)
}

/** The start of this text, up to the end of a line, and [SHORTENED], in [maxChars] characters. */
private fun String.cutAt(maxChars: Int): String =
    take(maxChars - SHORTENED.length).substringBeforeLast('\n') + SHORTENED

/** [lines] with at most [frames] stack frames for each error, and a count of the others. */
private fun withFrames(lines: List<String>, frames: Int): String {
    val kept = mutableListOf<String>()
    var written = 0
    var dropped = 0
    for (line in lines) {
        when {
            line.startsWith(FRAME_START) && written < frames -> {
                kept += line
                written++
            }
            line.startsWith(FRAME_START) -> dropped++
            line.startsWith(LEFT_OUT_START) -> {
                val count = line.removePrefix(LEFT_OUT_START).removeSuffix(LEFT_OUT_END)
                dropped += count.toIntOrNull() ?: 0
            }
            else -> {
                if (dropped > 0) kept += leftOut(dropped)
                written = 0
                dropped = 0
                kept += line
            }
        }
    }
    if (dropped > 0) kept += leftOut(dropped)
    return kept.joinToString("\n")
}

/**
 * The frame in the usual form, such as `a.b.C.run(C.kt:12)`, built from its parts. The JDK's own
 * toString can add a module and class loader name, which Android leaves out.
 */
private fun StackTraceElement.describe(): String {
    val place =
        when {
            isNativeMethod -> "Native Method"
            fileName == null -> "Unknown Source"
            // A negative line number means that the line is unknown.
            lineNumber >= 0 -> "$fileName:$lineNumber"
            else -> fileName
        }
    return "$className.$methodName($place)"
}
