package io.github.dewfallapp.feature.settings.logic

import io.github.dewfallapp.core.model.CleanupSettings
import io.github.dewfallapp.core.model.DebugInfo
import io.github.dewfallapp.core.model.StorageLimit
import io.github.dewfallapp.core.model.SubtitleRetention
import io.github.dewfallapp.core.model.WatchedCleanup
import io.github.dewfallapp.core.mvi.MviEffect
import io.github.dewfallapp.core.mvi.MviIntent
import io.github.dewfallapp.core.mvi.MviState
import java.time.LocalDate
import java.util.Locale

/**
 * The Settings screen's state: the storage [limit], null until it is read, whether the storage
 * limit's dialog shows, [choosing], the [cleanup] settings, null until they are read, how long
 * subtitles are kept, [retention], null until it is read, whether its dialog shows,
 * [choosingRetention], whether an export or an import runs, [dataBusy], which disables the "Your
 * data" rows, the counts of a read file while the "Import data?" dialog asks, [confirm], and what
 * the "Copy debug info" dialog shows while it is open, [debugInfo]. See the settings, data-export
 * and debug-info specs in openspec/.
 */
data class SettingsState(
    val limit: StorageLimit? = null,
    val choosing: Boolean = false,
    val cleanup: CleanupSettings? = null,
    val retention: SubtitleRetention? = null,
    val choosingRetention: Boolean = false,
    val dataBusy: Boolean = false,
    val confirm: ImportCounts? = null,
    val debugInfo: DebugInfo? = null,
) : MviState

/** What a read file holds, for the "Import data?" dialog. */
data class ImportCounts(val channels: Int, val videos: Int, val kept: Int)

/** How an export or an import ended, as the screen's message says it. */
enum class DataMessage {
    /** "Data exported." */
    EXPORTED,

    /** "Couldn't save the file. Try again." */
    EXPORT_FAILED,

    /** "Data imported." */
    IMPORTED,

    /** "Couldn't import everything. Try again." */
    IMPORT_FAILED,

    /** "Couldn't read this file. Pick a file that Dewfall exported." */
    NOT_READABLE,

    /** "This file is from a newer version of Dewfall. Update Dewfall to import it." */
    NEWER,
}

/** How a copy of the debug info went, as the screen's message says it. */
enum class CopyMessage {
    /** "Debug info copied." */
    COPIED,

    /** "Couldn't copy. Try again." */
    FAILED,
}

/** The Settings screen's one-time effects. */
sealed interface SettingsEffect : MviEffect {
    /** Shows [message] in the screen's snackbar. */
    data class ShowData(val message: DataMessage) : SettingsEffect

    /** Shows how the copy of the debug info went, as [message], in the screen's snackbar. */
    data class ShowCopy(val message: CopyMessage) : SettingsEffect
}

/**
 * The name the export's picker suggests for a file exported on [date], the phone's local date, such
 * as dewfall-data-2026-12-08.json.
 */
fun exportFileName(date: LocalDate): String =
    // Locale.ROOT keeps the digits ASCII, whatever the phone's language.
    String.format(
        Locale.ROOT,
        "dewfall-data-%04d-%02d-%02d.json",
        date.year,
        date.monthValue,
        date.dayOfMonth,
    )

/** What happens on the Settings screen. */
sealed interface SettingsIntent : MviIntent {
    /** The phone answered that the storage limit is [limit]. */
    data class LimitRead(val limit: StorageLimit) : SettingsIntent

    /** The user tapped the "Storage limit" row. */
    data object OpenLimit : SettingsIntent

    /** The user tapped "Cancel", made the back gesture or tapped outside the dialog. */
    data object CloseLimit : SettingsIntent

    /** The user chose [limit] in the dialog. The ViewModel saves it. */
    data class ChooseLimit(val limit: StorageLimit) : SettingsIntent

    /** The phone answered that the cleanup settings are [settings]. */
    data class CleanupRead(val settings: CleanupSettings) : SettingsIntent

    /** The user chose when watched downloads are deleted. The ViewModel saves it. */
    data class ChooseWatched(val choice: WatchedCleanup) : SettingsIntent

    /** The user turned clearing unwatched downloads [on] or off. The ViewModel saves it. */
    data class SetClearUnwatched(val on: Boolean) : SettingsIntent

    /** The phone answered that subtitles are kept for [retention]. */
    data class RetentionRead(val retention: SubtitleRetention) : SettingsIntent

    /** The user tapped the "Keep subtitles for" row. */
    data object OpenRetention : SettingsIntent

    /** The user tapped "Cancel", made the back gesture or tapped outside the dialog. */
    data object CloseRetention : SettingsIntent

    /** The user chose [retention] in the dialog. The ViewModel saves it. */
    data class ChooseRetention(val retention: SubtitleRetention) : SettingsIntent

    /** The user picked [file], a content URI as text, to export to. The ViewModel writes it. */
    data class ExportTo(val file: String) : SettingsIntent

    /** The user picked [file], a content URI as text, to import. The ViewModel reads it. */
    data class ImportFrom(val file: String) : SettingsIntent

    /** The picked file holds [counts], so the "Import data?" dialog asks. */
    data class ImportAsked(val counts: ImportCounts) : SettingsIntent

    /** The user tapped "Import" in the dialog. The ViewModel imports the read file. */
    data object ConfirmImport : SettingsIntent

    /** The user tapped "Cancel", made the back gesture or tapped outside the dialog. */
    data object CancelImport : SettingsIntent

    /** An export, a read or an import ended, as [message] says. */
    data class DataEnded(val message: DataMessage) : SettingsIntent

    /**
     * Whether an export or an import that the app holds outside the screen is [running], such as
     * one that an earlier ViewModel of the screen started. False once it ended, also with no
     * result.
     */
    data class DataRunning(val running: Boolean) : SettingsIntent

    /** The user tapped the "Copy debug info" row. The ViewModel reads the info. */
    data object OpenDebugInfo : SettingsIntent

    /** The phone answered with the debug [info], so the dialog shows it. */
    data class DebugInfoRead(val info: DebugInfo) : SettingsIntent

    /**
     * The user tapped "Copy" in the dialog, and the screen has put the text on the clipboard or
     * failed to. [message] is what to show, or null when Android shows its own.
     */
    data class DebugInfoCopied(val message: CopyMessage?) : SettingsIntent

    /** The user tapped "Cancel", made the back gesture or tapped outside the dialog. */
    data object CloseDebugInfo : SettingsIntent
}
