package io.github.dewfallapp.core.data.keep

import io.github.dewfallapp.core.model.VideoId
import kotlinx.coroutines.flow.Flow

/**
 * The videos the user marked "keep", which the cleanup never deletes. It works for any video ID,
 * whether or not the video is downloaded or its channel is subscribed. See
 * openspec/specs/cleanup/spec.md and docs/architecture.md#the-database-repositories.
 *
 * Main-safe. The Flows come from the database, so they emit again after every change. A write
 * finishes even when the caller's coroutine is cancelled while it runs. The IDs are user data, so
 * never log them.
 */
interface KeptVideosRepository {
    /** Whether the video with [videoId] is kept. */
    fun isKept(videoId: VideoId): Flow<Boolean>

    /** The IDs of every kept video. */
    fun keptIds(): Flow<Set<VideoId>>

    /** Keeps the video with [videoId] from now, or keeps the first time if it is already kept. */
    suspend fun keep(videoId: VideoId)

    /** Clears the mark of the video with [videoId]. */
    suspend fun clear(videoId: VideoId)
}
