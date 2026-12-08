package io.github.dewfallapp.core.database

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.PrimaryKey

/**
 * The wait for space of the app's own downloads, when one began: at most one row, since [id] is
 * always 1. Its presence is the wait; whether the wait still holds also depends on the rows, as
 * [SPACE_WAIT_HOLDS] says. See the downloads spec and docs/architecture.md#the-wait-for-space.
 */
@Entity(tableName = "space_wait")
data class SpaceWaitEntity(
    @PrimaryKey val id: Int = 1,
    /** Whether the wait's notification was posted, so it posts once per wait. */
    val notified: Boolean = false,
)

/**
 * The wait for space as the screens and the notice read it. [exists] says the wait's row is there,
 * [holds] that the wait holds as well, and [videos] counts the app's downloads that wait or run.
 */
data class SpaceWaitRow(
    @ColumnInfo(name = "wait_exists") val exists: Boolean,
    val holds: Boolean,
    val notified: Boolean,
    val videos: Int,
)

/**
 * Whether the wait for space holds: its row exists, some download of the app's waits or runs, and
 * no download of the app's holds more bytes than it held when it met the limit during this wait.
 */
internal const val SPACE_WAIT_HOLDS =
    "(EXISTS (SELECT 1 FROM space_wait) " +
        "AND EXISTS (SELECT 1 FROM downloads WHERE by_app = 1 " +
        "AND state IN ('WAITING', 'DOWNLOADING')) " +
        "AND NOT EXISTS (SELECT 1 FROM downloads WHERE by_app = 1 " +
        "AND space_wait_bytes IS NOT NULL AND downloaded_bytes > space_wait_bytes))"

/** The query of [SpaceWaitRow]. */
internal const val SPACE_WAIT_QUERY =
    "SELECT EXISTS (SELECT 1 FROM space_wait) AS wait_exists, " +
        SPACE_WAIT_HOLDS +
        " AS holds, " +
        "COALESCE((SELECT notified FROM space_wait), 0) AS notified, " +
        "(SELECT COUNT(*) FROM downloads WHERE by_app = 1 " +
        "AND state IN ('WAITING', 'DOWNLOADING')) AS videos"

/** Deletes the wait's row. With [CLEAR_SPACE_WAIT_BYTES], in one transaction, it ends the wait. */
internal const val DELETE_SPACE_WAIT = "DELETE FROM space_wait"

/** Forgets every download's bytes of this wait. */
internal const val CLEAR_SPACE_WAIT_BYTES =
    "UPDATE downloads SET space_wait_bytes = NULL WHERE space_wait_bytes IS NOT NULL"
