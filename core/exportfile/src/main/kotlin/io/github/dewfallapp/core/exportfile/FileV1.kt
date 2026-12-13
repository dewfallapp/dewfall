package io.github.dewfallapp.core.exportfile

import io.github.dewfallapp.core.model.ChannelId
import io.github.dewfallapp.core.model.StorageLimit
import io.github.dewfallapp.core.model.VideoId
import kotlin.time.Instant
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.CompositeDecoder
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.encoding.decodeStructure

/**
 * The first lines every version shares: the file's `format` and `version`. The reader reads only
 * these first, with unknown keys allowed, so a newer file is told apart from a damaged one.
 */
@Serializable
internal class FileHeader(
    @SerialName("format") val format: String? = null,
    @SerialName("version") val version: Int? = null,
)

/**
 * Version 1 of the file, as docs/adr/0014-the-export-file-format.md shows it. Times are ISO-8601
 * instants in UTC, as kotlin.time.Instant writes them. Never change this class: a new shape is a
 * new version with a class of its own.
 */
@Serializable
internal class FileV1(
    @SerialName("format") val format: String,
    @SerialName("version") val version: Int,
    @SerialName("exportedAt") val exportedAt: String,
    @Serializable(with = ChannelsV1::class)
    @SerialName("subscriptions")
    val subscriptions: List<ChannelV1>,
    @Serializable(with = WatchStatesV1::class)
    @SerialName("watchStates")
    val watchStates: List<WatchStateV1>,
    @Serializable(with = KeptV1::class) @SerialName("kept") val kept: List<KeepV1>,
    @Serializable(with = IdsV1::class) @SerialName("hadDownload") val hadDownload: List<String>,
    @SerialName("settings") val settings: SettingsV1,
)

@Serializable
internal class ChannelV1(
    @SerialName("channelId") val channelId: String,
    @SerialName("name") val name: String,
    @SerialName("subscribedAt") val subscribedAt: String,
)

@Serializable
internal class WatchStateV1(
    @SerialName("videoId") val videoId: String,
    @SerialName("positionMs") val positionMs: Long,
    @SerialName("watchedAt") val watchedAt: String?,
    @SerialName("updatedAt") val updatedAt: String,
)

@Serializable
internal class KeepV1(
    @SerialName("videoId") val videoId: String,
    @SerialName("keptAt") val keptAt: String,
)

@Serializable
internal class SettingsV1(
    @SerialName("storageLimitGb") val storageLimitGb: Int,
    @SerialName("deleteWatched") val deleteWatched: String,
    @SerialName("clearUnwatched") val clearUnwatched: Boolean,
)

/**
 * A list that stops being read after [ExportFormat.MAX_ENTRIES] entries, so a file of many tiny
 * entries can't fill the heap before the reader refuses it. Writing is a plain list's.
 */
internal open class CappedListSerializer<T>(private val element: KSerializer<T>) :
    KSerializer<List<T>> {
    private val plain = ListSerializer(element)

    override val descriptor: SerialDescriptor = plain.descriptor

    override fun serialize(encoder: Encoder, value: List<T>) = plain.serialize(encoder, value)

    override fun deserialize(decoder: Decoder): List<T> =
        decoder.decodeStructure(descriptor) {
            val entries = ArrayList<T>()
            while (true) {
                val index = decodeElementIndex(descriptor)
                if (index == CompositeDecoder.DECODE_DONE) break
                if (entries.size == ExportFormat.MAX_ENTRIES) {
                    throw SerializationException("A list has too many entries")
                }
                entries += decodeSerializableElement(descriptor, index, element)
            }
            entries
        }
}

// The plugin takes a serializer class with a no-argument constructor in @Serializable(with = ...).

internal object ChannelsV1 : CappedListSerializer<ChannelV1>(ChannelV1.serializer())

internal object WatchStatesV1 : CappedListSerializer<WatchStateV1>(WatchStateV1.serializer())

internal object KeptV1 : CappedListSerializer<KeepV1>(KeepV1.serializer())

internal object IdsV1 : CappedListSerializer<String>(String.serializer())

// The checks of each entry, which ExportFileReader runs on the strictly read body.

internal fun ChannelV1.toChannelOrNull(): ExportedChannel? {
    val id = ChannelId.parseOrNull(channelId)
    val at = instantOrNull(subscribedAt)
    return if (id == null || at == null) null else ExportedChannel(id, name, at)
}

internal fun WatchStateV1.toWatchStateOrNull(): ExportedWatchState? {
    val watched = watchedAt?.let(::instantOrNull)
    if (positionMs < 0 || (watchedAt != null && watched == null)) return null
    val id = VideoId.parseOrNull(videoId)
    val updated = instantOrNull(updatedAt)
    return when {
        id == null || updated == null -> null
        else -> ExportedWatchState(id, positionMs, watched, updated)
    }
}

internal fun KeepV1.toKeepOrNull(): ExportedKeep? {
    val id = VideoId.parseOrNull(videoId)
    val at = instantOrNull(keptAt)
    return if (id == null || at == null) null else ExportedKeep(id, at)
}

internal fun SettingsV1.toSettingsOrNull(): ExportedSettings? {
    val limit = StorageLimit.ofGigabytes(storageLimitGb)
    val watched = watchedCleanupOf(deleteWatched)
    return when {
        limit == null || watched == null -> null
        else -> ExportedSettings(limit, watched, clearUnwatched, keepSubtitles = null)
    }
}

/** The instant that [text] writes in ISO-8601, or null when it isn't one. */
internal fun instantOrNull(text: String): Instant? =
    try {
        Instant.parse(text)
    } catch (_: IllegalArgumentException) {
        null
    }
