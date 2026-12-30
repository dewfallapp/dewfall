package io.github.dewfallapp.core.data.subtitles

import io.github.dewfallapp.core.database.SubtitleLineEntity
import io.github.dewfallapp.core.database.SubtitlesDao
import io.github.dewfallapp.core.database.VideoSubtitlesEntity
import io.github.dewfallapp.core.model.SubtitleRetention
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest

private val RUN_START = Instant.parse("2026-12-13T02:00:00Z")

/** A choice for the deletion that never changes; null stands for settings that can't be read. */
private class FixedRetention(choice: SubtitleRetention?) : SubtitleRetentionRepository {
    override val retention: Flow<SubtitleRetention> = flowOf(choice ?: SubtitleRetention.DEFAULT)
    override val retentionForDeletion: Flow<SubtitleRetention?> = flowOf(choice)

    override suspend fun setRetention(choice: SubtitleRetention) = error("Not a screen")
}

/** Records each delete by age and answers [deleted]; every other query fails the test. */
private class DeletingDao(
    private val deleted: Int = 0,
    private val error: Throwable? = null,
) : SubtitlesDao() {
    val deletes = mutableListOf<Pair<Instant, Int>>()

    override suspend fun deleteOlderThan(cutoff: Instant, maxTries: Int): Int {
        error?.let { throw it }
        deletes += cutoff to maxTries
        return deleted
    }

    override suspend fun state(videoId: String) = unused()

    override suspend fun lines(videoId: String) = unused()

    override suspend fun waiting(maxTries: Int) = unused()

    override suspend fun insertIfMissing(row: VideoSubtitlesEntity) = unused()

    override suspend fun waitAgain(videoId: String) = unused()

    override suspend fun deleteLines(videoId: String) = unused()

    override suspend fun insertLines(lines: List<SubtitleLineEntity>) = unused()

    override suspend fun update(row: VideoSubtitlesEntity) = unused()

    override suspend fun setNone(videoId: String, now: Instant) = unused()

    override suspend fun setUnavailable(videoId: String, now: Instant) = unused()

    override suspend fun failed(videoId: String, now: Instant) = unused()

    private fun unused(): Nothing = error("The deletion uses only deleteOlderThan")
}

class RoomOldSubtitlesTest {
    @Test
    fun `each finite choice deletes what was saved before its cutoff`() = runTest {
        val cutoffs =
            mapOf(
                SubtitleRetention.THREE_MONTHS to Instant.parse("2026-09-14T02:00:00Z"),
                SubtitleRetention.SIX_MONTHS to Instant.parse("2026-06-16T02:00:00Z"),
                SubtitleRetention.ONE_YEAR to Instant.parse("2025-12-13T02:00:00Z"),
            )
        for ((choice, cutoff) in cutoffs) {
            val dao = DeletingDao(deleted = 12)

            val deleted = RoomOldSubtitles(FixedRetention(choice), dao).deleteOld(RUN_START)

            assertEquals(12, deleted)
            // A waiting save goes only once it has failed 6 times in all, the spec's number, which
            // is written out here so a change of SAVE_TRIES fails.
            assertEquals(listOf(cutoff to 6), dao.deletes)
        }
    }

    @Test
    fun `forever deletes nothing`() = runTest {
        val dao = DeletingDao()

        assertEquals(
            0,
            RoomOldSubtitles(FixedRetention(SubtitleRetention.FOREVER), dao).deleteOld(RUN_START),
        )
        assertEquals(emptyList(), dao.deletes)
    }

    @Test
    fun `a choice that can't be read deletes nothing`() = runTest {
        val dao = DeletingDao()

        assertEquals(0, RoomOldSubtitles(FixedRetention(null), dao).deleteOld(RUN_START))
        assertEquals(emptyList(), dao.deletes)
    }

    @Test
    fun `a database failure propagates`() = runTest {
        val dao = DeletingDao(error = IllegalStateException("closed"))

        assertFailsWith<IllegalStateException> {
            RoomOldSubtitles(FixedRetention(SubtitleRetention.ONE_YEAR), dao).deleteOld(RUN_START)
        }
    }
}
