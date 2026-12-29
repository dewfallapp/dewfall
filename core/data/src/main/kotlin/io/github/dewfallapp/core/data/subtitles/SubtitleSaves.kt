package io.github.dewfallapp.core.data.subtitles

import io.github.dewfallapp.core.model.VideoId

/**
 * Saves a video's subtitles on the phone, so later searches can find what was said in it. See
 * openspec/specs/transcript-search/spec.md and docs/architecture.md#saving-subtitles.
 */
interface SubtitleSaves {
    /**
     * Asks for a save of the subtitles of the video with [videoId], which was just marked watched.
     * Returns once the save is recorded as waiting, and tries it in the app-wide scope, unless the
     * subtitles are already saved. Never throws, except CancellationException: a failure is logged,
     * and a save that fails waits for the overnight work.
     */
    suspend fun afterWatched(videoId: VideoId)

    /**
     * Records a save of the subtitles of the video with [videoId], whose download just finished, as
     * waiting, unless they are already saved, so the overnight work tries it even when the job ends
     * before [afterDownload] runs. Call it in the same non-cancellable block as the write that
     * finishes the download. Sends nothing, and never throws, except CancellationException: a
     * failure is logged.
     */
    suspend fun recordDownload(videoId: VideoId)

    /**
     * Saves the subtitles of the video with [videoId], whose download just finished, unless they
     * are already saved, and returns once the try ends, so the download's job keeps the process
     * alive while it runs. Never throws, except CancellationException, which leaves the save
     * waiting: a failure is logged, and a save that fails waits for the overnight work.
     */
    suspend fun afterDownload(videoId: VideoId)

    /**
     * How many tries of any save, whoever asked for it, failed because nothing from YouTube loads:
     * no connection, its bot check, or an answer the YouTube layer can't read. It counts in memory,
     * from 0 at each start of the process, so it only means something next to an earlier value from
     * the same process.
     */
    fun youTubeFailures(): Int

    /**
     * Tries each waiting save with fewer than 6 tries again, the one tried longest ago first. It
     * starts no try once [youTubeFailures] differs from [failuresAtStart], its value when the
     * overnight run started. So it sends nothing after another save failed that way during the run,
     * and stops at its own first try that does. The saves it doesn't try keep waiting, with their
     * tries unchanged. A save that stopped waiting, or reached its 6 tries, while an earlier try
     * ran is left as it is. The overnight work calls it after its downloads. Throws when the
     * database fails, so the caller logs it.
     */
    suspend fun retryWaiting(failuresAtStart: Int)
}
