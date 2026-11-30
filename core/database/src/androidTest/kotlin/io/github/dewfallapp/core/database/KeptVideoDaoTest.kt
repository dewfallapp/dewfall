package io.github.dewfallapp.core.database

import androidx.room3.useReaderConnection
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith

/** The cleanup spec's requirements about remembering which videos are kept. */
@RunWith(AndroidJUnit4::class)
class KeptVideoDaoTest {
    private val database = inMemoryDatabase()
    private val kept = database.keptVideoDao()
    private val video = videoId(1)

    @AfterTest fun closeDatabase() = database.close()

    /** The time the table holds for [videoId], read straight from it. */
    private suspend fun keptAt(videoId: String) = database.useReaderConnection { connection ->
        connection.usePrepared("SELECT kept_at FROM kept_videos WHERE video_id = ?") { statement ->
            statement.bindText(1, videoId)
            if (statement.step()) statement.getLong(0) else null
        }
    }

    @Test
    fun aVideoNeverKeptIsNotKept() = runTest {
        kept.keep(videoId(2), MONDAY)

        assertFalse(kept.isKept(video).first())
        assertEquals(listOf(videoId(2)), kept.keptIds().first())
    }

    @Test
    fun keepingAVideoKeepsItWithItsTime() = runTest {
        kept.keep(video, MONDAY)

        assertTrue(kept.isKept(video).first())
        assertEquals(listOf(video), kept.keptIds().first())
        assertEquals(MONDAY.toEpochMilliseconds(), keptAt(video))
    }

    @Test
    fun keepingAgainKeepsTheFirstTime() = runTest {
        kept.keep(video, MONDAY)

        kept.keep(video, WEDNESDAY)

        assertEquals(MONDAY.toEpochMilliseconds(), keptAt(video))
        assertEquals(listOf(video), kept.keptIds().first())
    }

    @Test
    fun clearingRemovesTheMark() = runTest {
        kept.keep(video, MONDAY)
        kept.keep(videoId(2), MONDAY)

        kept.clear(video)

        assertFalse(kept.isKept(video).first())
        assertNull(keptAt(video))
        assertEquals(listOf(videoId(2)), kept.keptIds().first())
    }

    @Test
    fun keepingAfterClearingHasTheNewTime() = runTest {
        kept.keep(video, MONDAY)
        kept.clear(video)

        kept.keep(video, WEDNESDAY)

        assertEquals(WEDNESDAY.toEpochMilliseconds(), keptAt(video))
    }

    @Test
    fun clearingAVideoNotKeptChangesNothing() = runTest {
        kept.keep(videoId(2), MONDAY)

        kept.clear(video)

        assertEquals(listOf(videoId(2)), kept.keptIds().first())
    }

    @Test
    fun aMarkNeedsNoSavedVideoChannelOrDownload() = runTest {
        kept.keep(video, MONDAY)

        assertNull(database.videoDao().video(video))
        assertNull(database.downloadDao().row(video))
        assertTrue(kept.isKept(video).first())
    }

    @Test
    fun keepingAndClearingLeaveTheWatchStateAndTheDownload() = runTest {
        val states = database.watchStateDao()
        val downloads = database.downloadDao()
        states.savePosition(video, 60_000, MONDAY)
        states.markWatched(video, TUESDAY)
        downloads.request(waiting(video))
        val stateBefore = states.watchState(video).first()
        val downloadBefore = downloads.row(video)

        kept.keep(video, WEDNESDAY)
        assertEquals(stateBefore, states.watchState(video).first())
        assertEquals(downloadBefore, downloads.row(video))

        kept.clear(video)
        assertEquals(stateBefore, states.watchState(video).first())
        assertEquals(downloadBefore, downloads.row(video))
    }

    @Test
    fun keepingAnUnplayedVideoGivesItNoWatchState() = runTest {
        kept.keep(video, MONDAY)

        assertNull(database.watchStateDao().watchState(video).first())
    }

    @Test
    fun removingTheDownloadOrMarkingWatchedLeavesTheMark() = runTest {
        val downloads = database.downloadDao()
        downloads.request(waiting(video))
        kept.keep(video, MONDAY)

        downloads.remove(video)
        database.watchStateDao().markWatched(video, TUESDAY)
        database.watchStateDao().markUnwatched(video, WEDNESDAY)

        assertTrue(kept.isKept(video).first())
        assertEquals(MONDAY.toEpochMilliseconds(), keptAt(video))
    }
}
