package io.github.dewfallapp.core.download

import io.github.dewfallapp.core.data.download.DownloadFiles
import io.github.dewfallapp.core.data.download.QueuedDownload
import io.github.dewfallapp.core.data.media.ImageCalls
import io.github.dewfallapp.core.logging.LogField
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.forWidth
import io.github.dewfallapp.core.model.isYouTubeThumbnailLink
import io.github.dewfallapp.core.model.savedThumbnailWidthPx
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Request
import okhttp3.Response

/** The most bytes a saved thumbnail may have, 1 MiB, many times the size the saver picks. */
internal const val MAX_THUMBNAIL_BYTES = 1024L * 1024

/** How long the whole thumbnail request may take, so a slow host can't hold a download back. */
private const val THUMBNAIL_CALL_SECONDS = 30L

/** The size of the buffer the answer is copied through. */
private const val THUMBNAIL_BUFFER_BYTES = 16 * 1024

private const val OK = 200

/** Why a thumbnail wasn't saved. Its name is logged, never the link. */
internal enum class ThumbnailMiss {
    /** The image host answered with a status other than 200. */
    STATUS,

    /** The answer wasn't an image. */
    NOT_IMAGE,

    /** The answer was larger than [MAX_THUMBNAIL_BYTES]. */
    TOO_LARGE,

    /** The request or the file failed, such as a lost connection or a full storage. */
    IO,
}

/** An answer that the saver doesn't keep. Its message is constant text. */
private class RefusedThumbnail(val miss: ThumbnailMiss) :
    IOException("The thumbnail answer was refused")

/**
 * Saves one size of a download's thumbnail into its folder, as `thumbnail`, before the download
 * finishes: the size for a video row's box at the largest font scale on this screen, from the links
 * saved with the download, through the image client that the rows load images with. It asks for
 * nothing when the download has no thumbnail links, or the link isn't a YouTube image link on
 * i.ytimg.com. It keeps only a 200 answer whose type is an image, of at most [MAX_THUMBNAIL_BYTES],
 * and it never fails the download: it says whether a thumbnail is on the phone. A cancellation,
 * such as a pause, cancels the request and goes on to the caller. See
 * openspec/specs/downloads/spec.md and ADR 0011.
 */
internal class ThumbnailSaver
@Inject
constructor(
    private val files: DownloadFiles,
    @ImageCalls private val calls: Call.Factory,
    private val screen: ScreenDensity,
    @DownloadDispatcher private val dispatcher: CoroutineDispatcher,
    logger: Logger,
) {
    private val log = logger.withTag("Downloads")

    /** Saves [item]'s thumbnail unless it is already saved, and says whether it is on the phone. */
    suspend fun save(item: QueuedDownload): Boolean =
        withContext(dispatcher) {
            val target = files.thumbnail(item.folder)
            val part = files.thumbnailPart(item.folder)
            val link = item.thumbnails.forWidth(savedThumbnailWidthPx(screen.density()))?.url
            when {
                // Saved by an attempt that ended before the download finished.
                target.isFile -> true
                link == null || !isYouTubeThumbnailLink(link) -> false
                else -> {
                    try {
                        fetch(link, part, target)
                        true
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: IOException) {
                        part.delete()
                        val miss = (e as? RefusedThumbnail)?.miss ?: ThumbnailMiss.IO
                        log.warn("Thumbnail not saved", LogField.state("reason", miss))
                        false
                    }
                }
            }
        }

    private suspend fun fetch(link: String, part: File, target: File) {
        part.parentFile?.mkdirs()
        val call = calls.newCall(Request.Builder().url(link).build())
        call.timeout().timeout(THUMBNAIL_CALL_SECONDS, TimeUnit.SECONDS)
        call.cancelledWithCaller { call.await().use { response -> write(response, part) } }
        if (!part.renameTo(target)) throw IOException("A thumbnail couldn't be renamed")
    }

    /** Writes [response]'s image into [part], if the saver keeps it. */
    private suspend fun write(response: Response, part: File) {
        missOf(response)?.let { throw RefusedThumbnail(it) }
        val buffer = ByteArray(THUMBNAIL_BUFFER_BYTES)
        var written = 0L
        FileOutputStream(part).use { out ->
            response.body.byteStream().use { input ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val read = input.read(buffer)
                    if (read < 0) break
                    written += read
                    // Counted as it comes, so an answer that gives no length can't grow either.
                    if (written > MAX_THUMBNAIL_BYTES) {
                        throw RefusedThumbnail(ThumbnailMiss.TOO_LARGE)
                    }
                    out.write(buffer, 0, read)
                }
            }
            out.fd.sync()
        }
    }
}

/** Why the saver doesn't keep [response], from its status, type and length, or null to read it. */
private fun missOf(response: Response): ThumbnailMiss? =
    when {
        response.code != OK -> ThumbnailMiss.STATUS
        response.body.contentType()?.type != "image" -> ThumbnailMiss.NOT_IMAGE
        response.body.contentLength() > MAX_THUMBNAIL_BYTES -> ThumbnailMiss.TOO_LARGE
        else -> null
    }
