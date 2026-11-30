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
 * The last channel whose answer a check kept: its ID, and its name, so a check can find its place
 * in the name order even when the user unsubscribed from it.
 */
internal data class CheckPlace(val id: ChannelId, val name: String)

/**
 * Where the last check that the background started got to: the last channel whose answer it kept,
 * so the next run of the background check goes on after it, as
 * docs/architecture.md#the-check-for-new-videos says. Every function throws IOException when the
 * phone can't read or write it.
 */
internal interface CheckProgress {
    /** The last channel whose answer a check that hasn't reached its end kept, or null. */
    suspend fun lastAnswered(): CheckPlace?

    /** Records that the check kept the answer for [place]. */
    suspend fun save(place: CheckPlace)

    /** Forgets the progress, so the next check starts with the first channel. */
    suspend fun clear()
}

/**
 * [CheckProgress] as the text of one channel ID, a line break and the channel's name in [file]. A
 * write goes to a file beside it first, which then takes its place, so a process that ends during a
 * write never leaves half of it. A file whose first line isn't a channel ID counts as no progress.
 */
internal class FileCheckProgress(
    private val file: File,
    private val dispatcher: CoroutineDispatcher,
) : CheckProgress {
    private val next = File(file.parentFile, file.name + ".new")

    override suspend fun lastAnswered(): CheckPlace? =
        withContext(dispatcher) {
            if (!file.exists()) return@withContext null
            val text = file.readText()
            val id = ChannelId.parseOrNull(text.substringBefore('\n'))
            id?.let { CheckPlace(it, text.substringAfter('\n', missingDelimiterValue = "")) }
        }

    override suspend fun save(place: CheckPlace) {
        withContext(dispatcher) {
            next.writeText(place.id.value + "\n" + place.name)
            if (!next.renameTo(file)) throw IOException("Check progress not renamed")
        }
    }

    override suspend fun clear() {
        withContext(dispatcher) {
            if (file.exists() && !file.delete()) throw IOException("Check progress not deleted")
        }
    }
}
