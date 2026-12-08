package io.github.dewfallapp.core.exportfile

import io.github.dewfallapp.core.model.VideoId
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlin.time.Instant
import kotlinx.serialization.DeserializationStrategy
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.json.encodeToStream

/**
 * Writes the export file, version [ExportFormat.VERSION], as
 * docs/adr/0014-the-export-file-format.md says. Everything it writes is user data, and nothing here
 * logs.
 */
object ExportFileWriter {
    /**
     * Writes [data], exported at [exportedAt], to [out] as UTF-8 JSON, and leaves flushing and
     * closing [out] to the caller. It throws IOException when the stream fails, or when the file
     * would be larger than [ExportFormat.MAX_BYTES], which the reader refuses, so an export never
     * ends with a file that Dewfall can't read. Some bytes may already be written then.
     */
    fun write(data: UserData, exportedAt: Instant, out: OutputStream) {
        write(data, exportedAt, out, ExportFormat.MAX_BYTES)
    }

    /** [write] with a size limit of [maxBytes], which tests make small. */
    // encodeToStream is still marked experimental. It writes straight to the stream, with no copy
    // of the whole text in memory.
    @OptIn(ExperimentalSerializationApi::class)
    internal fun write(data: UserData, exportedAt: Instant, out: OutputStream, maxBytes: Long) {
        strict.encodeToStream(
            FileV1.serializer(),
            data.toFile(exportedAt),
            CappedStream(out, maxBytes),
        )
    }
}

/** Passes bytes on to [out], and throws IOException before the total would pass [maxBytes]. */
private class CappedStream(private val out: OutputStream, private val maxBytes: Long) :
    OutputStream() {
    private var written = 0L

    override fun write(b: Int) {
        count(1)
        out.write(b)
    }

    override fun write(b: ByteArray, off: Int, len: Int) {
        count(len)
        out.write(b, off, len)
    }

    private fun count(bytes: Int) {
        if (written + bytes > maxBytes) throw IOException("Export file over the size limit")
        written += bytes
    }
}

/**
 * Reads an export file, as docs/adr/0014-the-export-file-format.md says. It reads at most
 * [ExportFormat.MAX_BYTES], then decodes the bytes twice: the header with unknown keys allowed, and
 * for a version it knows, the body strictly. Everything it reads is user data, and nothing here
 * logs.
 */
object ExportFileReader {
    /**
     * Reads [input] to its end, or to the limit, and leaves closing it to the caller. It throws
     * IOException when the stream fails, and lets any other exception from the stream, such as a
     * CancellationException, through.
     */
    fun read(input: InputStream): ExportRead {
        val bytes = input.readAtMost(ExportFormat.MAX_BYTES) ?: return ExportRead.NotReadable
        val header = decodeOrNull(lenient, FileHeader.serializer(), bytes)
        val version = header?.version
        return when {
            header?.format != ExportFormat.NAME || version == null || version < 1 ->
                ExportRead.NotReadable
            version > ExportFormat.VERSION -> ExportRead.Newer(version)
            else -> {
                val file = decodeOrNull(strict, FileV1.serializer(), bytes)
                file?.toUserDataOrNull()?.let(ExportRead::Read) ?: ExportRead.NotReadable
            }
        }
    }
}

/** The JSON of the file's body: every key known and present, nothing more. */
private val strict = Json {
    ignoreUnknownKeys = false
    explicitNulls = true
    encodeDefaults = true
}

/** The JSON of the header: any other key is skipped, never built into objects. */
private val lenient = Json { ignoreUnknownKeys = true }

// decodeFromStream is still marked experimental. It decodes straight from the bytes, never through
// a JsonElement tree or a String copy of the file.
@OptIn(ExperimentalSerializationApi::class)
private fun <T> decodeOrNull(
    json: Json,
    deserializer: DeserializationStrategy<T>,
    bytes: FileBytes,
): T? =
    try {
        json.decodeFromStream(deserializer, bytes.stream())
    } catch (_: SerializationException) {
        null
    } catch (_: IllegalArgumentException) {
        // A file that isn't UTF-8 or JSON at all can fail inside the decoder's reader this way.
        null
    }

private fun UserData.toFile(exportedAt: Instant) =
    FileV1(
        format = ExportFormat.NAME,
        version = ExportFormat.VERSION,
        exportedAt = exportedAt.toString(),
        subscriptions =
            subscriptions.map { ChannelV1(it.id.value, it.name, it.subscribedAt.toString()) },
        watchStates =
            watchStates.map {
                WatchStateV1(
                    videoId = it.videoId.value,
                    positionMs = it.positionMs,
                    watchedAt = it.watchedAt?.toString(),
                    updatedAt = it.updatedAt.toString(),
                )
            },
        kept = kept.map { KeepV1(it.videoId.value, it.keptAt.toString()) },
        hadDownload = hadDownload.map { it.value },
        settings =
            SettingsV1(
                storageLimitGb = settings.storageLimit.gigabytes,
                deleteWatched = settings.deleteWatched.fileName(),
                clearUnwatched = settings.clearUnwatched,
            ),
    )

/**
 * The file's data, or null when anything in it is something the app can't use: an ID that isn't a
 * channel's or a video's, a time that isn't an ISO-8601 instant, a negative position, a setting
 * that isn't one of its choices, or a channel or video listed twice in one list.
 */
private fun FileV1.toUserDataOrNull(): UserData? {
    if (version != ExportFormat.VERSION || instantOrNull(exportedAt) == null) return null
    return run body@{
        UserData(
            subscriptions =
                subscriptions.uniqueOrNull(ChannelV1::toChannelOrNull) { it.id }
                    ?: return@body null,
            watchStates =
                watchStates.uniqueOrNull(WatchStateV1::toWatchStateOrNull) { it.videoId }
                    ?: return@body null,
            kept = kept.uniqueOrNull(KeepV1::toKeepOrNull) { it.videoId } ?: return@body null,
            hadDownload = hadDownload.uniqueOrNull(VideoId::parseOrNull) { it } ?: return@body null,
            settings = settings.toSettingsOrNull() ?: return@body null,
        )
    }
}

/** Every entry mapped, or null when one maps to null or two have the same [key]. */
private inline fun <T, R : Any, K> List<T>.uniqueOrNull(
    transform: (T) -> R?,
    key: (R) -> K,
): List<R>? = mapAllOrNull(transform)?.takeIf { list -> list.allUnique(key) }

/** Every entry mapped, or null as soon as one maps to null. */
private inline fun <T, R : Any> List<T>.mapAllOrNull(transform: (T) -> R?): List<R>? {
    val out = ArrayList<R>(size)
    for (entry in this) {
        out += transform(entry) ?: return null
    }
    return out
}

private inline fun <T, K> List<T>.allUnique(key: (T) -> K): Boolean {
    val seen = HashSet<K>(size)
    for (entry in this) {
        if (!seen.add(key(entry))) return false
    }
    return true
}

/**
 * The bytes read, kept in the buffer they were read into, so the file is never copied once more
 * before it is decoded, which would hold a 32 MiB file twice.
 */
private class FileBytes : ByteArrayOutputStream() {
    fun stream() = ByteArrayInputStream(buf, 0, count)
}

/** The stream's bytes, or null when it holds more than [limit]. */
private fun InputStream.readAtMost(limit: Long): FileBytes? {
    val out = FileBytes()
    val buffer = ByteArray(BUFFER_SIZE)
    var total = 0L
    while (true) {
        val count = read(buffer)
        if (count < 0) return out
        total += count
        if (total > limit) return null
        out.write(buffer, 0, count)
    }
}

private const val BUFFER_SIZE = 64 * 1024
