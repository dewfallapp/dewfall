package io.github.dewfallapp.core.database

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction
import io.github.dewfallapp.core.model.DownloadFailure
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow

/**
 * The `downloads` table as the screens and the repository use it: the downloads, a request, a pause
 * and a remove. Every function is main-safe: Room runs the queries on its own context. The download
 * job uses [DownloadQueueDao]. See docs/architecture.md#downloads-and-cleanup.
 *
 * No write may change a DOWNLOADED row, because its `updated_at` is when it finished, which the
 * Downloads screen orders by: [pause] and [requeue] name the states they change. A later write that
 * must change a DOWNLOADED row adds a `finished_at` column first. Cleanup only deletes them,
 * through [CleanupDao.removeForCleanup].
 */
// A DAO is the list of its table's queries, and a transaction may call only its own DAO's, so the
// wait for space's queries sit in each DAO that ends it.
@Suppress("TooManyFunctions")
@Dao
abstract class DownloadDao {
    /** The download of the video with [videoId], or null if it has none. */
    @Query("SELECT * FROM downloads WHERE video_id = :videoId")
    abstract fun download(videoId: String): Flow<DownloadEntity?>

    /**
     * Every download: the user's in the order asked, then the app's own newest first, the order the
     * app's run claims them.
     */
    @Query(
        "SELECT * FROM downloads ORDER BY by_app, " +
            "CASE WHEN by_app = 1 THEN published_at END DESC, requested_at, rowid",
    )
    abstract fun downloads(): Flow<List<DownloadEntity>>

    /**
     * The bytes that every download keeps on the phone, 0 with none: the complete files of finished
     * downloads, and the parts that the others keep, as `downloaded_bytes` records them.
     */
    @Query("SELECT COALESCE(SUM(downloaded_bytes), 0) FROM downloads")
    abstract fun bytesInUse(): Flow<Long>

    @Query("SELECT * FROM downloads WHERE video_id = :videoId")
    abstract suspend fun row(videoId: String): DownloadEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertIfAbsent(download: DownloadEntity): Long

    /** Records that the video had a download, unless it is recorded already. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertHistory(history: DownloadHistoryEntity): Long

    /**
     * Puts the video's paused or failed download, or a waiting one that the app queued, at the end
     * of the user's queue as the user's, with its folder, formats and bytes, no failure and no
     * YouTube tries. A running or finished one, and a waiting one of the user's, match nothing.
     */
    @Query(
        "UPDATE downloads SET state = 'WAITING', failure = NULL, youtube_tries = 0, " +
            "requested_at = :now, updated_at = :now, by_app = 0 " +
            "WHERE video_id = :videoId AND (state IN ('PAUSED', 'FAILED') " +
            "OR (state = 'WAITING' AND by_app = 1))",
    )
    abstract suspend fun requeue(videoId: String, now: Instant): Int

    /**
     * Queues [download], whose state is WAITING, unless the video has a download already. A paused
     * or failed one goes back to the end of the queue, with its files and formats. A paused or
     * failed one that the app queued becomes the user's, and so does a waiting one that the app
     * queued, which is how the inbox's and the video screen's "Download now" works. A running or
     * finished one, and a waiting one of the user's, stay as they are, so a tap that comes after
     * the app's run claimed its row leaves it the app's. Returns whether the video now waits
     * because of this call. The repository starts a run either way, so a queue that Android refused
     * to schedule starts too. It records the video in `download_history`, so the app never queues
     * it by itself. A wait for space that stopped holding ends first, because a row that becomes
     * the user's no longer counts in the wait, so its new bytes would no longer keep the wait
     * ended.
     */
    @Transaction
    open suspend fun request(download: DownloadEntity): Boolean {
        endSpaceWaitIfOver(limitBytes = null)
        insertHistory(DownloadHistoryEntity(download.videoId))
        return insertIfAbsent(download) != -1L ||
            requeue(download.videoId, download.requestedAt) > 0
    }

    /** Pauses the video's download if it waits or runs. */
    @Query(
        "UPDATE downloads SET state = 'PAUSED', updated_at = :now " +
            "WHERE video_id = :videoId AND state IN ('WAITING', 'DOWNLOADING')",
    )
    abstract suspend fun pause(videoId: String, now: Instant): Int

    /**
     * Deletes the video's row. Only [remove] calls it, which returns the row, so its caller can
     * delete the folder; a row deleted any other way leaves its folder until the next run's sweep.
     */
    @Query("DELETE FROM downloads WHERE video_id = :videoId")
    abstract suspend fun delete(videoId: String): Int

    /**
     * Removes the video's download, whatever its state, and returns its row as it was, or null when
     * it had none. One transaction, so the job can't claim the row between the read and the delete.
     * The caller deletes the files, or leaves them to the job when the row was DOWNLOADING. A row
     * that held bytes frees room, so it ends the wait for space.
     */
    @Transaction
    open suspend fun remove(videoId: String): DownloadEntity? =
        row(videoId)?.also {
            delete(it.videoId)
            if (it.downloadedBytes > 0) endSpaceWait()
        }

    /** The wait for space of the app's own downloads. */
    @Query(SPACE_WAIT_QUERY) abstract fun spaceWait(): Flow<SpaceWaitRow>

    @Query(DELETE_SPACE_WAIT) abstract suspend fun deleteSpaceWait(): Int

    @Query(CLEAR_SPACE_WAIT_BYTES) abstract suspend fun clearSpaceWaitBytes(): Int

    @Query("SELECT " + SPACE_WAIT_HOLDS) abstract suspend fun spaceWaitHolds(): Boolean

    /** Ends the wait for space, if there is one, because room came back. */
    @Transaction
    open suspend fun endSpaceWait() {
        deleteSpaceWait()
        clearSpaceWaitBytes()
    }

    @Query("SELECT " + SPACE_WAIT_UNDER_LIMIT)
    abstract suspend fun spaceWaitUnderLimit(limitBytes: Long?): Boolean

    @Query(
        "SELECT EXISTS (SELECT 1 FROM space_wait " +
            "WHERE limit_bytes IS NULL OR limit_bytes < :limitBytes)",
    )
    abstract suspend fun spaceWaitBelow(limitBytes: Long): Boolean

    /**
     * Ends the wait for space if its row exists but the wait no longer holds: by the rows, or
     * because [limitBytes], the storage limit for downloads as last read, or null while it can't be
     * read, is above the highest limit that the wait's downloads met.
     */
    @Transaction
    open suspend fun endSpaceWaitIfOver(limitBytes: Long?) {
        if (!spaceWaitHolds() || spaceWaitUnderLimit(limitBytes)) endSpaceWait()
    }

    @Query("SELECT EXISTS (SELECT 1 FROM space_wait WHERE id = :id)")
    abstract suspend fun spaceWaitIs(id: Long): Boolean

    /**
     * Ends the wait [id] as [endSpaceWaitIfOver] does, and only that wait: a wait that began since,
     * after [limitBytes] was read, goes on, even when it met a lower limit.
     */
    @Transaction
    open suspend fun endSpaceWaitIfOver(id: Long, limitBytes: Long?) {
        if (spaceWaitIs(id)) endSpaceWaitIfOver(limitBytes)
    }

    /**
     * Ends the wait for space after the user chose a limit of [limitBytes]: only a wait whose
     * downloads met a lower limit, or none they could read. A wait that a try recorded at this
     * limit, after the settings were written, goes on.
     */
    @Transaction
    open suspend fun endSpaceWaitUnder(limitBytes: Long) {
        if (spaceWaitBelow(limitBytes)) endSpaceWait()
    }

    /**
     * Records that the notification of the wait [id] was posted. A wait that began since changes
     * nothing, so it still posts its own.
     */
    @Query("UPDATE space_wait SET notified = 1 WHERE id = :id")
    abstract suspend fun markSpaceWaitNotified(id: Long): Int
}

/**
 * The `downloads` table as the download job runs it. Every function is main-safe. Every write names
 * the state it expects: the reset and every write after the claim `WHERE state = 'DOWNLOADING'`,
 * and the claim `WHERE state = 'WAITING'`, so a late write never undoes a pause or a stop, and none
 * changes a DOWNLOADED row, whose `updated_at` is when it finished. Each returns the number of rows
 * it changed. See docs/architecture.md#downloads-and-cleanup.
 */
// A DAO is the list of its table's queries, and a transaction may call only its own DAO's, so the
// wait for space's queries sit in each DAO that ends it.
@Suppress("TooManyFunctions")
@Dao
abstract class DownloadQueueDao {
    /**
     * The states of the user's downloads that wait or run. The app's own never count, so no
     * scheduler of the user's starts for them.
     */
    @Query(
        "SELECT state FROM downloads WHERE state IN ('WAITING', 'DOWNLOADING') AND by_app = 0",
    )
    abstract suspend fun queuedStates(): List<DownloadState>

    /**
     * Puts back in the queue every download, the user's and the app's, that a process which ended
     * left as running. Call it only while no run of either kind is active in the process.
     */
    @Query(
        "UPDATE downloads SET state = 'WAITING', updated_at = :now WHERE state = 'DOWNLOADING'",
    )
    abstract suspend fun resetDownloading(now: Instant): Int

    @Query(
        "SELECT * FROM downloads WHERE state = 'WAITING' AND by_app = 0 " +
            "ORDER BY requested_at, rowid LIMIT 1",
    )
    abstract suspend fun nextWaiting(): DownloadEntity?

    @Query(
        "UPDATE downloads SET state = 'DOWNLOADING', updated_at = :now " +
            "WHERE video_id = :videoId AND state = 'WAITING'",
    )
    abstract suspend fun markDownloading(videoId: String, now: Instant): Int

    /** The user's first waiting download, now marked as running, or null when none waits. */
    @Transaction
    open suspend fun claimNext(now: Instant): DownloadEntity? {
        val next = nextWaiting() ?: return null
        markDownloading(next.videoId, now)
        return next.copy(state = DownloadState.DOWNLOADING, updatedAt = now)
    }

    @Query(
        "UPDATE downloads SET video_itag = :videoItag, video_mime = :videoMime, " +
            "video_bytes = :videoBytes, audio_itag = :audioItag, audio_mime = :audioMime, " +
            "audio_bytes = :audioBytes, audio_track = :audioTrack, updated_at = :now " +
            "WHERE video_id = :videoId AND state = 'DOWNLOADING'",
    )
    abstract suspend fun setFormats(
        videoId: String,
        videoItag: Int,
        videoMime: String,
        videoBytes: Long?,
        audioItag: Int?,
        audioMime: String?,
        audioBytes: Long?,
        audioTrack: String?,
        now: Instant,
    ): Int

    @Query(
        "UPDATE downloads SET video_itag = NULL, video_mime = NULL, video_bytes = NULL, " +
            "audio_itag = NULL, audio_mime = NULL, audio_bytes = NULL, audio_track = NULL, " +
            "downloaded_bytes = 0, " +
            "space_wait_bytes = CASE WHEN space_wait_bytes IS NULL THEN NULL ELSE 0 END, " +
            "updated_at = :now WHERE video_id = :videoId AND state = 'DOWNLOADING'",
    )
    abstract suspend fun forgetFormats(videoId: String, now: Instant): Int

    /**
     * Forgets the chosen formats and the bytes, before the files start again. A row that met the
     * limit during the wait for space keeps its mark, at 0 bytes, so its first new bytes end the
     * wait. A wait that stopped holding already, because a row wrote new bytes, ends first, in the
     * same transaction, so the reset to 0 can't make it hold again.
     */
    @Transaction
    open suspend fun clearFormats(videoId: String, now: Instant): Int {
        if (spaceWaitExists() && !spaceWaitHolds()) endSpaceWait()
        return forgetFormats(videoId, now)
    }

    @Query(
        "UPDATE downloads SET downloaded_bytes = :bytes, updated_at = :now " +
            "WHERE video_id = :videoId AND state = 'DOWNLOADING'",
    )
    abstract suspend fun setProgress(videoId: String, bytes: Long, now: Instant): Int

    /** Puts a running download back in the queue, with [youtubeTries] failed tries in a row. */
    @Query(
        "UPDATE downloads SET state = 'WAITING', youtube_tries = :youtubeTries, " +
            "updated_at = :now WHERE video_id = :videoId AND state = 'DOWNLOADING'",
    )
    abstract suspend fun backToWaiting(videoId: String, youtubeTries: Int, now: Instant): Int

    @Query(
        "UPDATE downloads SET state = 'FAILED', failure = :failure, updated_at = :now, " +
            "video_itag = CASE WHEN :keepBytes THEN video_itag END, " +
            "video_mime = CASE WHEN :keepBytes THEN video_mime END, " +
            "video_bytes = CASE WHEN :keepBytes THEN video_bytes END, " +
            "audio_itag = CASE WHEN :keepBytes THEN audio_itag END, " +
            "audio_mime = CASE WHEN :keepBytes THEN audio_mime END, " +
            "audio_bytes = CASE WHEN :keepBytes THEN audio_bytes END, " +
            "audio_track = CASE WHEN :keepBytes THEN audio_track END, " +
            "downloaded_bytes = CASE WHEN :keepBytes THEN downloaded_bytes ELSE 0 END " +
            "WHERE video_id = :videoId AND state = 'DOWNLOADING'",
    )
    abstract suspend fun markFailed(
        videoId: String,
        failure: DownloadFailure,
        keepBytes: Boolean,
        now: Instant,
    ): Int

    /**
     * Fails a running download for [failure]. Unless [keepBytes], it forgets the formats and the
     * bytes, because the files are deleted. A wait for space that stopped holding already ends
     * first, in the same transaction, so a reset to 0 bytes can't make it hold again.
     */
    @Transaction
    open suspend fun fail(
        videoId: String,
        failure: DownloadFailure,
        keepBytes: Boolean,
        now: Instant,
    ): Int {
        if (spaceWaitExists() && !spaceWaitHolds()) endSpaceWait()
        return markFailed(videoId, failure, keepBytes, now)
    }

    @Query(
        "UPDATE downloads SET state = 'DOWNLOADED', failure = NULL, youtube_tries = 0, " +
            "downloaded_bytes = :bytes, updated_at = :now " +
            "WHERE video_id = :videoId AND state = 'DOWNLOADING'",
    )
    abstract suspend fun markDownloaded(videoId: String, bytes: Long, now: Instant): Int

    @Query("SELECT by_app FROM downloads WHERE video_id = :videoId")
    abstract suspend fun byApp(videoId: String): Boolean?

    /**
     * Marks a running download done, with [bytes] on the phone. One of the app's own that finishes
     * got past the limit, so it ends the wait for space.
     */
    @Transaction
    open suspend fun finish(videoId: String, bytes: Long, now: Instant): Int {
        val changed = markDownloaded(videoId, bytes, now)
        if (changed > 0 && byApp(videoId) == true) endSpaceWait()
        return changed
    }

    @Query("SELECT * FROM downloads WHERE video_id = :videoId")
    abstract suspend fun queueRow(videoId: String): DownloadEntity?

    @Query("SELECT EXISTS (SELECT 1 FROM space_wait)")
    abstract suspend fun spaceWaitExists(): Boolean

    @Query("SELECT " + SPACE_WAIT_HOLDS) abstract suspend fun spaceWaitHolds(): Boolean

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertSpaceWait(wait: SpaceWaitEntity): Long

    @Query(DELETE_SPACE_WAIT) abstract suspend fun deleteSpaceWait(): Int

    @Query(CLEAR_SPACE_WAIT_BYTES) abstract suspend fun clearSpaceWaitBytes(): Int

    @Query(
        "UPDATE downloads SET space_wait_bytes = downloaded_bytes WHERE video_id = :videoId",
    )
    abstract suspend fun recordSpaceWaitBytes(videoId: String): Int

    @Query("SELECT " + SPACE_WAIT_UNDER_LIMIT)
    abstract suspend fun spaceWaitUnderLimit(limitBytes: Long?): Boolean

    @Query("UPDATE space_wait SET limit_bytes = :limitBytes WHERE limit_bytes IS NULL")
    abstract suspend fun recordSpaceWaitLimit(limitBytes: Long?): Int

    /** Ends the wait for space, if there is one, because room came back. */
    @Transaction
    open suspend fun endSpaceWait() {
        deleteSpaceWait()
        clearSpaceWaitBytes()
    }

    /**
     * Puts one of the app's running downloads back in the queue, with [youtubeTries] failed tries
     * in a row, because it met the limit of [limitBytes], null when the limit couldn't be read: the
     * wait for space. A wait that stopped holding ends first, judged before this row's bytes are
     * recorded, and so does one whose downloads met a lower limit than this one, which the user's
     * raise ended; a new one begins with this limit when none is left, and one that goes on records
     * it if it had none; then the row goes back to WAITING and records its bytes, so its new bytes
     * end the wait. A row that is no longer running, which the user paused meanwhile, changes
     * nothing, and one of the user's goes back like [backToWaiting], with no wait. Returns the
     * number of rows it put back.
     */
    @Transaction
    open suspend fun waitForSpace(
        videoId: String,
        youtubeTries: Int,
        limitBytes: Long?,
        now: Instant,
    ): Int {
        val row = queueRow(videoId)
        return when {
            row == null || row.state != DownloadState.DOWNLOADING -> 0
            !row.byApp -> backToWaiting(videoId, youtubeTries, now)
            else -> {
                val over = !spaceWaitHolds() || spaceWaitUnderLimit(limitBytes)
                if (spaceWaitExists() && over) endSpaceWait()
                if (spaceWaitExists()) {
                    recordSpaceWaitLimit(limitBytes)
                } else {
                    insertSpaceWait(SpaceWaitEntity(limitBytes = limitBytes))
                }
                backToWaiting(videoId, youtubeTries, now).also { recordSpaceWaitBytes(videoId) }
            }
        }
    }
}
