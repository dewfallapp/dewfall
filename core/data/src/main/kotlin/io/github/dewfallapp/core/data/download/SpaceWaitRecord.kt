package io.github.dewfallapp.core.data.download

import io.github.dewfallapp.core.data.database.ApplicationScope
import io.github.dewfallapp.core.database.DownloadDao
import io.github.dewfallapp.core.model.SpaceWait
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow

/**
 * The wait for space as its notification follows it: whether the wait's row [exists], whether it
 * [holds], whether its notification was [notified], and while it holds, the [wait] the screens
 * show. A row that exists but doesn't hold is a wait that ended without a write that ends it.
 */
data class SpaceWaitState(
    val exists: Boolean,
    val holds: Boolean,
    val notified: Boolean,
    val wait: SpaceWait?,
)

/**
 * The record of the wait for space, for its notification in `:core:download`, which reaches the
 * database only through `:core:data`. Main-safe; writes finish even when the caller is cancelled.
 * See docs/architecture.md#the-wait-for-space.
 */
interface SpaceWaitRecord {
    fun state(): Flow<SpaceWaitState>

    /** Records that the wait's notification was posted, so it posts once per wait. */
    suspend fun markNotified()

    /** Ends the wait if its row exists but it no longer holds, so it stays ended. */
    suspend fun endIfOver()
}

internal class RoomSpaceWaitRecord
@Inject
constructor(
    private val downloads: RoomDownloadsRepository,
    private val downloadDao: DownloadDao,
    @ApplicationScope private val externalScope: CoroutineScope,
) : SpaceWaitRecord {
    override fun state(): Flow<SpaceWaitState> = downloads.spaceWaitState()

    override suspend fun markNotified() {
        externalScope.async { downloadDao.markSpaceWaitNotified() }.await()
    }

    override suspend fun endIfOver() {
        externalScope.async { downloadDao.endSpaceWaitIfOver() }.await()
    }
}
