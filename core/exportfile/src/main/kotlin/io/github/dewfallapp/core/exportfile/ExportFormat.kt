package io.github.dewfallapp.core.exportfile

import io.github.dewfallapp.core.model.SubtitleRetention
import io.github.dewfallapp.core.model.WatchedCleanup

/**
 * The export file's fixed facts. Every change to the file's shape raises [VERSION], and from the
 * first public release on, every version a release wrote keeps its reader. See
 * docs/adr/0014-the-export-file-format.md.
 */
object ExportFormat {
    /** The value of the file's `format` key, which names it as a Dewfall export. */
    const val NAME: String = "dewfall-export"

    /** The version this app writes, and the newest it reads. */
    const val VERSION: Int = 2

    /** The most bytes of a file that the reader reads, 32 MiB. */
    const val MAX_BYTES: Long = 32L * 1024 * 1024

    /** The most entries of any one list in a file that the reader takes. */
    const val MAX_ENTRIES: Int = 500_000

    /**
     * The deepest that a file may nest arrays and objects, counted outside strings. Versions 1 and
     * 2 reach 3. The cap bounds the stack that kotlinx.serialization grows, one entry for each open
     * bracket, when it skips the value of a key that the header read doesn't know, so a file of
     * nested brackets can't fill the phone's memory. A later version must stay within it, or older
     * apps call its files unreadable instead of newer.
     */
    const val MAX_DEPTH: Int = 16
}

/**
 * The file's own names of the choices of "Delete watched videos", apart from the enum's names, so
 * renaming the enum never changes the format.
 */
internal fun WatchedCleanup.fileName(): String =
    when (this) {
        WatchedCleanup.NEXT_NIGHT -> "next_night"
        WatchedCleanup.RIGHT_AWAY -> "right_away"
        WatchedCleanup.AFTER_A_WEEK -> "after_a_week"
        WatchedCleanup.NEVER -> "never"
    }

/** The choice with the file's own [name], or null for a name the format doesn't have. */
internal fun watchedCleanupOf(name: String): WatchedCleanup? =
    WatchedCleanup.entries.firstOrNull { it.fileName() == name }

/**
 * The file's own names of the choices of "Keep subtitles for", apart from the enum's names, so
 * renaming the enum never changes the format.
 */
internal fun SubtitleRetention.fileName(): String =
    when (this) {
        SubtitleRetention.THREE_MONTHS -> "three_months"
        SubtitleRetention.SIX_MONTHS -> "six_months"
        SubtitleRetention.ONE_YEAR -> "one_year"
        SubtitleRetention.FOREVER -> "forever"
    }

/** The choice with the file's own [name], or null for a name the format doesn't have. */
internal fun subtitleRetentionOf(name: String): SubtitleRetention? =
    SubtitleRetention.entries.firstOrNull { it.fileName() == name }
