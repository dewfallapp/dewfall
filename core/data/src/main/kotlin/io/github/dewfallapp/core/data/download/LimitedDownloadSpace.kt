package io.github.dewfallapp.core.data.download

import io.github.dewfallapp.core.data.database.ApplicationScope
import io.github.dewfallapp.core.data.storage.StorageLimitRepository
import io.github.dewfallapp.core.database.DownloadDao
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.StorageLimit
import io.github.dewfallapp.core.model.VideoId
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/**
 * What a budget leaves while the limit or the space can't be read: less than nothing, so not even a
 * file with nothing left to write, or the thumbnail that `finish` saves after it, goes ahead.
 */
private const val UNREADABLE = -1L

/** The limit as the engine last read it. */
private sealed interface LimitNow {
    /** Before the first read. */
    data object Reading : LimitNow

    /** The limit, or null while the settings can't be read. */
    data class Read(val limit: StorageLimit?) : LimitNow
}

/**
 * [DownloadSpace] over the storage limit and the space that DownloadsRepository's `bytesInUse`
 * counts, less the download's own recorded bytes from its row. It follows the limit in memory, in
 * the app-wide scope, from the first budget on.
 */
@Singleton
internal class LimitedDownloadSpace
@Inject
constructor(
    private val downloads: DownloadsRepository,
    private val downloadDao: DownloadDao,
    limits: StorageLimitRepository,
    @ApplicationScope scope: CoroutineScope,
    logger: Logger,
) : DownloadSpace {
    private val log = logger.withTag("Downloads")

    private val limitNow: StateFlow<LimitNow> =
        limits.limitForDownloads
            .map<StorageLimit?, LimitNow> { LimitNow.Read(it) }
            .stateIn(scope, SharingStarted.Lazily, LimitNow.Reading)

    @Suppress("TooGenericExceptionCaught")
    override suspend fun budgetFor(videoId: VideoId, reserve: Long): SpaceBudget {
        limitNow.first { it is LimitNow.Read }
        val others =
            try {
                val all = downloads.bytesInUse().first()
                val own = downloadDao.row(videoId.value)?.downloadedBytes ?: 0
                all - own
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                // A database or a file that can't be read leaves less than no room, so the app's
                // own downloads wait instead of passing the limit.
                log.warn(
                    "Download space unreadable, no room for the app's own downloads",
                    error = e,
                )
                null
            }
        return LimitBudget(others, reserve)
    }

    /**
     * The budget over the limit in memory, less [others], the other downloads' space, null when it
     * couldn't be read, and [reserve]. It remembers the limit that its last [left] read, which a
     * space that can't be read still reports, so only unreadable settings leave a wait no limit.
     */
    private inner class LimitBudget(private val others: Long?, private val reserve: Long) :
        SpaceBudget {
        @Volatile private var read: StorageLimit? = null

        override fun left(): Long {
            val limit = (limitNow.value as? LimitNow.Read)?.limit
            read = limit
            return when {
                limit == null || others == null -> UNREADABLE
                else -> limit.bytes - others - reserve
            }
        }

        override fun limitRead(): StorageLimit? = read
    }
}
