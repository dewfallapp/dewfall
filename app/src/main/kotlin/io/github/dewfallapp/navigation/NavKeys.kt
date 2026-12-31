package io.github.dewfallapp.navigation

import androidx.navigation3.runtime.NavKey
import io.github.dewfallapp.core.model.ChannelId
import io.github.dewfallapp.core.model.VideoId
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/** The inbox, the first screen of the Inbox destination and of the app, which always stays. */
@Serializable data object InboxKey : NavKey

/** The Channels screen, the first screen of the navigation bar's Channels destination. */
@Serializable data object ChannelsKey : NavKey

/** The Downloads screen, the first screen of the navigation bar's Downloads destination. */
@Serializable data object DownloadsKey : NavKey

/** The Settings screen, the first screen of the navigation bar's Settings destination. */
@Serializable data object SettingsKey : NavKey

/**
 * Onboarding's battery step, opened from Settings' "Battery setting" row. [entryId] is a random
 * UUID's text, the entry's content key, as SearchKey's is, so a quick reopen during the closing
 * screen's exit animation gets a new entry, with a new ViewModel.
 */
@Serializable data class BatterySettingKey(val entryId: String) : NavKey

/**
 * The open-source licenses, opened from Settings' "Open-source licenses" row: the list when [id] is
 * null, or the project with [id], opened from the list. [entryId] is a random UUID's text, the
 * entry's content key, as SearchKey's is. Neither is user data.
 */
@Serializable data class LicensesKey(val entryId: String, val id: String? = null) : NavKey

/**
 * Search YouTube, which opens from the "Choosing a search" sheet of the inbox, the Channels screen
 * and the Downloads screen, from "No channels yet", and from Search subtitles. [entryId] is a
 * random UUID's text, made when the key is created, and the entry's content key, as PlayerKey's is,
 * so a quick reopen during the closing screen's exit animation gets a new entry, with a new
 * ViewModel and a new field. [startText] is the field's first text, the text that Search subtitles
 * hands on with "Search YouTube instead", or null for an empty field.
 *
 * The start text is user data, so toString hides it. See ADR 0007 and
 * docs/architecture.md#navigation.
 */
@Serializable
data class SearchKey(val entryId: String, val startText: String? = null) : NavKey {
    override fun toString(): String = "SearchKey(hidden)"
}

/**
 * Search subtitles, which opens from the "Choosing a search" sheet of the inbox, the Channels
 * screen and the Downloads screen. [entryId] is a random UUID's text, the entry's content key, as
 * SearchKey's is, so a quick reopen during the closing screen's exit animation gets a new entry,
 * with a new ViewModel and an empty field.
 */
@Serializable data class SubtitleSearchKey(val entryId: String) : NavKey

/**
 * The saved subtitles screen, which Search subtitles opens for a moment of a video that can't play
 * now. It holds the video's ID, the matching line's ID, the moment's start in milliseconds, and
 * [matches], the places in the line where the words matched, as the first and last place of each in
 * turn. They are numbers, so the back stack that Android saves holds no subtitle text, title or
 * query. [entryId] is a random UUID's text, the entry's content key, as PlayerKey's is.
 *
 * All of it but [entryId] is user data, so toString hides it. See ADR 0007 and
 * docs/architecture.md#navigation.
 */
@Serializable
data class SubtitleTextKey(
    @Serializable(with = VideoIdSerializer::class) val videoId: VideoId,
    val lineId: Long,
    val startAtMs: Long,
    val matches: List<Int>,
    val entryId: String,
) : NavKey {
    /** [matches] as the ranges they stand for. */
    val matchRanges: List<IntRange>
        get() = matches.chunked(2).filter { it.size == 2 }.map { (first, last) -> first..last }

    override fun toString(): String = "SubtitleTextKey(hidden)"
}

/**
 * The Takeout import screen, which opens from the "No channels yet" state of the inbox or of the
 * Channels screen. [entryId] is a random UUID's text, the entry's content key, as SearchKey's is,
 * so a quick reopen during the closing screen's exit animation gets a new entry, with a new
 * ViewModel that hasn't imported yet.
 */
@Serializable data class TakeoutImportKey(val entryId: String) : NavKey

/**
 * The video screen for [videoId]. [entryId] is a random UUID's text, made when the key is created
 * and saved with it. It is the entry's content key, which keeps each entry's saved state and
 * ViewModels apart, even for two entries of the same video, and says nothing about the video.
 * [startAtMs] is the moment to start at, in milliseconds, when the screen opened from a moment of
 * Search subtitles, and null otherwise. Its default lets a back stack saved without it restore.
 *
 * The video ID and the moment are user data, so toString hides them, as VideoId's does. See ADR
 * 0007 and docs/architecture.md#navigation.
 */
@Serializable
data class PlayerKey(
    @Serializable(with = VideoIdSerializer::class) val videoId: VideoId,
    val entryId: String,
    val startAtMs: Long? = null,
) : NavKey {
    override fun toString(): String = "PlayerKey(hidden)"
}

/**
 * The channel page for [channelId], the ID it was opened with. [entryId] is a random UUID's text,
 * made when the key is created and saved with it, and the entry's content key, as PlayerKey's is.
 *
 * The channel ID is user data, so toString hides it, as ChannelId's does. See ADR 0007 and
 * docs/architecture.md#navigation.
 */
@Serializable
data class ChannelKey(
    @Serializable(with = ChannelIdSerializer::class) val channelId: ChannelId,
    val entryId: String,
) : NavKey {
    override fun toString(): String = "ChannelKey(hidden)"
}

/**
 * Saves a VideoId as its text, and restores it through VideoId's constructor, which checks it.
 * VideoId lives in :core:model, a plain Kotlin/JVM module without the serialization plugin.
 */
internal object VideoIdSerializer : KSerializer<VideoId> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("io.github.dewfallapp.VideoId", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: VideoId) {
        encoder.encodeString(value.value)
    }

    override fun deserialize(decoder: Decoder): VideoId = VideoId(decoder.decodeString())
}

/**
 * Saves a ChannelId as its text, and restores it through ChannelId's constructor, which checks it,
 * as VideoIdSerializer does for a VideoId.
 */
internal object ChannelIdSerializer : KSerializer<ChannelId> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("io.github.dewfallapp.ChannelId", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: ChannelId) {
        encoder.encodeString(value.value)
    }

    override fun deserialize(decoder: Decoder): ChannelId = ChannelId(decoder.decodeString())
}
