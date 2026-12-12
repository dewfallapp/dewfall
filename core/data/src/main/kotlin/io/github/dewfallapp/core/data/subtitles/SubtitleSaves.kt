package io.github.dewfallapp.core.data.subtitles

import io.github.dewfallapp.core.model.VideoId

/**
 * Saves a video's subtitles on the phone, so later searches can find what was said in it. See
 * openspec/changes/save-subtitles/specs/transcript-search/spec.md and
 * docs/architecture.md#saving-subtitles.
 */
interface SubtitleSaves {
    /**
     * Asks for a save of the subtitles of the video with [videoId], which was just marked watched.
     * Returns once the save is recorded as waiting, and tries it in the app-wide scope, unless the
     * subtitles are already saved. Never throws, except CancellationException: a failure is logged,
     * and a save that fails waits for the overnight work.
     */
    suspend fun afterWatched(videoId: VideoId)
}
