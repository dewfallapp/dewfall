package io.github.dewfallapp.fake

import io.github.dewfallapp.core.database.SubtitleMatchRow
import io.github.dewfallapp.core.database.SubtitleSearchDao
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.Flow

/**
 * The emulator tests' SubtitleSearchDao: the in-memory database's own, which counts every search,
 * so a test can check that Search subtitles doesn't search again after a restore. Every other call
 * goes straight to [dao]. See docs/testing.md#the-fakes.
 */
class CountingSubtitleSearchDao(private val dao: SubtitleSearchDao) : SubtitleSearchDao() {
    private val searches = AtomicInteger()

    /** How many searches reached the database. */
    val searchCount: Int
        get() = searches.get()

    override suspend fun search(match: String, limit: Int): List<SubtitleMatchRow> {
        searches.incrementAndGet()
        return dao.search(match, limit)
    }

    override fun savedVideoIds(): Flow<List<String>> = dao.savedVideoIds()

    override fun coveredVideoIds(): Flow<List<String>> = dao.coveredVideoIds()
}
