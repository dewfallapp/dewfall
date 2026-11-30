package io.github.dewfallapp.core.data.keep

import io.github.dewfallapp.core.data.database.FixedClock
import io.github.dewfallapp.core.database.KeptVideoDao
import io.github.dewfallapp.core.database.KeptVideoEntity
import io.github.dewfallapp.core.model.VideoId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private val NOW = Instant.parse("2026-11-30T12:00:00Z")
private val VIDEO = VideoId("aaaaaaaaaaa")
private val OTHER = VideoId("bbbbbbbbbbb")

/** Records each call as text, and can hold a write until the test lets it go. */
private class FakeKeptVideoDao(
    private val kept: Flow<Boolean> = flowOf(false),
    private val ids: Flow<List<String>> = flowOf(emptyList()),
    private val gate: CompletableDeferred<Unit>? = null,
) : KeptVideoDao() {
    val calls = mutableListOf<String>()

    override fun isKept(videoId: String): Flow<Boolean> {
        calls += "read $videoId"
        return kept
    }

    override fun keptIds(): Flow<List<String>> = ids

    override suspend fun keep(videoId: String, now: Instant) {
        gate?.await()
        calls += "keep $videoId $now"
    }

    override suspend fun clear(videoId: String) {
        gate?.await()
        calls += "clear $videoId"
    }

    override suspend fun insertIfMissing(row: KeptVideoEntity) = error("Not used")
}

// runCurrent is still marked experimental.
@OptIn(ExperimentalCoroutinesApi::class)
class RoomKeptVideosRepositoryTest {
    @Test
    fun `writes pass the ID and the clock's time`() = runTest {
        val dao = FakeKeptVideoDao()
        val repository = RoomKeptVideosRepository(dao, FixedClock(NOW), backgroundScope)

        repository.keep(VIDEO)
        repository.clear(VIDEO)

        assertEquals(listOf("keep aaaaaaaaaaa $NOW", "clear aaaaaaaaaaa"), dao.calls)
    }

    @Test
    fun `whether a video is kept comes back without repeats`() = runTest {
        val dao = FakeKeptVideoDao(kept = flowOf(false, true, true, false))
        val repository = RoomKeptVideosRepository(dao, FixedClock(NOW), backgroundScope)

        assertEquals(listOf(false, true, false), repository.isKept(VIDEO).toList())
        assertEquals(listOf("read aaaaaaaaaaa"), dao.calls)
    }

    @Test
    fun `the kept IDs come back as a set of video IDs, without repeats`() = runTest {
        val dao =
            FakeKeptVideoDao(
                ids =
                    flowOf(
                        emptyList(),
                        listOf("aaaaaaaaaaa", "bbbbbbbbbbb"),
                        listOf("bbbbbbbbbbb", "aaaaaaaaaaa"),
                        listOf("bbbbbbbbbbb"),
                    ),
            )
        val repository = RoomKeptVideosRepository(dao, FixedClock(NOW), backgroundScope)

        assertEquals(
            listOf(emptySet(), setOf(VIDEO, OTHER), setOf(OTHER)),
            repository.keptIds().toList(),
        )
    }

    @Test
    fun `a keep finishes when the caller is cancelled`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val dao = FakeKeptVideoDao(gate = gate)
        val repository = RoomKeptVideosRepository(dao, FixedClock(NOW), backgroundScope)
        val caller = launch { repository.keep(VIDEO) }
        runCurrent()

        caller.cancel()
        gate.complete(Unit)
        runCurrent()

        assertEquals(listOf("keep aaaaaaaaaaa $NOW"), dao.calls)
    }

    @Test
    fun `a clear finishes when the caller is cancelled`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val dao = FakeKeptVideoDao(gate = gate)
        val repository = RoomKeptVideosRepository(dao, FixedClock(NOW), backgroundScope)
        val caller = launch { repository.clear(VIDEO) }
        runCurrent()

        caller.cancel()
        gate.complete(Unit)
        runCurrent()

        assertEquals(listOf("clear aaaaaaaaaaa"), dao.calls)
    }
}
