package io.github.dewfallapp.core.data.download

import io.github.dewfallapp.core.data.database.ApplicationScope
import io.github.dewfallapp.core.data.storage.StorageLimitRepository
import io.github.dewfallapp.core.database.DownloadDao
import io.github.dewfallapp.core.model.SpaceWait
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first

/**
 * The wait for space as its notification follows it: whether the wait's row [exists], whether it
 * [holds], whether its notification was [notified], and while it holds, the [wait] the screens
 * show. [waitId] is the wait's number, null with no row, which no later wait shares. A row that
 * exists but doesn't hold is a wait that ended without a write that ends it, such as one whose
 * downloads met a lower limit than the one now chosen, when the write that ends it failed.
 */
data class SpaceWaitState(
    val exists: Boolean,
    val holds: Boolean,
    val notified: Boolean,
    val wait: SpaceWait?,
    val waitId: Long? = null,
)

/**
 * The record of the wait for space, for its notification in `:core:download`, which reaches the
 * database only through `:core:data`. Main-safe; writes finish even when the caller is cancelled.
 * See docs/architecture.md#the-wait-for-space.
 */
interface SpaceWaitRecord {
    fun state(): Flow<SpaceWaitState>

    /**
     * Records that the notification of the wait [waitId] was posted, so it posts once per wait. A
     * wait that began since stays unmarked.
     */
    suspend fun markNotified(waitId: Long)

    /**
     * Ends the wait [waitId] if its row exists but it no longer holds, by the rows or by the
     * storage limit, so it stays ended. A wait that began since goes on.
     */
    suspend fun endIfOver(waitId: Long)
}

internal class RoomSpaceWaitRecord
@Inject
constructor(
    private val downloads: RoomDownloadsRepository,
    private val downloadDao: DownloadDao,
    private val limits: StorageLimitRepository,
    @ApplicationScope private val externalScope: CoroutineScope,
) : SpaceWaitRecord {
    override fun state(): Flow<SpaceWaitState> = downloads.spaceWaitState()

    override suspend fun markNotified(waitId: Long) {
        externalScope.async { downloadDao.markSpaceWaitNotified(waitId) }.await()
    }

    override suspend fun endIfOver(waitId: Long) {
        externalScope
            .async {
                val limit = limits.limitForDownloads.first()
                downloadDao.endSpaceWaitIfOver(waitId, limit?.bytes)
            }
            .await()
    }
}
