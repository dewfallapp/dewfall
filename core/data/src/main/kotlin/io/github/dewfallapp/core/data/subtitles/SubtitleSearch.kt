package io.github.dewfallapp.core.data.subtitles

import io.github.dewfallapp.core.model.SubtitleSearchResults
import io.github.dewfallapp.core.model.VideoId
import kotlinx.coroutines.flow.Flow

/**
 * Searches the saved subtitles of watched videos for what was said, on the phone only. See
 * openspec/specs/transcript-search/spec.md and docs/architecture.md#searching-subtitles.
 */
interface SubtitleSearch {
    /**
     * The saved lines of watched videos that hold every word of [query], grouped by video, newest
     * watched first, each video's lines by their start. At most 500 lines; when more matched,
     * [SubtitleSearchResults.hasMore] is true, and a screen must say so. A query with no letter or
     * digit finds nothing and reads nothing. Main-safe. Throws when the database fails. The query
     * and the results are user data: never log them, nor the message of what this throws, which may
     * hold the query. See ADR 0007.
     */
    suspend fun search(query: String): SubtitleSearchResults

    /**
     * The IDs of the videos whose subtitles are saved on the phone, watched or not, again whenever
     * that set changes, and never the same set twice in a row. The searchable mark of the video
     * rows and the video screen reads it. Main-safe. The Flow throws when the database fails. The
     * IDs are user data: never log them. See ADR 0007.
     */
    fun savedVideoIds(): Flow<Set<VideoId>>

    /**
     * The IDs of the videos that [search] covers: their subtitles are saved and they are marked
     * watched now. Again whenever that set changes, and never the same set twice in a row, so
     * playback's position writes send nothing. Search subtitles' count line reads it, and searches
     * again when it changes. Main-safe. The Flow throws when the database fails. The IDs are user
     * data: never log them. See ADR 0007.
     */
    fun coveredVideoIds(): Flow<Set<VideoId>>
}
