package io.github.dewfallapp.core.data.subtitles

import io.github.dewfallapp.core.database.SubtitleMatchRow
import io.github.dewfallapp.core.database.SubtitleSearchDao
import io.github.dewfallapp.core.model.ChannelId
import io.github.dewfallapp.core.model.SubtitleMoment
import io.github.dewfallapp.core.model.SubtitleSearchResults
import io.github.dewfallapp.core.model.SubtitleSearchVideo
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.core.model.matchRanges
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** The most lines a search returns, as the transcript-search spec says. */
internal const val MAX_SEARCH_LINES = 500

/**
 * Searches through [SubtitleSearchDao]. The query picks the lines in the order the index gives
 * them, the videos saved most recently first, and stops after one line more than the cap, so it
 * sorts no match. This class then sorts the lines it got: videos by their watch mark, newest first,
 * and each video's lines by start. See docs/architecture.md#searching-subtitles.
 */
internal class RoomSubtitleSearch @Inject constructor(private val dao: SubtitleSearchDao) :
    SubtitleSearch {
    override suspend fun search(query: String): SubtitleSearchResults {
        val match = subtitleMatch(query) ?: return SubtitleSearchResults.EMPTY
        val rows = dao.search(match, MAX_SEARCH_LINES + 1)
        val kept = rows.take(MAX_SEARCH_LINES)
        val videos =
            kept
                .groupBy { it.videoId }
                .values
                .map { lines -> videoOf(lines) }
                .sortedWith(
                    compareByDescending<SubtitleSearchVideo> { it.watchedAt }
                        .thenBy { it.videoId.value },
                )
        return SubtitleSearchResults(videos = videos, hasMore = rows.size > MAX_SEARCH_LINES)
    }

    override fun savedVideoIds(): Flow<Set<VideoId>> =
        dao.savedVideoIds().map { ids -> ids.mapTo(HashSet(), ::VideoId) }.distinctUntilChanged()

    override fun coveredVideoIds(): Flow<Set<VideoId>> =
        dao.coveredVideoIds().map { ids -> ids.mapTo(HashSet(), ::VideoId) }.distinctUntilChanged()

    /** One video's result from its matched [lines], which all share its details. */
    private fun videoOf(lines: List<SubtitleMatchRow>): SubtitleSearchVideo {
        val first = lines.first()
        return SubtitleSearchVideo(
            videoId = VideoId(first.videoId),
            title = first.title,
            channelId = first.channelId?.let(::ChannelId),
            channelName = first.channelName,
            duration = first.durationMs?.milliseconds,
            thumbnails = first.thumbnails,
            watchedAt = first.watchedAt,
            moments =
                lines.sortedWith(compareBy<SubtitleMatchRow> { it.startMs }.thenBy { it.id }).map {
                    row ->
                    SubtitleMoment(
                        lineId = row.id,
                        start = row.startMs.milliseconds,
                        end = row.endMs.milliseconds,
                        text = row.text,
                        matches = matchRanges(row.text, row.matchOffsets),
                    )
                },
        )
    }
}
