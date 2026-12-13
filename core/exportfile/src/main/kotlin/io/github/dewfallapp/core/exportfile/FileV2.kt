package io.github.dewfallapp.core.exportfile

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Version 2 of the file, as docs/adr/0014-the-export-file-format.md shows it: version 1 with
 * `keepSubtitles` in its settings, how long saved subtitles are kept. Its lists and their entries
 * are version 1's. Never change this class: a new shape is a new version with a class of its own.
 */
@Serializable
internal class FileV2(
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
    @SerialName("settings") val settings: SettingsV2,
)

@Serializable
internal class SettingsV2(
    @SerialName("storageLimitGb") val storageLimitGb: Int,
    @SerialName("deleteWatched") val deleteWatched: String,
    @SerialName("clearUnwatched") val clearUnwatched: Boolean,
    @SerialName("keepSubtitles") val keepSubtitles: String,
)

internal fun SettingsV2.toSettingsOrNull(): ExportedSettings? {
    val keep = subtitleRetentionOf(keepSubtitles) ?: return null
    return SettingsV1(storageLimitGb, deleteWatched, clearUnwatched)
        .toSettingsOrNull()
        ?.copy(keepSubtitles = keep)
}
