package io.github.dewfallapp.core.database

import androidx.room3.ColumnInfo
import androidx.room3.Dao
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import androidx.room3.Transaction
import kotlin.time.Instant

/**
 * A subscription as the export carries it: the channel's ID, name and time of subscribing. User
 * data, and so is toString, so never log a row. See ADR 0007.
 */
data class SubscriptionRow(
    val id: String,
    val name: String,
    @ColumnInfo(name = "subscribed_at") val subscribedAt: Instant,
)

/**
 * The rows that the export carries, read at one moment, and that an import merges. Every row is
 * user data, and so is toString, so never log it. See the data-export spec and
 * docs/architecture.md#the-export-and-import.
 */
data class UserDataRows(
    val subscriptions: List<SubscriptionRow>,
    val watchStates: List<WatchStateEntity>,
    val kept: List<KeptVideoEntity>,
    /** The IDs of the videos that had a download, as the export carries them. */
    val hadDownload: List<String>,
)

/**
 * The export's read and the import's merge. Every function is main-safe: Room runs the queries on
 * its own context. Each runs in one transaction, so the export reads one moment, and an import
 * changes all of its rows or none. A merge never deletes a row, and merging the same rows again
 * changes nothing. No statement binds more than a few values or uses UPSERT, which Android 10's
 * SQLite lacks. See docs/architecture.md#the-export-and-import.
 */
// A transaction may call only its own DAO's queries, so the export's reads and the merge's
// one-row writes all sit here.
@Suppress("TooManyFunctions")
@Dao
abstract class UserDataDao {
    @Query("SELECT id, name, subscribed_at FROM channels ORDER BY subscribed_at, id")
    protected abstract suspend fun subscriptions(): List<SubscriptionRow>

    @Query("SELECT * FROM watch_state ORDER BY video_id")
    protected abstract suspend fun watchStates(): List<WatchStateEntity>

    @Query("SELECT * FROM kept_videos ORDER BY video_id")
    protected abstract suspend fun kept(): List<KeptVideoEntity>

    /**
     * The videos that had a download, except those whose download is on the phone, waits or runs,
     * so a phone that imports the export may download them again by itself. A paused or failed
     * download stays in the list, because the app doesn't start those by itself either. See the
     * data-export spec's "The export leaves out what belongs to the phone".
     */
    @Query(
        "SELECT video_id FROM download_history WHERE video_id NOT IN " +
            "(SELECT video_id FROM downloads " +
            "WHERE state IN ('DOWNLOADED', 'WAITING', 'DOWNLOADING')) " +
            "ORDER BY video_id",
    )
    protected abstract suspend fun hadDownload(): List<String>

    /** Every row that the export carries, as they are at one moment. */
    @Transaction
    open suspend fun snapshot(): UserDataRows =
        UserDataRows(
            subscriptions = subscriptions(),
            watchStates = watchStates(),
            kept = kept(),
            hadDownload = hadDownload(),
        )

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun insertChannelIfMissing(channel: ChannelEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun insertWatchStateIfMissing(state: WatchStateEntity)

    @Query(
        "UPDATE watch_state SET position_ms = :positionMs, watched_at = :watchedAt, " +
            "updated_at = :updatedAt WHERE video_id = :videoId AND updated_at < :updatedAt",
    )
    protected abstract suspend fun replaceWatchStateIfOlder(
        videoId: String,
        positionMs: Long,
        watchedAt: Instant?,
        updatedAt: Instant,
    )

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun insertKeepIfMissing(keep: KeptVideoEntity)

    @Query(
        "UPDATE kept_videos SET kept_at = :keptAt WHERE video_id = :videoId AND kept_at > :keptAt",
    )
    protected abstract suspend fun keepEarlier(videoId: String, keptAt: Instant)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun insertHistoryIfMissing(row: DownloadHistoryEntity)

    /**
     * Adds [rows] to the phone's rows and removes nothing. A channel that isn't subscribed is
     * subscribed with its name and time, and no description, avatars or picture until a check saves
     * them; a subscribed one keeps its row. Of two watch states of a video, the one whose last
     * change is later wins, and the phone's on a tie. A video kept on both keeps the earlier time.
     * The videos that had a download gain the rows'. All of it runs in one transaction.
     */
    @Transaction
    open suspend fun merge(rows: UserDataRows) {
        for (channel in rows.subscriptions) {
            insertChannelIfMissing(
                ChannelEntity(
                    id = channel.id,
                    name = channel.name,
                    description = "",
                    avatars = emptyList(),
                    subscribedAt = channel.subscribedAt,
                ),
            )
        }
        for (state in rows.watchStates) {
            insertWatchStateIfMissing(state)
            replaceWatchStateIfOlder(
                videoId = state.videoId,
                positionMs = state.positionMs,
                watchedAt = state.watchedAt,
                updatedAt = state.updatedAt,
            )
        }
        for (keep in rows.kept) {
            insertKeepIfMissing(keep)
            keepEarlier(keep.videoId, keep.keptAt)
        }
        for (videoId in rows.hadDownload) {
            insertHistoryIfMissing(DownloadHistoryEntity(videoId))
        }
    }
}
