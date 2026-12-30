package io.github.dewfallapp.core.data.debuginfo

import io.github.dewfallapp.core.logging.LogLevel
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import kotlin.time.Instant

/** The most warnings and errors kept. */
private const val MAX_LINES = 5

/** A log line that the phone keeps, with the [time] it was logged at. */
internal data class KeptLine(
    val time: Instant,
    val level: LogLevel,
    val tag: String,
    val text: String,
)

/**
 * These lines, the oldest first, with [line] as the newest. A line with the same tag and text as
 * [line] goes, so a failure that repeats takes one place. Past [MAX_LINES], the oldest warning
 * goes, or the oldest error when [line] is the only warning or there is none.
 */
internal fun List<KeptLine>.plusLine(line: KeptLine): List<KeptLine> {
    val others = filterNot { it.tag == line.tag && it.text == line.text }
    if (others.size < MAX_LINES) return others + line
    val warning = others.indexOfFirst { it.level == LogLevel.WARN }
    val dropped = maxOf(warning, 0)
    return others.filterIndexed { index, _ -> index != dropped } + line
}

/** The lines in [file], empty when it doesn't exist, or null when it can't be read. */
// Null tells the caller what it needs, and the recorder can't log.
@Suppress("SwallowedException")
internal fun readLines(file: File): List<KeptLine>? {
    if (!file.exists()) return emptyList()
    return try {
        DataInputStream(file.inputStream().buffered()).use { input ->
            val count = input.readInt()
            if (count !in 1..MAX_LINES) throw IOException("Not a count")
            List(count) { input.readKeptLine() }
        }
    } catch (e: IOException) {
        null
    }
}

private fun DataInputStream.readKeptLine(): KeptLine {
    val time = Instant.fromEpochMilliseconds(readLong())
    val level = LogLevel.entries.getOrNull(readInt()) ?: throw IOException("Not a level")
    return KeptLine(time, level, tag = readUTF(), text = readUTF())
}

/** The file next to this one that a write fills before it replaces this one. */
internal fun File.unfinished(): File = File(parentFile, "$name.new")

/**
 * Writes [lines] to a file next to [file] and renames it over, so a process that ends during a
 * write leaves the old lines or the new ones. Throws an IOException when it can't.
 */
internal fun writeLines(file: File, lines: List<KeptLine>) {
    val next = file.unfinished()
    DataOutputStream(next.outputStream().buffered()).use { output ->
        output.writeInt(lines.size)
        for (line in lines) {
            output.writeLong(line.time.toEpochMilliseconds())
            output.writeInt(line.level.ordinal)
            output.writeUTF(line.tag)
            output.writeUTF(line.text)
        }
    }
    if (!next.renameTo(file)) throw IOException("Not renamed")
}
