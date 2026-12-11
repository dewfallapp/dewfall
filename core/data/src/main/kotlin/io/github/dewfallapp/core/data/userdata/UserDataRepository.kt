package io.github.dewfallapp.core.data.userdata

import java.io.OutputStream

/**
 * The export of the user's data to a file the user picks, and its import from one, as the
 * data-export spec says. Files are content URIs as text, which are user data, so never log them.
 * Every function is main-safe and throws only CancellationException. Screens start the export and
 * the import through [UserDataRuns], which calls them one at a time and keeps how each ended, and
 * call [read] themselves. See docs/architecture.md#the-export-and-import.
 */
interface UserDataRepository {
    /**
     * Writes the export to [file], replacing what it held. It runs in the app-wide scope, so it
     * finishes even when the caller leaves.
     */
    suspend fun export(file: String): ExportResult

    /** Reads [file] whole and says what it holds, changing nothing. */
    suspend fun read(file: String): ImportRead

    /**
     * Adds what [pending], from this repository's [read], holds to the phone's data, and replaces
     * the settings. It runs in the app-wide scope, so it finishes even when the caller leaves.
     * Importing the same file again is safe.
     */
    suspend fun import(pending: PendingImport): ImportResult
}

/** How an export ended. */
enum class ExportResult {
    /** The file holds the export. */
    EXPORTED,

    /**
     * The file couldn't be written, or the data couldn't be read. The phone's data didn't change,
     * but the picked file may be left empty or partly written, because the export replaces what it
     * held as it writes.
     */
    FAILED,
}

/** What a picked file holds, before anything changes. */
sealed interface ImportRead {
    /** A Dewfall export that the app can import. */
    data class Ready(val pending: PendingImport) : ImportRead

    /** A Dewfall export from a newer version of the app. */
    data object Newer : ImportRead

    /** A file the app can't open or read, or that isn't a Dewfall export it can use. */
    data object NotReadable : ImportRead
}

/**
 * A file read and waiting to be imported, with the counts that the "Import data?" dialog shows.
 * Only [UserDataRepository.read] makes one that [UserDataRepository.import] imports; tests of other
 * modules may make their own.
 */
interface PendingImport {
    /** The file's subscriptions. */
    val channels: Int

    /** The videos the user watched or started: the file's watch states. */
    val videos: Int

    /** The file's kept videos. */
    val kept: Int
}

/** How an import ended. */
enum class ImportResult {
    /** Every part of the file is on the phone. */
    IMPORTED,

    /**
     * The settings couldn't be saved and nothing changed, or the file's settings were saved but the
     * database took none of its rows. Importing again finishes the job.
     */
    FAILED,
}

/**
 * Creates the file the user picked for an export, by its content URI as text. The URI is user data,
 * so never log it. See ADR 0007.
 */
interface DocumentCreator {
    /**
     * Opens [file] for writing, cutting it to nothing first, or returns null if the app that holds
     * it gives no stream. It may throw IOException, SecurityException, or IllegalArgumentException
     * for a URI it can't use, and the app that holds the file may throw any other runtime
     * exception. Blocking, so call it off the main thread.
     */
    fun create(file: String): OutputStream?
}
