package io.github.dewfallapp.core.database

import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction
import io.github.dewfallapp.core.model.DownloadFailure
import io.github.dewfallapp.core.model.VideoKind
import kotlin.time.Instant

/**
 * The `downloads` table's queries that tell the user's downloads from the app's own, which the
 * overnight work queued by itself (`by_app`): the app's queue and claim, the user's reset and the
 * Stop's pause, which leave the app's rows alone, and the removal of the app's rows that left the
 * inbox. Every function is main-safe: Room runs the queries on its own context. See the
 * background-sync spec and docs/architecture.md#downloads-and-cleanup.
 */
// A DAO is the list of its table's queries, and a transaction may call only its own DAO's, so the
// wait for space's queries sit in each DAO that ends it.
@Suppress("TooManyFunctions")
@Dao
abstract class AppDownloadDao {
    /**
     * Puts back in the queue every download of the user's that a process which ended left as
     * running, and leaves the app's own, which an app's run may be downloading.
     */
    @Query(
        "UPDATE downloads SET state = 'WAITING', updated_at = :now " +
            "WHERE state = 'DOWNLOADING' AND by_app = 0",
    )
    abstract suspend fun resetUserDownloading(now: Instant): Int

    /**
     * Pauses every download of the user's that waits or runs, after the user stopped the app. The
     * app's own downloads stay as they are, for its next overnight run.
     */
    @Query(
        "UPDATE downloads SET state = 'PAUSED', updated_at = :now " +
            "WHERE state IN ('WAITING', 'DOWNLOADING') AND by_app = 0",
    )
    abstract suspend fun pauseQueued(now: Instant): Int

    /**
     * The app's own next waiting download: the newest publish time first, whichever night queued
     * it, and a video with no time last, as SQLite sorts NULL below every value.
     */
    @Query(
        "SELECT * FROM downloads WHERE state = 'WAITING' AND by_app = 1 " +
            "ORDER BY published_at DESC, requested_at, rowid LIMIT 1",
    )
    abstract suspend fun nextAppWaiting(): DownloadEntity?

    @Query(
        "UPDATE downloads SET state = 'DOWNLOADING', updated_at = :now " +
            "WHERE video_id = :videoId AND state = 'WAITING' AND by_app = 1",
    )
    abstract suspend fun markAppDownloading(videoId: String, now: Instant): Int

    /** The app's own next waiting download, now marked as running, or null when none waits. */
    @Transaction
    open suspend fun claimNextForApp(now: Instant): DownloadEntity? {
        val next = nextAppWaiting() ?: return null
        markAppDownloading(next.videoId, now)
        return next.copy(state = DownloadState.DOWNLOADING, updatedAt = now)
    }

    /**
     * The inbox's [video] kind videos that never had a download, which the app queues by itself, in
     * the inbox's order, newest first. See the background-sync spec.
     */
    @Query(
        "SELECT v.* " +
            INBOX_FROM +
            " WHERE " +
            INBOX_WHERE +
            " AND v.id NOT IN (SELECT video_id FROM download_history)" +
            " AND v.id NOT IN (SELECT video_id FROM downloads)" +
            " ORDER BY " +
            INBOX_ORDER,
    )
    abstract suspend fun appCandidates(video: VideoKind): List<VideoEntity>

    /**
     * How many of the app's own downloads wait or run, for the progress notification's total. See
     * the downloads spec's "A notification shows the progress of the app's own downloads".
     */
    @Query(
        "SELECT COUNT(*) FROM downloads WHERE state IN ('WAITING', 'DOWNLOADING') AND by_app = 1",
    )
    abstract suspend fun countAppQueued(): Int

    /** Why the video's download failed, or null when it isn't FAILED. */
    @Query("SELECT failure FROM downloads WHERE video_id = :videoId AND state = 'FAILED'")
    abstract suspend fun failureOf(videoId: String): DownloadFailure?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertAppRows(rows: List<DownloadEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun insertHistory(rows: List<DownloadHistoryEntity>): List<Long>

    @Query("SELECT EXISTS (SELECT 1 FROM space_wait) AND NOT " + SPACE_WAIT_HOLDS)
    abstract suspend fun spaceWaitIsOver(): Boolean

    @Query(DELETE_SPACE_WAIT) abstract suspend fun deleteSpaceWait(): Int

    @Query(CLEAR_SPACE_WAIT_BYTES) abstract suspend fun clearSpaceWaitBytes(): Int

    /**
     * Queues the app's [rows], which [appCandidates] chose, and records each in `download_history`,
     * in one transaction. A row whose video had a download in between, which put it in the history,
     * or still has one, is left out, since [appCandidates] read outside this transaction. A wait
     * for space whose row is left but which no longer holds ends first, so the new rows never bring
     * it back. Returns how many it queued.
     */
    @Transaction
    open suspend fun queueForApp(rows: List<DownloadEntity>): Int {
        if (spaceWaitIsOver()) {
            deleteSpaceWait()
            clearSpaceWaitBytes()
        }
        val history = insertHistory(rows.map { DownloadHistoryEntity(it.videoId) })
        val fresh = rows.zip(history).filter { (_, id) -> id != -1L }.map { it.first }
        return insertAppRows(fresh).count { it != -1L }
    }

    @Query(
        "SELECT EXISTS (SELECT 1 FROM downloads WHERE " + LEFT_INBOX + " AND downloaded_bytes > 0)",
    )
    abstract suspend fun leftInboxHoldsBytes(video: VideoKind): Boolean

    @Query("DELETE FROM downloads WHERE " + LEFT_INBOX)
    abstract suspend fun deleteLeftInbox(video: VideoKind): Int

    /**
     * Deletes the app's own waiting downloads whose video the inbox no longer shows and that the
     * user doesn't keep, such as after an unsubscribe or a watched mark. Their history rows stay,
     * so the app never queues them again, and the run's next sweep of the download folders deletes
     * their bytes. Paused and failed rows stay. One that held bytes frees room, so it ends the wait
     * for space, in the same transaction. Returns how many it deleted.
     */
    @Transaction
    open suspend fun removeLeftInbox(video: VideoKind): Int {
        val freesRoom = leftInboxHoldsBytes(video)
        val deleted = deleteLeftInbox(video)
        if (freesRoom) {
            deleteSpaceWait()
            clearSpaceWaitBytes()
        }
        return deleted
    }

    private companion object {
        /** The app's own waiting downloads that left the inbox and that the user doesn't keep. */
        const val LEFT_INBOX =
            "by_app = 1 AND state = 'WAITING' " +
                "AND video_id NOT IN (SELECT video_id FROM kept_videos) " +
                "AND video_id NOT IN (SELECT v.id " +
                INBOX_FROM +
                " WHERE " +
                INBOX_WHERE +
                ")"
    }
}
