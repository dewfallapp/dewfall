package io.github.dewfallapp.core.data.watch

import io.github.dewfallapp.core.data.database.FixedClock
import io.github.dewfallapp.core.data.subtitles.SubtitleSaves
import io.github.dewfallapp.core.database.WatchStateDao
import io.github.dewfallapp.core.database.WatchStateEntity
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.core.model.WatchState
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private val NOW = Instant.parse("2026-11-22T12:00:00Z")
private val EARLIER = Instant.parse("2026-11-20T12:00:00Z")
private val VIDEO = VideoId("aaaaaaaaaaa")

/** Records each call as text, and can hold a call until the test lets it go. */
private class FakeWatchStateDao(
    private val states: Flow<WatchStateEntity?> = flowOf(null),
    private val gate: CompletableDeferred<Unit>? = null,
    private val markFails: Boolean = false,
    val calls: MutableList<String> = mutableListOf(),
) : WatchStateDao() {

    override fun watchState(videoId: String): Flow<WatchStateEntity?> {
        calls += "read $videoId"
        return states
    }

    override suspend fun savePosition(videoId: String, positionMs: Long, now: Instant) {
        gate?.await()
        calls += "position $videoId $positionMs $now"
    }

    override suspend fun markWatched(videoId: String, now: Instant) {
        gate?.await()
        if (markFails) throw IllegalStateException("The database failed")
        calls += "watched $videoId $now"
    }

    override suspend fun markUnwatched(videoId: String, now: Instant) {
        gate?.await()
        calls += "unwatched $videoId $now"
    }

    override suspend fun insertIfMissing(state: WatchStateEntity) = error("Not used")

    override suspend fun updatePosition(videoId: String, positionMs: Long, now: Instant) =
        error("Not used")

    override suspend fun updateWatched(videoId: String, now: Instant) = error("Not used")
}

/** Records each save asked for in [calls], the DAO's list, so the order shows. */
private class FakeSubtitleSaves(val calls: MutableList<String>) : SubtitleSaves {
    override suspend fun afterWatched(videoId: VideoId) {
        calls += "save ${videoId.value}"
    }

    override suspend fun recordDownload(videoId: VideoId) = error("Not used")

    override suspend fun afterDownload(videoId: VideoId) = error("Not used")

    override fun youTubeFailures() = error("Not used")

    override suspend fun retryWaiting(failuresAtStart: Int) = error("Not used")
}

// runCurrent is still marked experimental.
@OptIn(ExperimentalCoroutinesApi::class)
class RoomWatchStateRepositoryTest {
    @Test
    fun `writes pass the ID, the milliseconds and the clock's time`() = runTest {
        val dao = FakeWatchStateDao()
        val repository =
            RoomWatchStateRepository(
                dao,
                FakeSubtitleSaves(dao.calls),
                FixedClock(NOW),
                backgroundScope,
            )

        repository.savePosition(VIDEO, 750.seconds + 250.milliseconds)
        repository.markWatched(VIDEO)
        repository.markUnwatched(VIDEO)

        assertEquals(
            listOf(
                "position aaaaaaaaaaa 750250 $NOW",
                "watched aaaaaaaaaaa $NOW",
                "save aaaaaaaaaaa",
                "unwatched aaaaaaaaaaa $NOW",
            ),
            dao.calls,
        )
    }

    @Test
    fun `rows come back as watch states, without repeats`() = runTest {
        val row = WatchStateEntity("aaaaaaaaaaa", 90_000, EARLIER, NOW)
        val dao = FakeWatchStateDao(states = flowOf(null, row, row, null))
        val repository =
            RoomWatchStateRepository(
                dao,
                FakeSubtitleSaves(dao.calls),
                FixedClock(NOW),
                backgroundScope,
            )

        assertEquals(
            listOf(null, WatchState(90.seconds, EARLIER, NOW), null),
            repository.watchState(VIDEO).toList(),
        )
    }

    @Test
    fun `a position save finishes when the caller is cancelled`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val dao = FakeWatchStateDao(gate = gate)
        val repository =
            RoomWatchStateRepository(
                dao,
                FakeSubtitleSaves(dao.calls),
                FixedClock(NOW),
                backgroundScope,
            )
        val caller = launch { repository.savePosition(VIDEO, 5.seconds) }
        runCurrent()

        caller.cancel()
        gate.complete(Unit)
        runCurrent()

        assertEquals(listOf("position aaaaaaaaaaa 5000 $NOW"), dao.calls)
    }

    @Test
    fun `a mark whose write fails asks for no save`() = runTest {
        val dao = FakeWatchStateDao(markFails = true)
        // A supervisor, as the app's scope is, so the failed write fails only the mark.
        val scope = CoroutineScope(SupervisorJob() + StandardTestDispatcher(testScheduler))
        val repository =
            RoomWatchStateRepository(dao, FakeSubtitleSaves(dao.calls), FixedClock(NOW), scope)

        assertFailsWith<IllegalStateException> { repository.markWatched(VIDEO) }

        assertEquals(emptyList(), dao.calls)
    }

    @Test
    fun `a mark asks for the save even when the caller is cancelled after the write`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val dao = FakeWatchStateDao(gate = gate)
        val repository =
            RoomWatchStateRepository(
                dao,
                FakeSubtitleSaves(dao.calls),
                FixedClock(NOW),
                backgroundScope,
            )
        val caller = launch { repository.markWatched(VIDEO) }
        runCurrent()

        caller.cancel()
        gate.complete(Unit)
        runCurrent()

        assertEquals(listOf("watched aaaaaaaaaaa $NOW", "save aaaaaaaaaaa"), dao.calls)
    }
}
