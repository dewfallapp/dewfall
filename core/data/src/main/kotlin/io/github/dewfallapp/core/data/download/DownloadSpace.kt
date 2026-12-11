package io.github.dewfallapp.core.data.download

import io.github.dewfallapp.core.model.StorageLimit
import io.github.dewfallapp.core.model.VideoId

/**
 * The room that the storage limit leaves for one download, for the download engine, which asks it
 * only for a download the app started by itself. See the downloads spec's "The storage limit stops
 * the app's own downloads" and docs/architecture.md#the-storage-limit.
 */
interface DownloadSpace {
    /**
     * A budget for the download of [videoId]: the limit's bytes minus the space that every other
     * download takes now, as the Downloads screen's card counts it, minus [reserve], the bytes that
     * the caller counts for this download itself, such as its files on the phone and its thumbnail.
     * It awaits the first read of the limit. When the limit or the space can't be read, the budget
     * leaves less than nothing, so the download waits even with nothing left to write.
     */
    suspend fun budgetFor(videoId: VideoId, reserve: Long): SpaceBudget
}

/** What a [DownloadSpace.budgetFor] leaves, and the limit it compared. */
interface SpaceBudget {
    /**
     * The bytes left now, negative when the space already passes the limit. It reads the limit from
     * memory each time, so a limit the user lowers takes effect at once, and is negative while the
     * limit can't be read. The other downloads' space is as it was when the budget was made, which
     * holds because only one download runs at a time.
     */
    fun left(): Long

    /**
     * The limit that the last [left] compared, or null when it couldn't be read or [left] wasn't
     * called yet. A download that stops at the limit records it as the limit the wait met, so a
     * raise between the check and the record still ends that wait.
     */
    fun limitRead(): StorageLimit?
}
