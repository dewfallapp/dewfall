package io.github.dewfallapp.core.data.keep

import io.github.dewfallapp.core.data.database.ApplicationScope
import io.github.dewfallapp.core.database.KeptVideoDao
import io.github.dewfallapp.core.model.VideoId
import javax.inject.Inject
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Keeps the marks in the database's `kept_videos` table. */
internal class RoomKeptVideosRepository
@Inject
constructor(
    private val keptVideoDao: KeptVideoDao,
    private val clock: Clock,
    @ApplicationScope private val externalScope: CoroutineScope,
) : KeptVideosRepository {
    override fun isKept(videoId: VideoId): Flow<Boolean> =
        keptVideoDao.isKept(videoId.value).distinctUntilChanged()

    override fun keptIds(): Flow<Set<VideoId>> =
        keptVideoDao
            .keptIds()
            .map { ids -> ids.mapTo(mutableSetOf()) { VideoId(it) } }
            .distinctUntilChanged()

    override suspend fun keep(videoId: VideoId) {
        val now = clock.now()
        externalScope.async { keptVideoDao.keep(videoId.value, now) }.await()
    }

    override suspend fun clear(videoId: VideoId) {
        externalScope.async { keptVideoDao.clear(videoId.value) }.await()
    }
}
