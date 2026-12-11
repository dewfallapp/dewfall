package io.github.dewfallapp.core.database

import androidx.room3.ColumnInfo
import androidx.room3.Entity
import androidx.room3.PrimaryKey

/**
 * The wait for space of the app's own downloads, when one began: at most one row, because the only
 * insert, in DownloadQueueDao's `waitForSpace`, runs in a transaction and only when no row exists.
 * Its presence is the wait; whether the wait still holds also depends on the rows, as
 * [SPACE_WAIT_HOLDS] says, and on the storage limit, as docs/architecture.md#the-wait-for-space
 * says. See the downloads spec.
 */
@Entity(tableName = "space_wait")
data class SpaceWaitEntity(
    /**
     * The wait's number. AUTOINCREMENT, Room's default for a generated key, never gives an ID
     * twice, even after the row is deleted, so a write meant for one wait never lands on the next.
     */
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Whether the wait's notification was posted, so it posts once per wait. */
    val notified: Boolean = false,
    /**
     * The highest storage limit, in bytes, that a try of the app's met during the wait, or null
     * while every such try met a limit that couldn't be read. A limit above it ends the wait.
     */
    @ColumnInfo(name = "limit_bytes") val limitBytes: Long? = null,
)

/**
 * The wait for space as the screens and the notice read it. [exists] says the wait's row is there,
 * [holds] that the wait holds as well by the rows, and [videos] counts the app's downloads that
 * wait or run. [id] and [limitBytes] are the row's, null while there is none. Whether the limit now
 * ends the wait is for the caller, which reads the limit.
 */
data class SpaceWaitRow(
    @ColumnInfo(name = "wait_exists") val exists: Boolean,
    val holds: Boolean,
    val notified: Boolean,
    val videos: Int,
    val id: Long? = null,
    @ColumnInfo(name = "limit_bytes") val limitBytes: Long? = null,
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
        "AND state IN ('WAITING', 'DOWNLOADING')) AS videos, " +
        "(SELECT id FROM space_wait) AS id, " +
        "(SELECT limit_bytes FROM space_wait) AS limit_bytes"

/**
 * Whether the wait's row says a limit of `:limitBytes` bytes ends it: its `limit_bytes` is known
 * and below it. Null for no limit read, which ends nothing.
 */
internal const val SPACE_WAIT_UNDER_LIMIT =
    "EXISTS (SELECT 1 FROM space_wait WHERE limit_bytes IS NOT NULL " +
        "AND :limitBytes IS NOT NULL AND limit_bytes < :limitBytes)"

/** Deletes the wait's row. With [CLEAR_SPACE_WAIT_BYTES], in one transaction, it ends the wait. */
internal const val DELETE_SPACE_WAIT = "DELETE FROM space_wait"

/** Forgets every download's bytes of this wait. */
internal const val CLEAR_SPACE_WAIT_BYTES =
    "UPDATE downloads SET space_wait_bytes = NULL WHERE space_wait_bytes IS NOT NULL"
