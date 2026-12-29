package io.github.dewfallapp.core.database

import androidx.room3.ColumnInfo
import androidx.room3.Dao
import androidx.room3.Query
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow

/**
 * One saved line around a match, with its video's details and watch mark, which every row of one
 * answer shares. The text and the details are user data, and so is toString, so never log a row.
 * See ADR 0007.
 */
data class SubtitleExcerptRow(
    /** The line's rowid in `subtitle_lines`. */
    val id: Long,
    @ColumnInfo(name = "start_ms") val startMs: Long,
    val text: String,
    val title: String?,
    @ColumnInfo(name = "channel_name") val channelName: String?,
    /** When the video was marked watched, or null when it isn't marked watched now. */
    @ColumnInfo(name = "watched_at") val watchedAt: Instant?,
)

/**
 * The excerpt's SQL. `m` is the match, or no row when the line isn't saved for the video, and then
 * neither side has a line. Each side walks the index on (`video_id`, `start_ms`), whose entries
 * also hold the rowid, away from the match and stops at its limit, so it doesn't read the rest of
 * the video. Lines that start together with the match are the exception: the comparison of ids
 * filters them after the index found them, so a side can walk all of them. Its tests read its query
 * plan.
 */
internal const val EXCERPT_QUERY =
    "WITH m AS (SELECT id, video_id, start_ms FROM subtitle_lines " +
        "WHERE id = :lineId AND video_id = :videoId) " +
        "SELECT l.id, l.start_ms, l.text, v.title, v.channel_name, w.watched_at " +
        "FROM subtitle_lines AS l " +
        "JOIN video_subtitles AS v ON v.video_id = l.video_id " +
        "LEFT JOIN watch_state AS w ON w.video_id = l.video_id " +
        "WHERE l.id IN (" +
        "SELECT id FROM m " +
        "UNION ALL SELECT id FROM (SELECT b.id FROM subtitle_lines AS b " +
        "WHERE b.video_id = (SELECT video_id FROM m) " +
        "AND b.start_ms <= (SELECT start_ms FROM m) " +
        "AND (b.start_ms < (SELECT start_ms FROM m) OR b.id < (SELECT id FROM m)) " +
        "ORDER BY b.start_ms DESC, b.id DESC LIMIT :each) " +
        "UNION ALL SELECT id FROM (SELECT a.id FROM subtitle_lines AS a " +
        "WHERE a.video_id = (SELECT video_id FROM m) " +
        "AND a.start_ms >= (SELECT start_ms FROM m) " +
        "AND (a.start_ms > (SELECT start_ms FROM m) OR a.id > (SELECT id FROM m)) " +
        "ORDER BY a.start_ms, a.id LIMIT :each)" +
        ") ORDER BY l.start_ms, l.id"

/**
 * The saved lines around a line that a search matched. See openspec/specs/transcript-search/spec.md
 * and docs/architecture.md#searching-subtitles.
 */
@Dao
interface SubtitleExcerptDao {
    /**
     * The line with [lineId] of the video with [videoId], with up to [each] saved lines before it
     * and after it, by their start, and lines that start together in the order they were saved. No
     * row when the video has no saved line with that ID. Again after every write to the lines, the
     * videos' subtitles or `watch_state`, so also while a video plays and its position is written.
     */
    @Query(EXCERPT_QUERY)
    fun around(videoId: String, lineId: Long, each: Int): Flow<List<SubtitleExcerptRow>>
}
