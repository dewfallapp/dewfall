package io.github.dewfallapp.core.download

import io.github.dewfallapp.core.logging.Logger
import kotlinx.coroutines.CancellationException

/**
 * Tries the waiting subtitle saves again. A failure is logged, and changes neither how the run ends
 * nor its try. A stop is thrown on, and the saves keep waiting.
 */
@Suppress("TooGenericExceptionCaught")
internal suspend fun retrySubtitles(downloads: AppDownloads, log: Logger) {
    try {
        downloads.retrySubtitles()
    } catch (e: CancellationException) {
        log.info("Subtitle saves stopped")
        throw e
    } catch (e: Exception) {
        log.warn("Subtitle saves failed", error = e)
    }
}
