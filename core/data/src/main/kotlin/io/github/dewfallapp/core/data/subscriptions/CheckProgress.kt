package io.github.dewfallapp.core.data.subscriptions

import io.github.dewfallapp.core.model.ChannelId
import java.io.File
import java.io.IOException
import javax.inject.Qualifier
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/** The dispatcher that FileCheckProgress reads and writes its file on, because both block. */
@Qualifier @Retention(AnnotationRetention.BINARY) internal annotation class CheckProgressDispatcher

/** The file under noBackupFilesDir that holds the background check's progress. */
internal const val CHECK_PROGRESS_FILE = "uploads-check-progress"

/**
 * Where the last check that the background started got to: the ID of the last channel YouTube
 * answered for, so the next run of the background check goes on after it, as
 * docs/architecture.md#the-check-for-new-videos says. Every function throws IOException when the
 * phone can't read or write it.
 */
internal interface CheckProgress {
    /** The last channel YouTube answered for in a check that hasn't reached its end, or null. */
    suspend fun lastAnswered(): ChannelId?

    /** Records that YouTube answered for [channel]. */
    suspend fun save(channel: ChannelId)

    /** Forgets the progress, so the next check starts with the first channel. */
    suspend fun clear()
}

/**
 * [CheckProgress] as the text of one channel ID in [file]. A write goes to a file beside it first,
 * which then takes its place, so a process that ends during a write never leaves half an ID. A file
 * whose text isn't a channel ID counts as no progress.
 */
internal class FileCheckProgress(
    private val file: File,
    private val dispatcher: CoroutineDispatcher,
) : CheckProgress {
    private val next = File(file.parentFile, file.name + ".new")

    override suspend fun lastAnswered(): ChannelId? =
        withContext(dispatcher) {
            if (file.exists()) ChannelId.parseOrNull(file.readText()) else null
        }

    override suspend fun save(channel: ChannelId) {
        withContext(dispatcher) {
            next.writeText(channel.value)
            if (!next.renameTo(file)) throw IOException("Check progress not renamed")
        }
    }

    override suspend fun clear() {
        withContext(dispatcher) {
            if (file.exists() && !file.delete()) throw IOException("Check progress not deleted")
        }
    }
}
