package io.github.dewfallapp.core.database

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.dewfallapp.core.model.DownloadFailure
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith

/** The limit, in bytes, that the tests' downloads meet unless a test names another. */
private const val LIMIT = 10_000L

/** The downloads spec's wait for space, as the tables keep it. */
@RunWith(AndroidJUnit4::class)
class SpaceWaitDaoTest {
    private val database = inMemoryDatabase()
    private val downloads = database.downloadDao()
    private val queue = database.downloadQueueDao()
    private val app = database.appDownloadDao()
    private val cleanup = database.cleanupDao()

    @AfterTest fun closeDatabase() = database.close()

    /**
     * Inserts the app's own waiting downloads of the videos [ns], the first published first. It
     * skips AppDownloadDao.queueForApp, and so its end of a wait that stopped holding: a test of
     * that calls queueForApp itself.
     */
    private suspend fun queueForApp(vararg ns: Int) {
        app.insertAppRows(
            ns.map { waiting(videoId(it)).copy(byApp = true, publishedAt = MONDAY + it.hours) },
        )
    }

    /**
     * Runs the app's download of video [n] to [bytes] and meets the limit of [limit] bytes there,
     * or one that couldn't be read when it is null.
     */
    private suspend fun meetLimit(n: Int, bytes: Long = 0, limit: Long? = LIMIT) {
        app.markAppDownloading(videoId(n), TUESDAY)
        queue.setProgress(videoId(n), bytes, TUESDAY)
        queue.waitForSpace(videoId(n), youtubeTries = 0, limit, TUESDAY)
    }

    /** Claims the waiting download of video [n] for the app's run again. */
    private suspend fun claim(n: Int) = app.markAppDownloading(videoId(n), WEDNESDAY)

    /** The wait as the screens read it, without its ID and limit, which tests of those read. */
    private suspend fun wait() = downloads.spaceWait().first().copy(id = null, limitBytes = null)

    /** The wait's row as the database holds it, with its ID and limit. */
    private suspend fun waitRow() = downloads.spaceWait().first()

    /** Marks the wait that the database holds now notified, as the notice does after a post. */
    private suspend fun markNotified() =
        downloads.markSpaceWaitNotified(requireNotNull(waitRow().id))

    @Test
    fun noWaitAtFirst() = runTest {
        queueForApp(1)

        assertEquals(SpaceWaitRow(exists = false, holds = false, notified = false, 1), wait())
    }

    @Test
    fun meetingTheLimitPutsTheRowBackAndBeginsAWait() = runTest {
        queueForApp(1, 2, 3)
        app.markAppDownloading(videoId(3), TUESDAY)
        queue.setProgress(videoId(3), 300, TUESDAY)

        assertEquals(1, queue.waitForSpace(videoId(3), youtubeTries = 2, LIMIT, WEDNESDAY))

        val row = downloads.row(videoId(3))!!
        assertEquals(DownloadState.WAITING, row.state)
        assertEquals(300, row.downloadedBytes)
        assertEquals(2, row.youtubeTries)
        assertEquals(WEDNESDAY, row.updatedAt)
        assertEquals(300, row.spaceWaitBytes)
        assertEquals(SpaceWaitRow(exists = true, holds = true, notified = false, 3), wait())
    }

    @Test
    fun aLaterTryWithNoNewBytesKeepsTheWait() = runTest {
        queueForApp(1)
        meetLimit(1, bytes = 100)
        markNotified()

        meetLimit(1, bytes = 100)

        assertEquals(SpaceWaitRow(exists = true, holds = true, notified = true, 1), wait())
    }

    @Test
    fun aNewerRowThatMeetsTheLimitJoinsTheWait() = runTest {
        queueForApp(1)
        meetLimit(1, bytes = 100)
        markNotified()
        queueForApp(2)

        meetLimit(2, bytes = 50)

        assertEquals(50, downloads.row(videoId(2))?.spaceWaitBytes)
        assertEquals(SpaceWaitRow(exists = true, holds = true, notified = true, 2), wait())
    }

    @Test
    fun aClaimKeepsTheWait() = runTest {
        queueForApp(1)
        meetLimit(1, bytes = 100)

        claim(1)

        assertTrue(wait().holds)
    }

    @Test
    fun newBytesOfEitherRowThatMetTheLimitStopTheWait() = runTest {
        for (grown in listOf(1, 2)) {
            downloads.remove(videoId(1))
            downloads.remove(videoId(2))
            downloads.endSpaceWait()
            queueForApp(1, 2)
            meetLimit(1, bytes = 100)
            meetLimit(2, bytes = 200)

            claim(grown)
            queue.setProgress(videoId(grown), grown * 100L + 1, WEDNESDAY)

            assertFalse(wait().holds, "row $grown")
        }
    }

    @Test
    fun aWaitingRowThatTheUserTakesLeavesTheOthersWaiting() = runTest {
        queueForApp(1, 2, 3)
        meetLimit(3, bytes = 100)

        assertTrue(downloads.request(waiting(videoId(2), WEDNESDAY)))

        assertFalse(downloads.row(videoId(2))!!.byApp)
        assertEquals(SpaceWaitRow(exists = true, holds = true, notified = false, 2), wait())
        // Its new bytes, as the user's, take room rather than show that room came back.
        queue.claimNext(WEDNESDAY)
        queue.setProgress(videoId(2), 500, WEDNESDAY)
        assertTrue(wait().holds)
    }

    @Test
    fun theLastWaitingRowThatTheUserTakesStopsTheWait() = runTest {
        queueForApp(1)
        meetLimit(1, bytes = 100)
        assertTrue(wait().holds)

        assertTrue(downloads.request(waiting(videoId(1), WEDNESDAY)))

        assertEquals(SpaceWaitRow(exists = true, holds = false, notified = false, 0), wait())
        downloads.endSpaceWaitIfOver(limitBytes = null)
        assertEquals(SpaceWaitRow(exists = false, holds = false, notified = false, 0), wait())
    }

    @Test
    fun whatHappensToTheRowThatMetTheLimitLeavesTheOthersWaiting() = runTest {
        queueForApp(1, 2)
        meetLimit(2)
        downloads.pause(videoId(2), WEDNESDAY)
        assertTrue(wait().holds, "paused")

        downloads.requeue(videoId(2), WEDNESDAY)
        assertTrue(wait().holds, "resumed as the user's")
        queue.claimNext(WEDNESDAY)
        queue.setProgress(videoId(2), 500, WEDNESDAY)
        assertTrue(wait().holds, "the user's download grew")

        queue.fail(videoId(2), DownloadFailure.UNAVAILABLE, keepBytes = true, WEDNESDAY)
        assertTrue(wait().holds, "failed")

        queueForApp(3)
        meetLimit(3)
        downloads.remove(videoId(3))
        assertTrue(wait().holds, "cancelled with no bytes")
        assertEquals(1, wait().videos)
    }

    @Test
    fun aWaitWithNoAppRowLeftEndsAndStaysEnded() = runTest {
        queueForApp(1)
        meetLimit(1)
        downloads.pause(videoId(1), WEDNESDAY)

        assertEquals(SpaceWaitRow(exists = true, holds = false, notified = false, 0), wait())
        downloads.endSpaceWaitIfOver(limitBytes = null)
        queueForApp(2)

        assertEquals(SpaceWaitRow(exists = false, holds = false, notified = false, 1), wait())
    }

    @Test
    fun meetingTheLimitAfterAWaitEndedBeginsANewOne() = runTest {
        queueForApp(1, 2)
        meetLimit(1)
        markNotified()
        downloads.pause(videoId(1), WEDNESDAY)
        downloads.remove(videoId(2))
        downloads.endSpaceWaitIfOver(limitBytes = null)
        queueForApp(3)

        meetLimit(3)

        assertEquals(SpaceWaitRow(exists = true, holds = true, notified = false, 1), wait())
    }

    @Test
    fun aNewWaitOverAStaleOneKeepsTheNewRowsBytes() = runTest {
        queueForApp(1, 2)
        meetLimit(1, bytes = 100)
        markNotified()
        claim(1)
        queue.setProgress(videoId(1), 150, WEDNESDAY)

        meetLimit(2, bytes = 70)

        assertNull(downloads.row(videoId(1))?.spaceWaitBytes)
        assertEquals(70, downloads.row(videoId(2))?.spaceWaitBytes)
        assertEquals(SpaceWaitRow(exists = true, holds = true, notified = false, 2), wait())

        claim(2)
        queue.setProgress(videoId(2), 71, WEDNESDAY)
        assertFalse(wait().holds)
    }

    @Test
    fun aRowThatGrewAndMetTheLimitAgainBeginsANewWait() = runTest {
        for (endedInBetween in listOf(false, true)) {
            downloads.remove(videoId(1))
            downloads.endSpaceWait()
            queueForApp(1)
            meetLimit(1, bytes = 100)
            markNotified()
            claim(1)
            queue.setProgress(videoId(1), 180, WEDNESDAY)
            if (endedInBetween) downloads.endSpaceWaitIfOver(limitBytes = null)

            queue.waitForSpace(videoId(1), youtubeTries = 0, LIMIT, WEDNESDAY)

            assertEquals(180, downloads.row(videoId(1))?.spaceWaitBytes)
            assertEquals(
                SpaceWaitRow(exists = true, holds = true, notified = false, 1),
                wait(),
                "ended in between: $endedInBetween",
            )
        }
    }

    @Test
    fun aRowPausedBeforeItMeetsTheLimitBeginsNoWait() = runTest {
        queueForApp(1)
        app.markAppDownloading(videoId(1), TUESDAY)
        downloads.pause(videoId(1), TUESDAY)

        assertEquals(0, queue.waitForSpace(videoId(1), youtubeTries = 0, LIMIT, TUESDAY))

        assertEquals(DownloadState.PAUSED, downloads.row(videoId(1))?.state)
        assertFalse(wait().exists)
    }

    @Test
    fun aUsersRowGoesBackWithNoWait() = runTest {
        downloads.request(waiting(videoId(1)))
        queue.claimNext(TUESDAY)

        assertEquals(1, queue.waitForSpace(videoId(1), youtubeTries = 0, LIMIT, TUESDAY))

        assertEquals(DownloadState.WAITING, downloads.row(videoId(1))?.state)
        assertFalse(wait().exists)
    }

    @Test
    fun removingADownloadWithBytesEndsTheWait() = runTest {
        queueForApp(1, 2)
        meetLimit(2, bytes = 100)

        downloads.remove(videoId(2))

        assertFalse(wait().exists)
    }

    @Test
    fun aRowWhoseFilesStartAgainEndsTheWaitWithItsFirstNewBytes() = runTest {
        queueForApp(1, 2)
        meetLimit(2, bytes = 100)
        claim(2)

        queue.clearFormats(videoId(2), WEDNESDAY)

        assertEquals(0, downloads.row(videoId(2))?.spaceWaitBytes)
        assertNull(downloads.row(videoId(1))?.spaceWaitBytes)
        assertTrue(wait().holds)

        queue.setProgress(videoId(2), 50, WEDNESDAY)

        assertFalse(wait().holds)
    }

    @Test
    fun aRowWhoseFilesStartAgainAfterTheWaitStoppedHoldingKeepsItEnded() = runTest {
        queueForApp(1, 2)
        meetLimit(2, bytes = 100)
        claim(2)
        queue.setProgress(videoId(2), 150, WEDNESDAY)
        assertFalse(wait().holds)

        queue.clearFormats(videoId(2), WEDNESDAY)

        assertFalse(wait().exists)
        assertNull(downloads.row(videoId(2))?.spaceWaitBytes)
        assertFalse(wait().holds)
    }

    @Test
    fun aFailureThatDeletesTheFilesAfterTheWaitStoppedHoldingKeepsItEnded() = runTest {
        queueForApp(1, 2)
        meetLimit(2, bytes = 100)
        claim(2)
        queue.setProgress(videoId(2), 150, WEDNESDAY)
        assertFalse(wait().holds)

        queue.fail(videoId(2), DownloadFailure.UNAVAILABLE, keepBytes = false, WEDNESDAY)

        assertFalse(wait().exists)
        assertFalse(wait().holds)
    }

    @Test
    fun aResumeAsTheUsersAfterTheWaitStoppedHoldingKeepsItEnded() = runTest {
        queueForApp(1, 2)
        meetLimit(2, bytes = 100)
        claim(2)
        queue.setProgress(videoId(2), 150, WEDNESDAY)
        downloads.pause(videoId(2), WEDNESDAY)
        assertFalse(wait().holds)

        downloads.request(waiting(videoId(2)))

        assertEquals(false, downloads.row(videoId(2))?.byApp)
        assertFalse(wait().exists)
        assertFalse(wait().holds)
    }

    @Test
    fun aRowQueuedAfterTheWaitStoppedHoldingDoesNotBringItBack() = runTest {
        queueForApp(1)
        meetLimit(1, bytes = 100)
        markNotified()
        downloads.pause(videoId(1), WEDNESDAY)
        assertTrue(wait().exists)
        assertFalse(wait().holds)

        // As the overnight work queues: AppDownloadDao's transaction, not the test's own insert.
        app.queueForApp(listOf(waiting(videoId(2)).copy(byApp = true)))

        assertEquals(SpaceWaitRow(exists = false, holds = false, notified = false, 1), wait())
        assertNull(downloads.row(videoId(1))?.spaceWaitBytes)
    }

    @Test
    fun cleanupThatDeletesADownloadEndsTheWait() = runTest {
        downloads.request(waiting(videoId(3)))
        queue.claimNext(MONDAY)
        queue.finish(videoId(3), bytes = 500, MONDAY)
        queueForApp(1, 2)
        meetLimit(2, bytes = 100)

        assertEquals(0, cleanup.removeForCleanup(null, MONDAY - 1.hours, null).size)
        assertTrue(wait().holds)

        assertEquals(1, cleanup.removeForCleanup(null, WEDNESDAY, null).size)
        assertFalse(wait().exists)
        assertNull(downloads.row(videoId(2))?.spaceWaitBytes)
    }

    @Test
    fun anAppDownloadThatFinishesEndsTheWait() = runTest {
        queueForApp(1, 2)
        meetLimit(2)
        claim(1)

        queue.finish(videoId(1), bytes = 500, WEDNESDAY)

        assertFalse(wait().exists)
        assertNull(downloads.row(videoId(2))?.spaceWaitBytes)
    }

    @Test
    fun aUsersFinishAndACancelWithNoBytesKeepTheWait() = runTest {
        queueForApp(1, 2)
        meetLimit(2)
        downloads.request(waiting(videoId(3)))
        queue.claimNext(TUESDAY)

        queue.finish(videoId(3), bytes = 500, WEDNESDAY)
        downloads.remove(videoId(1))

        assertTrue(wait().holds)
    }

    @Test
    fun endingAWaitThatHoldsOnlyIfOverLeavesIt() = runTest {
        queueForApp(1)
        meetLimit(1)

        downloads.endSpaceWaitIfOver(limitBytes = null)

        assertTrue(wait().holds)
    }

    @Test
    fun aWaitAfterAnEndedOneGetsAnotherId() = runTest {
        queueForApp(1)
        meetLimit(1)
        val first = requireNotNull(waitRow().id)
        downloads.endSpaceWait()

        meetLimit(1)

        val second = requireNotNull(waitRow().id)
        // AUTOINCREMENT: the only row's ID isn't given again after it was deleted.
        assertTrue(second > first, "$second after $first")
    }

    @Test
    fun aLateMarkOfAnEndedWaitLeavesTheNewOneUnnotified() = runTest {
        queueForApp(1)
        meetLimit(1)
        val ended = requireNotNull(waitRow().id)
        downloads.endSpaceWait()
        meetLimit(1)

        assertEquals(0, downloads.markSpaceWaitNotified(ended))

        assertFalse(waitRow().notified)
        assertEquals(1, downloads.markSpaceWaitNotified(requireNotNull(waitRow().id)))
        assertTrue(waitRow().notified)
    }

    @Test
    fun aWaitKeepsTheLimitItsDownloadsMet() = runTest {
        queueForApp(1, 2)
        meetLimit(2, limit = LIMIT)

        assertEquals(LIMIT, waitRow().limitBytes)
    }

    @Test
    fun aTryAtALowerOrEqualLimitKeepsTheWaitAndItsLimit() = runTest {
        queueForApp(1, 2)
        meetLimit(2)
        markNotified()
        val id = waitRow().id

        meetLimit(1, limit = LIMIT)
        meetLimit(1, limit = LIMIT / 2)
        meetLimit(1, limit = null)

        assertEquals(id, waitRow().id)
        assertEquals(LIMIT, waitRow().limitBytes)
        assertTrue(waitRow().notified)
        assertTrue(waitRow().holds)
    }

    @Test
    fun aTryAtAHigherLimitBeginsANewUnnotifiedWait() = runTest {
        queueForApp(1, 2)
        meetLimit(2)
        markNotified()
        val id = requireNotNull(waitRow().id)

        meetLimit(1, limit = LIMIT * 2)

        val row = waitRow()
        assertTrue(requireNotNull(row.id) > id)
        assertEquals(LIMIT * 2, row.limitBytes)
        assertFalse(row.notified)
        assertTrue(row.holds)
        // The old wait's bytes are gone with it; only the new try's row keeps its own.
        assertNull(downloads.row(videoId(2))?.spaceWaitBytes)
        assertEquals(0, downloads.row(videoId(1))?.spaceWaitBytes)
    }

    @Test
    fun aTryThatReadsALimitRecordsItOnAWaitThatHadNone() = runTest {
        queueForApp(1, 2)
        meetLimit(2, limit = null)
        val id = waitRow().id
        assertNull(waitRow().limitBytes)

        meetLimit(1, limit = LIMIT)

        assertEquals(id, waitRow().id)
        assertEquals(LIMIT, waitRow().limitBytes)
    }

    @Test
    fun aRaiseEndsOnlyAWaitUnderTheNewLimit() = runTest {
        queueForApp(1)
        meetLimit(1, limit = LIMIT * 2)

        // A try recorded this wait at the raised limit, after the settings were written.
        downloads.endSpaceWaitUnder(LIMIT * 2)
        assertTrue(waitRow().holds)

        downloads.endSpaceWaitUnder(LIMIT * 2 + 1)
        assertFalse(waitRow().exists)
        assertNull(downloads.row(videoId(1))?.spaceWaitBytes)
    }

    @Test
    fun aRaiseEndsAWaitWhoseDownloadsMetNoReadableLimit() = runTest {
        queueForApp(1)
        meetLimit(1, limit = null)

        downloads.endSpaceWaitUnder(1)

        assertFalse(waitRow().exists)
    }

    @Test
    fun anEndIfOverEndsAWaitUnderAHigherLimitOnly() = runTest {
        queueForApp(1)
        meetLimit(1)

        for (limit in listOf(LIMIT, LIMIT / 2, null)) {
            downloads.endSpaceWaitIfOver(limit)
            assertTrue(waitRow().holds, "at $limit")
        }

        downloads.endSpaceWaitIfOver(LIMIT + 1)
        assertFalse(waitRow().exists)
        assertNull(downloads.row(videoId(1))?.spaceWaitBytes)
    }

    @Test
    fun anEndIfOverOfAnEndedWaitKeepsTheNewOne() = runTest {
        queueForApp(1)
        meetLimit(1)
        val ended = requireNotNull(waitRow().id)
        downloads.endSpaceWait()
        // A new wait meets a lower limit, after the retry read a higher one for the ended wait.
        meetLimit(1, bytes = 100, limit = LIMIT / 2)
        val current = requireNotNull(waitRow().id)

        downloads.endSpaceWaitIfOver(ended, LIMIT * 2)

        assertEquals(current, waitRow().id)
        assertTrue(waitRow().holds)
        assertEquals(100L, downloads.row(videoId(1))?.spaceWaitBytes)

        downloads.endSpaceWaitIfOver(current, LIMIT * 2)

        assertFalse(waitRow().exists)
        assertNull(downloads.row(videoId(1))?.spaceWaitBytes)
    }

    @Test
    fun anEndIfOverKeepsAWaitWhoseDownloadsMetNoReadableLimit() = runTest {
        queueForApp(1)
        meetLimit(1, limit = null)

        downloads.endSpaceWaitIfOver(LIMIT * 5)

        assertTrue(waitRow().holds)
    }
}
