package io.github.dewfallapp.core.database

import androidx.room3.Dao
import androidx.room3.Query
import androidx.room3.Transaction
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow

/**
 * The `downloads` table's queries for cleanup, which deletes finished downloads by the cleanup
 * settings: the rows that are due, their delete in one transaction, and the watched ones that
 * "Right away" watches. Every function is main-safe: Room runs the queries on its own context. See
 * the cleanup spec and docs/architecture.md#cleanup.
 */
@Dao
abstract class CleanupDao {
    /**
     * The finished downloads that cleanup may delete, as the cleanup spec says. A watched one,
     * whose mark is at or after its request, goes when the mark is at or before [watchedBefore]. An
     * unwatched one, or one marked before its request, which the user downloaded again, goes when
     * it finished at or before [unwatchedBefore] and its watch state didn't change after that. A
     * null cutoff turns its rule off. A kept video, and the video [held] by the player, never go.
     */
    @Query(
        "SELECT downloads.* FROM downloads " +
            "LEFT JOIN watch_state ON watch_state.video_id = downloads.video_id " +
            "WHERE downloads.state = 'DOWNLOADED' " +
            "AND downloads.video_id NOT IN (SELECT video_id FROM kept_videos) " +
            "AND (:held IS NULL OR downloads.video_id <> :held) " +
            "AND ((watch_state.watched_at >= downloads.requested_at " +
            "AND watch_state.watched_at <= :watchedBefore) " +
            "OR ((watch_state.watched_at IS NULL " +
            "OR watch_state.watched_at < downloads.requested_at) " +
            "AND downloads.updated_at <= :unwatchedBefore " +
            "AND (watch_state.updated_at IS NULL OR watch_state.updated_at <= :unwatchedBefore)))",
    )
    abstract suspend fun cleanupCandidates(
        watchedBefore: Instant?,
        unwatchedBefore: Instant?,
        held: String?,
    ): List<DownloadEntity>

    @Query("DELETE FROM downloads WHERE state = 'DOWNLOADED' AND video_id IN (:videoIds)")
    abstract suspend fun deleteDownloaded(videoIds: List<String>): Int

    @Query(DELETE_SPACE_WAIT) abstract suspend fun deleteSpaceWait(): Int

    @Query(CLEAR_SPACE_WAIT_BYTES) abstract suspend fun clearSpaceWaitBytes(): Int

    /**
     * Deletes the rows [cleanupCandidates] returns and returns them, so the caller can delete their
     * folders. One transaction, so a Keep, an unmark or a new download lands either before all of
     * it or after. A deleted download frees room, so deleting any ends the wait for space, as
     * DownloadDao.remove does.
     */
    @Transaction
    open suspend fun removeForCleanup(
        watchedBefore: Instant?,
        unwatchedBefore: Instant?,
        held: String?,
    ): List<DownloadEntity> {
        val rows = cleanupCandidates(watchedBefore, unwatchedBefore, held)
        var deleted = 0
        // Android 10's SQLite takes at most 999 arguments in one statement.
        for (chunk in rows.map { it.videoId }.chunked(DELETE_CHUNK)) {
            deleted += deleteDownloaded(chunk)
        }
        if (deleted > 0) {
            deleteSpaceWait()
            clearSpaceWaitBytes()
        }
        return rows
    }

    /**
     * The IDs of the finished downloads that aren't kept and were marked watched at or after their
     * request, in ID order, for "Right away" cleanup to watch.
     */
    @Query(
        "SELECT downloads.video_id FROM downloads " +
            "JOIN watch_state ON watch_state.video_id = downloads.video_id " +
            "WHERE downloads.state = 'DOWNLOADED' " +
            "AND watch_state.watched_at >= downloads.requested_at " +
            "AND downloads.video_id NOT IN (SELECT video_id FROM kept_videos) " +
            "ORDER BY downloads.video_id",
    )
    abstract fun watchedFinishedIds(): Flow<List<String>>

    private companion object {
        const val DELETE_CHUNK = 500
    }
}
