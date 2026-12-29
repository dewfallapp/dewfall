package io.github.dewfallapp.core.data.subtitles

import io.github.dewfallapp.core.database.SubtitleExcerptDao
import io.github.dewfallapp.core.database.SubtitleExcerptRow
import io.github.dewfallapp.core.model.SubtitleExcerpt
import io.github.dewfallapp.core.model.SubtitleExcerptLine
import io.github.dewfallapp.core.model.VideoId
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** How many lines an excerpt has at most on each side of the match, as the spec says. */
internal const val LINES_EACH_SIDE = 3

/**
 * Reads the saved lines around a line that a search matched, on the phone only. See
 * openspec/specs/transcript-search/spec.md and docs/architecture.md#searching-subtitles.
 */
interface SubtitleExcerpts {
    /**
     * The saved line with [lineId] of the video with [videoId], with up to 3 lines before it and
     * after it, or null when that line is no longer saved. Again whenever the answer changes, and
     * never the same answer twice in a row. Main-safe. The Flow throws when the database fails. The
     * lines and the details are user data: never log them. See ADR 0007.
     */
    fun around(videoId: VideoId, lineId: Long): Flow<SubtitleExcerpt?>
}

/** Reads through [SubtitleExcerptDao], and drops the repeats that playback's writes cause. */
internal class RoomSubtitleExcerpts @Inject constructor(private val dao: SubtitleExcerptDao) :
    SubtitleExcerpts {
    override fun around(videoId: VideoId, lineId: Long): Flow<SubtitleExcerpt?> =
        dao.around(videoId.value, lineId, LINES_EACH_SIDE).map(::excerptOf).distinctUntilChanged()
}

/** The excerpt that [rows] hold, whose rows share the video's details, or null for no row. */
private fun excerptOf(rows: List<SubtitleExcerptRow>): SubtitleExcerpt? {
    val first = rows.firstOrNull() ?: return null
    return SubtitleExcerpt(
        title = first.title,
        channelName = first.channelName,
        watchedAt = first.watchedAt,
        lines = rows.map { SubtitleExcerptLine(it.id, it.startMs.milliseconds, it.text) },
    )
}
