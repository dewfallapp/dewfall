package io.github.dewfallapp.feature.downloads.logic

import io.github.dewfallapp.core.model.Download
import io.github.dewfallapp.core.model.StorageLimit
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.core.model.VideoSummary
import io.github.dewfallapp.core.mvi.MviEffect
import io.github.dewfallapp.core.mvi.MviIntent
import io.github.dewfallapp.core.mvi.MviState

/** What the Downloads screen lists. The downloads are user data, so never log them. */
sealed interface DownloadsList {
    /** Before the phone's first answer, for the moment before Room answers. */
    data object Loading : DownloadsList

    /** The phone keeps no download. */
    data object NoDownloads : DownloadsList

    /**
     * The downloads in two sections: [downloading], every one that waits, runs, is paused or
     * failed, in the queue's order, and [onPhone], every finished one, the most recently finished
     * first. Never both empty.
     */
    data class Shown(val downloading: List<Download>, val onPhone: List<Download>) : DownloadsList

    /** The phone couldn't read what it keeps, such as from a damaged database. */
    data object Unreadable : DownloadsList
}

/** The space that downloads take on the phone, for the "Offline storage" card. */
sealed interface BytesInUse {
    /** Before the phone's first answer. */
    data object Reading : BytesInUse

    /** Downloads keep [bytes] on the phone: finished files and the parts the others keep. */
    data class Read(val bytes: Long) : BytesInUse

    /** The phone couldn't read the space, such as from a damaged database. */
    data object Unreadable : BytesInUse
}

/**
 * Which videos the user keeps from cleanup, for the rows' "Kept" badges. See
 * openspec/specs/downloads/spec.md. The IDs are user data, so never log them.
 */
sealed interface KeptMarks {
    /** Before the phone's first answer. */
    data object Reading : KeptMarks

    /** The phone keeps the videos [ids]. */
    data class Read(val ids: Set<VideoId>) : KeptMarks

    /** The phone couldn't read the marks, such as from a damaged database. */
    data object Unreadable : KeptMarks
}

/** The IDs of the kept videos once they are read, else none, so no row shows a badge. */
val KeptMarks.ids: Set<VideoId>
    get() = (this as? KeptMarks.Read)?.ids.orEmpty()

/**
 * The Downloads screen's state: its [list], the space downloads take, [bytesInUse], which videos
 * are [kept], and the storage [limit], null until it is read.
 */
data class DownloadsState(
    val list: DownloadsList = DownloadsList.Loading,
    val bytesInUse: BytesInUse = BytesInUse.Reading,
    val kept: KeptMarks = KeptMarks.Reading,
    val limit: StorageLimit? = null,
) : MviState

/**
 * Whether the space downloads take is at or above the storage limit, so the card says that new
 * videos won't download overnight. False while either is unknown.
 */
val DownloadsState.limitReached: Boolean
    get() {
        val bytes = (bytesInUse as? BytesInUse.Read)?.bytes ?: return false
        val limit = limit ?: return false
        return bytes >= limit.bytes
    }

/** What happens to the Downloads screen. */
sealed interface DownloadsIntent : MviIntent {
    /** The phone answered with every download, in the queue's order. */
    data class DownloadsRead(val downloads: List<Download>) : DownloadsIntent

    /** The read threw, so the screen says it can't show the downloads instead of crashing. */
    data object ReadFailed : DownloadsIntent

    /** The phone answered that downloads keep [bytes]. */
    data class BytesInUseRead(val bytes: Long) : DownloadsIntent

    /** The read of the space threw, so the card shows no amount instead of crashing the app. */
    data object BytesInUseUnreadable : DownloadsIntent

    /** The phone answered that the storage limit is [limit]. */
    data class LimitRead(val limit: StorageLimit) : DownloadsIntent

    /** The phone answered that the videos [ids] are kept. */
    data class KeptRead(val ids: Set<VideoId>) : DownloadsIntent

    /** The read of the marks threw, so the rows show no badge instead of crashing the app. */
    data object KeptUnreadable : DownloadsIntent

    /** The user tapped "Pause" on a waiting or running download. */
    data class Pause(val videoId: VideoId) : DownloadsIntent

    /** The user tapped "Resume" on a paused download or "Try again" on a failed one. */
    data class Resume(val video: VideoSummary) : DownloadsIntent

    /**
     * The user tapped "Cancel" on an unfinished download, or "Remove download" on a [finished] one,
     * which says "Download removed" once it is gone.
     */
    data class Remove(val videoId: VideoId, val finished: Boolean) : DownloadsIntent

    /** The ViewModel removed a finished download. */
    data object Removed : DownloadsIntent
}

/** What the Downloads screen shows once. */
sealed interface DownloadsEffect : MviEffect {
    /** Show "Download removed". */
    data object ShowRemoved : DownloadsEffect
}
