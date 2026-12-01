package io.github.dewfallapp.core.download

import io.github.dewfallapp.core.model.Thumbnail
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import okhttp3.Call
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.asResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.Source
import okio.Timeout
import okio.buffer

/** Made-up thumbnail links on YouTube's image host. Never a real video's. */
internal const val SMALL_THUMBNAIL = "https://i.ytimg.com/vi/aaaaaaaaaaa/default.jpg"
internal const val LARGE_THUMBNAIL = "https://i.ytimg.com/vi/aaaaaaaaaaa/hqdefault.jpg"

/** A video's thumbnail sizes, 120 and 480 pixels wide, as YouTube lists them. */
internal val THUMBNAILS =
    listOf(
        Thumbnail(SMALL_THUMBNAIL, width = 120, height = 90),
        Thumbnail(LARGE_THUMBNAIL, width = 480, height = 360),
    )

/** Made-up image bytes. The saver checks the type, never the bytes. */
internal val IMAGE = ByteArray(3_000) { (it % 251).toByte() }

/** How long a stalled image's read waits for its call's cancellation before it fails. */
private const val STALL_LIMIT_NANOS = 10_000_000_000L
private const val STALL_POLL_MILLIS = 10L

/**
 * Answers the thumbnail saver's requests, never reaching the network: a 200 with [IMAGE] as a JPEG,
 * or what [answer] gives for request number n, counted from 0. It records every link asked for.
 */
internal class FakeImages(
    private val answer: (Int, Interceptor.Chain) -> Response? = { _, _ -> null },
) {
    val requests = mutableListOf<String>()

    val calls: Call.Factory =
        OkHttpClient.Builder()
            .addInterceptor { chain ->
                val number = requests.size
                requests += chain.request().url.toString()
                answer(number, chain) ?: imageAnswer(chain)
            }
            .build()
}

/** An answer to [chain]'s request with [code], [body] and its [type]. */
internal fun imageAnswer(
    chain: Interceptor.Chain,
    body: ByteArray = IMAGE,
    type: String = "image/jpeg",
    code: Int = 200,
): Response =
    Response.Builder()
        .request(chain.request())
        .protocol(Protocol.HTTP_1_1)
        .code(code)
        .message("Status")
        .body(body.toResponseBody(type.toMediaType()))
        .build()

/** A 200 image answer of [size] bytes that gives no length, as a chunked answer doesn't. */
internal fun unsizedImage(chain: Interceptor.Chain, size: Int): Response =
    Response.Builder()
        .request(chain.request())
        .protocol(Protocol.HTTP_1_1)
        .code(200)
        .message("OK")
        .body(Buffer().write(ByteArray(size)).asResponseBody("image/jpeg".toMediaType(), -1))
        .build()

/** A 200 image answer whose body sends [first] bytes, then fails as a lost connection does. */
internal fun brokenImage(chain: Interceptor.Chain, first: Int): Response {
    var sent = false
    val source =
        object : Source {
            override fun read(sink: Buffer, byteCount: Long): Long {
                if (sent) throw IOException("Connection lost")
                sent = true
                sink.write(ByteArray(first))
                return first.toLong()
            }

            override fun timeout(): Timeout = Timeout.NONE

            override fun close() = Unit
        }
    return Response.Builder()
        .request(chain.request())
        .protocol(Protocol.HTTP_1_1)
        .code(200)
        .message("OK")
        .body(source.buffer().asResponseBody("image/jpeg".toMediaType(), -1))
        .build()
}

/**
 * A 200 image answer whose body sends nothing until the call is cancelled, when its read fails as a
 * socket's would, or for at most 10 seconds. It completes [reading] when the read starts, and
 * [cancelled] with whether the call was cancelled when the read ended.
 */
internal fun stalledImage(
    chain: Interceptor.Chain,
    reading: CompletableDeferred<Unit>,
    cancelled: CompletableDeferred<Boolean> = CompletableDeferred(),
): Response {
    val call = chain.call()
    val source =
        object : Source {
            override fun read(sink: Buffer, byteCount: Long): Long {
                reading.complete(Unit)
                val deadline = System.nanoTime() + STALL_LIMIT_NANOS
                while (!call.isCanceled() && System.nanoTime() < deadline) {
                    Thread.sleep(STALL_POLL_MILLIS)
                }
                cancelled.complete(call.isCanceled())
                throw IOException(if (call.isCanceled()) "Canceled" else "Read timed out")
            }

            override fun timeout(): Timeout = Timeout.NONE

            override fun close() = Unit
        }
    return Response.Builder()
        .request(chain.request())
        .protocol(Protocol.HTTP_1_1)
        .code(200)
        .message("OK")
        .body(source.buffer().asResponseBody("image/jpeg".toMediaType(), -1))
        .build()
}
