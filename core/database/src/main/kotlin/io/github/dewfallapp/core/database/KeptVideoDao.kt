package io.github.dewfallapp.core.database

import androidx.room3.ColumnInfo
import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.PrimaryKey
import androidx.room3.Query
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow

/**
 * A video the user marked "keep", so the cleanup never deletes it. See ADR 0005 and
 * openspec/specs/cleanup/spec.md. A row exists only while the video is kept. It has no foreign key,
 * so any video ID can be kept, whether or not the video, its channel or its download is saved, and
 * removing a download or unsubscribing never touches it. The ID and the time are user data, and so
 * is toString, so never log a row. See ADR 0007.
 */
@Entity(tableName = "kept_videos")
data class KeptVideoEntity(
    @PrimaryKey @ColumnInfo(name = "video_id") val videoId: String,
    /** When the video was kept. Keeping it again keeps this first time. */
    @ColumnInfo(name = "kept_at") val keptAt: Instant,
)

/**
 * The videos the user keeps. Every function is main-safe: Room runs the queries on its own context.
 * Cleanup skips a video whose ID has a row, and the data export writes every row with its time. See
 * docs/architecture.md#database-tables.
 */
@Dao
abstract class KeptVideoDao {
    /** Whether the video with [videoId] is kept. */
    @Query("SELECT EXISTS(SELECT 1 FROM kept_videos WHERE video_id = :videoId)")
    abstract fun isKept(videoId: String): Flow<Boolean>

    /** The IDs of every kept video, in no order. */
    @Query("SELECT video_id FROM kept_videos") abstract fun keptIds(): Flow<List<String>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun insertIfMissing(row: KeptVideoEntity)

    /**
     * Keeps the video with [videoId] since [now], or keeps the first time if it is already kept.
     */
    open suspend fun keep(videoId: String, now: Instant) {
        insertIfMissing(KeptVideoEntity(videoId = videoId, keptAt = now))
    }

    /** Clears the mark of the video with [videoId]. A video that isn't kept stays as it is. */
    @Query("DELETE FROM kept_videos WHERE video_id = :videoId")
    abstract suspend fun clear(videoId: String)
}
