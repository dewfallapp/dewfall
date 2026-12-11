package io.github.dewfallapp.core.data.download

import io.github.dewfallapp.core.model.DownloadFailure
import io.github.dewfallapp.core.model.StorageLimit
import io.github.dewfallapp.core.model.Thumbnail
import io.github.dewfallapp.core.model.VideoId
import kotlinx.coroutines.flow.Flow

/** Where a download stands in the queue, as the download job reads it. */
enum class QueueState {
    WAITING,
    DOWNLOADING,
    PAUSED,
    FAILED,
    DOWNLOADED,
}

/**
 * One chosen format of a download: YouTube's [itag], its [mimeType], its size in [bytes], or null
 * if YouTube didn't say, and for audio, its sound [track]'s ID, or null when the video has one
 * track. Audio formats of different tracks share an itag, so the itag and the track find a format
 * again. The track's ID is a YouTube ID, which is user data, so never log it.
 */
data class ChosenFormat(
    val itag: Int,
    val mimeType: String,
    val bytes: Long?,
    val track: String? = null,
)

/** The formats a download keeps: a [video] format, and an [audio] one unless the video has both. */
data class ChosenFormats(val video: ChosenFormat, val audio: ChosenFormat?)

/**
 * A download that the job took from the queue. [folder] is its folder's name, [chosen] its formats
 * once chosen, [downloadedBytes] the bytes on the phone, [youtubeTries] the tries in a row that
 * YouTube blocked or broke, [thumbnails] the thumbnail links saved with it, which the job saves one
 * size of before the download finishes, and [byApp] whether the app started it by itself, which the
 * storage limit stops, unlike one the user tapped. #60's queue sets [byApp] from its own column;
 * until then every download is the user's. The ID, folder and links are user data, so never log
 * them.
 */
data class QueuedDownload(
    val videoId: VideoId,
    val folder: String,
    val chosen: ChosenFormats?,
    val downloadedBytes: Long,
    val youtubeTries: Int,
    val thumbnails: List<Thumbnail> = emptyList(),
    /** Whether the app queued it by itself, so only the overnight work runs it. */
    val byApp: Boolean = false,
)

/**
 * The download queue as the download job sees it, over the `downloads` table. Only `:core:download`
 * uses it. Every write names the states it may change, so a write that comes late changes nothing
 * after a pause or a stop, and the one-row writes return whether they changed the row. The reset
 * and the pause change every row in their states. Writes finish even when the caller is cancelled.
 * See docs/architecture.md#downloads-and-cleanup.
 */
// One function for each write that the download job makes, so the wait for space's adds one to
// the queue's list.
@Suppress("TooManyFunctions")
interface DownloadQueue {
    /**
     * The states of the user's downloads that wait or run, WAITING and DOWNLOADING. The app's own
     * never count, so no scheduler of the user's starts for them.
     */
    suspend fun queuedStates(): List<QueueState>

    /**
     * Turns every download marked as running back to waiting, the user's, and the app's own unless
     * [appRows] is false, as while the app's own run may be downloading one of them.
     */
    suspend fun resetDownloading(appRows: Boolean = true)

    /** Pauses every download of the user's that waits or runs, after the user stopped the app. */
    suspend fun pauseQueued()

    /** The user's first waiting download, now marked as running, or null when none waits. */
    suspend fun claimNext(): QueuedDownload?

    /** The state of the video's download, or null when it has none. */
    fun state(videoId: VideoId): Flow<QueueState?>

    suspend fun setFormats(videoId: VideoId, chosen: ChosenFormats): Boolean

    /** Forgets the chosen formats and bytes, before the files start again. */
    suspend fun clearFormats(videoId: VideoId): Boolean

    suspend fun setProgress(videoId: VideoId, downloadedBytes: Long): Boolean

    /** Puts a running download back in the queue, with [youtubeTries] failed tries in a row. */
    suspend fun backToWaiting(videoId: VideoId, youtubeTries: Int): Boolean

    /**
     * Puts one of the app's running downloads back in the queue, with [youtubeTries] failed tries
     * in a row, because it met the storage limit [limit], null when the limit couldn't be read, and
     * records the wait for space: it begins one when none holds, or when the one that holds met a
     * lower limit, and keeps the one that does otherwise. See the downloads spec.
     */
    suspend fun waitForSpace(videoId: VideoId, youtubeTries: Int, limit: StorageLimit?): Boolean

    /**
     * Fails a running download for [reason]. Without [keepBytes], its formats and bytes are
     * forgotten, because its files are deleted.
     */
    suspend fun fail(videoId: VideoId, reason: DownloadFailure, keepBytes: Boolean): Boolean

    /** Marks a running download done, with [bytes] on the phone. */
    suspend fun finish(videoId: VideoId, bytes: Long): Boolean
}

/**
 * The app's own downloads, which the overnight work queues by itself and only its run claims, as
 * the download job sees them. Only `:core:download` uses it. See the background-sync spec.
 */
interface AppDownloadQueue {
    /**
     * The app's own next waiting download, newest publish time first, now marked as running, or
     * null when none waits.
     */
    suspend fun claimNextForApp(): QueuedDownload?

    /**
     * Queues by itself every video that the inbox shows and that never had a download, newest
     * first, and records each as having had one. Returns how many it queued.
     */
    suspend fun queueForApp(): Int

    /**
     * Deletes the app's own waiting downloads whose video the inbox no longer shows and that the
     * user doesn't keep, and returns how many. Their folders stay until the run's next sweep.
     */
    suspend fun removeLeftInbox(): Int

    /** Why the video's download failed, or null when it isn't FAILED. */
    suspend fun failure(videoId: VideoId): DownloadFailure?

    /** How many of the app's own downloads wait or run, the one the run just claimed included. */
    suspend fun countForApp(): Int
}

/** Whether any download of the user's waits or runs. */
suspend fun DownloadQueue.hasQueued(): Boolean = queuedStates().isNotEmpty()

/**
 * Whether any download of the user's is marked as running, which only an ended process can leave.
 * The app's own never count, so the end of a process during one of them never pauses the queue.
 */
suspend fun DownloadQueue.hasDownloading(): Boolean = QueueState.DOWNLOADING in queuedStates()
