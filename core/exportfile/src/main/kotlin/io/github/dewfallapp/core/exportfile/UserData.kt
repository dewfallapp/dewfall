package io.github.dewfallapp.core.exportfile

import io.github.dewfallapp.core.model.ChannelId
import io.github.dewfallapp.core.model.StorageLimit
import io.github.dewfallapp.core.model.SubtitleRetention
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.core.model.WatchedCleanup
import kotlin.time.Instant

/**
 * Everything an export file carries: the user's data that a new phone needs, as the data-export
 * spec says. Every part is user data, and so is toString, which prints names, so never log it. See
 * ADR 0007.
 *
 * Each list holds each channel or video once. [ExportFileReader] refuses a file where one appears
 * twice, and the database's rows give each once.
 */
data class UserData(
    val subscriptions: List<ExportedChannel>,
    val watchStates: List<ExportedWatchState>,
    val kept: List<ExportedKeep>,
    /** The videos that had a download, which the app never queues by itself again. */
    val hadDownload: List<VideoId>,
    val settings: ExportedSettings,
)

/** A subscribed channel, with the time the user subscribed to it. */
data class ExportedChannel(val id: ChannelId, val name: String, val subscribedAt: Instant)

/**
 * One video's watch state: the position to resume from in milliseconds, never below 0, the time it
 * was first marked watched, or null if it isn't, and the time of its last change.
 */
data class ExportedWatchState(
    val videoId: VideoId,
    val positionMs: Long,
    val watchedAt: Instant?,
    val updatedAt: Instant,
)

/** A video the user keeps, since [keptAt]. */
data class ExportedKeep(val videoId: VideoId, val keptAt: Instant)

/**
 * The settings the file carries: the storage limit, the two cleanup settings, and how long saved
 * subtitles are kept, [keepSubtitles]. That is null only in what a version 1 file held, which has
 * no such setting, and [ExportFileWriter] refuses null, so every file it writes holds the choice.
 */
data class ExportedSettings(
    val storageLimit: StorageLimit,
    val deleteWatched: WatchedCleanup,
    val clearUnwatched: Boolean,
    val keepSubtitles: SubtitleRetention?,
)

/** What [ExportFileReader] found in a file. */
sealed interface ExportRead {
    /** A Dewfall export of a version this app reads, with all of its [data]. */
    data class Read(val data: UserData) : ExportRead

    /** A Dewfall export of a [version] newer than [ExportFormat.VERSION]. */
    data class Newer(val version: Int) : ExportRead

    /**
     * Not a Dewfall export, damaged, over [ExportFormat.MAX_BYTES], a list over
     * [ExportFormat.MAX_ENTRIES], nested deeper than [ExportFormat.MAX_DEPTH], or holding something
     * the app can't use.
     */
    data object NotReadable : ExportRead
}
