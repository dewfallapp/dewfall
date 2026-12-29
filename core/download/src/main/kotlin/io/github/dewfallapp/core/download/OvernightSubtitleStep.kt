package io.github.dewfallapp.core.download

import io.github.dewfallapp.core.logging.LogField
import io.github.dewfallapp.core.logging.Logger
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException

/**
 * Tries the waiting subtitle saves again, unless a subtitle save failed since the run started, when
 * [AppDownloads.subtitleFailures] was [failuresAtStart], because nothing from YouTube loads. A
 * failure is logged, and changes neither how the run ends nor its try. A stop is thrown on, and the
 * saves keep waiting.
 */
@Suppress("TooGenericExceptionCaught")
internal suspend fun retrySubtitles(downloads: AppDownloads, failuresAtStart: Int, log: Logger) {
    try {
        downloads.retrySubtitles(failuresAtStart)
    } catch (e: CancellationException) {
        log.info("Subtitle saves stopped")
        throw e
    } catch (e: Exception) {
        log.warn("Subtitle saves failed", error = e)
    }
}

/**
 * Deletes the subtitles that are old for the run that started at [runStart], and logs how many
 * videos' records went, never which, when any did. A failure is logged, and changes neither the
 * run's downloads, how it ends nor its try. A stop is thrown on; the delete is one statement, so it
 * leaves every video's subtitles whole.
 */
@Suppress("TooGenericExceptionCaught")
internal suspend fun deleteOldSubtitles(downloads: AppDownloads, runStart: Instant, log: Logger) {
    try {
        val deleted = downloads.deleteOldSubtitles(runStart)
        if (deleted > 0) log.info("Old subtitles deleted", LogField.count("videos", deleted))
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        log.warn("Old subtitles not deleted", error = e)
    }
}
