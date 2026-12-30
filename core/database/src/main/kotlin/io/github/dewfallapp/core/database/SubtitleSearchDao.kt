package io.github.dewfallapp.core.database

import androidx.room3.ColumnInfo
import androidx.room3.Dao
import androidx.room3.Entity
import androidx.room3.Fts4
import androidx.room3.FtsOptions
import androidx.room3.PrimaryKey
import androidx.room3.Query
import io.github.dewfallapp.core.model.Thumbnail
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow

/**
 * The full-text index over the text of [SubtitleLineEntity]. It keeps only the index and reads the
 * text from `subtitle_lines`, its content table, and the triggers that Room writes on that table
 * keep it in step with every insert, update and delete there. Nothing writes to it directly. The
 * `unicode61` tokenizer folds case for the case pairs of Unicode 6.1, and with
 * `remove_diacritics=1` it ignores a single accent on a Latin letter. [WORD_MARKS_ARGUMENT] keeps
 * vowel signs and other marks inside their word. See docs/architecture.md#searching-subtitles.
 */
@Fts4(
    contentEntity = SubtitleLineEntity::class,
    tokenizer = FtsOptions.TOKENIZER_UNICODE61,
    tokenizerArgs = ["remove_diacritics=1", WORD_MARKS_ARGUMENT],
)
@Entity(tableName = "subtitle_lines_fts")
data class SubtitleLineFtsEntity(
    /** The rowid of the line in `subtitle_lines`. */
    @PrimaryKey @ColumnInfo(name = "rowid") val rowid: Long,
    val text: String,
)

/**
 * One saved line that a search matched, with its video's details and watch mark. The text, the ID,
 * the details and the offsets are user data, and so is toString, so never log a row. See ADR 0007.
 */
data class SubtitleMatchRow(
    /** The line's rowid in `subtitle_lines`. */
    val id: Long,
    @ColumnInfo(name = "video_id") val videoId: String,
    @ColumnInfo(name = "start_ms") val startMs: Long,
    @ColumnInfo(name = "end_ms") val endMs: Long,
    val text: String,
    /**
     * SQLite's offsets() of the match: four numbers per matched token, separated by spaces, the
     * last two the token's byte offset and byte length in the UTF-8 text.
     */
    @ColumnInfo(name = "match_offsets") val matchOffsets: String,
    val title: String?,
    @ColumnInfo(name = "channel_id") val channelId: String?,
    @ColumnInfo(name = "channel_name") val channelName: String?,
    @ColumnInfo(name = "duration_ms") val durationMs: Long?,
    val thumbnails: List<Thumbnail>,
    @ColumnInfo(name = "watched_at") val watchedAt: Instant,
)

/**
 * The search's SQL, with the match expression as `:match` and the limit as `:limit`. Its tests also
 * read its query plan, which must have no sort: FTS4 gives the rows in rowid order itself.
 */
internal const val SEARCH_QUERY =
    "SELECT l.id, l.video_id, l.start_ms, l.end_ms, l.text, " +
        "offsets(subtitle_lines_fts) AS match_offsets, " +
        "v.title, v.channel_id, v.channel_name, v.duration_ms, v.thumbnails, w.watched_at " +
        "FROM subtitle_lines_fts " +
        "JOIN subtitle_lines l ON l.id = subtitle_lines_fts.rowid " +
        "JOIN video_subtitles v ON v.video_id = l.video_id " +
        "JOIN watch_state w ON w.video_id = l.video_id " +
        "WHERE subtitle_lines_fts MATCH :match " +
        "AND v.state = 'SAVED' " +
        "AND w.watched_at IS NOT NULL " +
        "AND NOT (substr(trim(l.text), 1, 1) = '[' " +
        "AND instr(trim(l.text), ']') = length(trim(l.text))) " +
        "ORDER BY subtitle_lines_fts.rowid DESC " +
        "LIMIT :limit"

/**
 * The search of saved subtitles. See openspec/specs/transcript-search/spec.md and
 * docs/architecture.md#searching-subtitles.
 */
@Dao
abstract class SubtitleSearchDao {
    /**
     * The saved lines that [match], a full-text match expression, finds, of videos whose subtitles
     * are saved and that are marked watched, leaving out a line that is only one sound label in
     * square brackets. At most [limit] rows, the largest rowids first, which is the videos saved
     * most recently first. Main-safe: Room runs it on its own context.
     */
    @Query(SEARCH_QUERY)
    abstract suspend fun search(match: String, limit: Int): List<SubtitleMatchRow>

    /**
     * The IDs of the videos whose subtitles are saved, watched or not, in no order, again after
     * every write to `video_subtitles`. It reads no other table, so playback, which writes
     * `watch_state`, never runs it again. The searchable mark of the video rows and the video
     * screen reads it. See docs/architecture.md#searching-subtitles.
     */
    @Query("SELECT video_id FROM video_subtitles WHERE state = 'SAVED'")
    abstract fun savedVideoIds(): Flow<List<String>>

    /**
     * The IDs of the videos that a search covers: their subtitles are saved and they are marked
     * watched now. In no order, again after every write to `video_subtitles` or `watch_state`, so
     * also while a video plays and its position is written. Search subtitles' count line reads it,
     * and searches again when the set changes. See docs/architecture.md#searching-subtitles.
     */
    @Query(
        "SELECT s.video_id FROM video_subtitles AS s " +
            "JOIN watch_state AS w ON w.video_id = s.video_id " +
            "WHERE s.state = 'SAVED' AND w.watched_at IS NOT NULL",
    )
    abstract fun coveredVideoIds(): Flow<List<String>>
}
