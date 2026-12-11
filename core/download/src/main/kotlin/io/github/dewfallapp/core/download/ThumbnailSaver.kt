package io.github.dewfallapp.core.download

import io.github.dewfallapp.core.data.download.DownloadFiles
import io.github.dewfallapp.core.data.download.QueuedDownload
import io.github.dewfallapp.core.data.media.ImageCalls
import io.github.dewfallapp.core.logging.LogField
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.forWidth
import io.github.dewfallapp.core.model.isYouTubeThumbnailLink
import io.github.dewfallapp.core.model.savedThumbnailWidthPx
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import okhttp3.Call

/**
 * Saves one size of a download's thumbnail into its folder, as `thumbnail`, before the download
 * finishes: the size for a video row's box at the largest font scale on this screen, from the links
 * saved with the download, through the image client that the rows load images with. It asks for
 * nothing when the download has no thumbnail links, or the link isn't a YouTube image link on
 * i.ytimg.com. It keeps only a 200 answer whose type is an image, of at most [MAX_IMAGE_BYTES], and
 * it never fails the download: it says whether a thumbnail is on the phone. A cancellation, such as
 * a pause, cancels the request, deletes `thumbnail.part` and goes on to the caller. ImageFileFetch
 * makes the request and writes the file. See openspec/specs/downloads/spec.md and ADR 0011.
 */
internal class ThumbnailSaver
@Inject
constructor(
    private val files: DownloadFiles,
    @ImageCalls calls: Call.Factory,
    private val screen: ScreenDensity,
    @DownloadDispatcher private val dispatcher: CoroutineDispatcher,
    logger: Logger,
) {
    private val log = logger.withTag("Downloads")
    private val fetch = ImageFileFetch(calls, dispatcher)

    /** Saves [item]'s thumbnail unless it is already saved, and says whether it is on the phone. */
    suspend fun save(item: QueuedDownload): Boolean =
        withContext(dispatcher) {
            val target = files.thumbnail(item.folder)
            val link = item.thumbnails.forWidth(savedThumbnailWidthPx(screen.density()))?.url
            when {
                // Saved by an attempt that ended before the download finished.
                target.isFile -> true
                link == null || !isYouTubeThumbnailLink(link) -> false
                else -> {
                    val miss = fetch.save(link, files.thumbnailPart(item.folder), target)
                    if (miss != null) {
                        log.warn("Thumbnail not saved", LogField.state("reason", miss))
                    }
                    miss == null
                }
            }
        }
}
