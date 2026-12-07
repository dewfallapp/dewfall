package io.github.dewfallapp.core.data.cleanup

import java.io.File
import java.io.IOException
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * Where the overnight work keeps the start of the night's first night run, which each night run of
 * cleanup counts from. See the cleanup spec and design.md's "The night's reference time".
 */
internal interface CleanupNight {
    /**
     * The stored start, or null when none is stored, as on the first night ever. Throws an
     * IOException when the file can't be read or holds no time.
     */
    suspend fun read(): Instant?

    /** Stores [start]. Throws an IOException when the file can't be written. */
    suspend fun write(start: Instant)
}

/**
 * [CleanupNight] as the time in milliseconds in [file], `cleanup-night` in noBackupFilesDir, which
 * backups and transfers leave out. It writes a file next to it and renames it over, so a process
 * that ends during a write leaves the old time or the new one. It holds no user data.
 */
internal class FileCleanupNight(
    private val file: File,
    private val dispatcher: CoroutineDispatcher,
) : CleanupNight {
    override suspend fun read(): Instant? =
        withContext(dispatcher) {
            if (!file.exists()) return@withContext null
            val millis = file.readText().trim().toLongOrNull() ?: throw IOException("No time")
            Instant.fromEpochMilliseconds(millis)
        }

    override suspend fun write(start: Instant) {
        withContext(dispatcher) {
            val next = File(file.parentFile, file.name + ".new")
            next.writeText(start.toEpochMilliseconds().toString())
            if (!next.renameTo(file)) throw IOException("Not renamed")
        }
    }
}
