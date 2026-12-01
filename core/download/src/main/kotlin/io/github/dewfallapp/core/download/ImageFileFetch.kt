package io.github.dewfallapp.core.download

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Request
import okhttp3.Response

/**
 * The most bytes a saved image may have, 1 MiB, many times the size that a download's thumbnail or
 * a channel's picture is picked at.
 */
internal const val MAX_IMAGE_BYTES = 1024L * 1024

/** How long the whole image request may take, so a slow host can't hold its caller back. */
private const val IMAGE_CALL_SECONDS = 30L

/** The size of the buffer the answer is copied through. */
private const val IMAGE_BUFFER_BYTES = 16 * 1024

private const val OK = 200

/** Why an image wasn't saved. Its name is logged, never the link. */
internal enum class ImageMiss {
    /** The image host answered with a status other than 200. */
    STATUS,

    /** The answer wasn't an image. */
    NOT_IMAGE,

    /** The answer was larger than [MAX_IMAGE_BYTES]. */
    TOO_LARGE,

    /**
     * The request or the file failed, such as a lost connection, a host that can't be reached, the
     * 30-second limit, or a full storage.
     */
    IO,
}

/** An answer that the fetch doesn't keep. Its message is constant text. */
private class RefusedImage(val miss: ImageMiss) : IOException("The image answer was refused")

/**
 * Saves one image from a link into a file, through [calls], the image client that `:app` provides
 * as `@ImageCalls`, for the download's thumbnail and a subscribed channel's picture alike. It keeps
 * only a 200 answer whose type is an image, of at most [MAX_IMAGE_BYTES], within 30 seconds for the
 * whole call. It writes the answer in buffers into the `.part` file, checking for cancellation
 * between them, and then renames it. It never logs: each caller logs its own warning. The caller
 * checks the link's host first. See ADR 0011.
 */
internal class ImageFileFetch(
    private val calls: Call.Factory,
    private val dispatcher: CoroutineDispatcher,
) {
    /**
     * Requests [link], writes the image into [part] and renames it to [target]. Returns null when
     * the image is at [target], or why it isn't, with [part] deleted. A cancellation cancels the
     * request and goes on to the caller.
     */
    suspend fun save(link: String, part: File, target: File): ImageMiss? =
        withContext(dispatcher) {
            try {
                fetch(link, part, target)
                null
            } catch (e: CancellationException) {
                throw e
            } catch (e: IOException) {
                part.delete()
                (e as? RefusedImage)?.miss ?: ImageMiss.IO
            }
        }

    private suspend fun fetch(link: String, part: File, target: File) {
        part.parentFile?.mkdirs()
        val call = calls.newCall(Request.Builder().url(link).build())
        call.timeout().timeout(IMAGE_CALL_SECONDS, TimeUnit.SECONDS)
        call.cancelledWithCaller { call.await().use { response -> write(response, part) } }
        if (!part.renameTo(target)) throw IOException("An image couldn't be renamed")
    }

    /** Writes [response]'s image into [part], if the fetch keeps it. */
    private suspend fun write(response: Response, part: File) {
        missOf(response)?.let { throw RefusedImage(it) }
        val buffer = ByteArray(IMAGE_BUFFER_BYTES)
        var written = 0L
        FileOutputStream(part).use { out ->
            response.body.byteStream().use { input ->
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val read = input.read(buffer)
                    if (read < 0) break
                    written += read
                    // Counted as it comes, so an answer that gives no length can't grow either.
                    if (written > MAX_IMAGE_BYTES) throw RefusedImage(ImageMiss.TOO_LARGE)
                    out.write(buffer, 0, read)
                }
            }
            out.fd.sync()
        }
    }
}

/** Why the fetch doesn't keep [response], from its status, type and length, or null to read it. */
private fun missOf(response: Response): ImageMiss? =
    when {
        response.code != OK -> ImageMiss.STATUS
        response.body.contentType()?.type != "image" -> ImageMiss.NOT_IMAGE
        response.body.contentLength() > MAX_IMAGE_BYTES -> ImageMiss.TOO_LARGE
        else -> null
    }
