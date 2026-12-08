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

    /** Runs the app's download of video [n] to [bytes] and meets the limit there. */
    private suspend fun meetLimit(n: Int, bytes: Long = 0) {
        app.markAppDownloading(videoId(n), TUESDAY)
        queue.setProgress(videoId(n), bytes, TUESDAY)
        queue.waitForSpace(videoId(n), youtubeTries = 0, TUESDAY)
    }

    /** Claims the waiting download of video [n] for the app's run again. */
    private suspend fun claim(n: Int) = app.markAppDownloading(videoId(n), WEDNESDAY)

    private suspend fun wait() = downloads.spaceWait().first()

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

        assertEquals(1, queue.waitForSpace(videoId(3), youtubeTries = 2, WEDNESDAY))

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
        downloads.markSpaceWaitNotified()

        meetLimit(1, bytes = 100)

        assertEquals(SpaceWaitRow(exists = true, holds = true, notified = true, 1), wait())
    }

    @Test
    fun aNewerRowThatMeetsTheLimitJoinsTheWait() = runTest {
        queueForApp(1)
        meetLimit(1, bytes = 100)
        downloads.markSpaceWaitNotified()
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
        downloads.endSpaceWaitIfOver()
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
        downloads.endSpaceWaitIfOver()
        queueForApp(2)

        assertEquals(SpaceWaitRow(exists = false, holds = false, notified = false, 1), wait())
    }

    @Test
    fun meetingTheLimitAfterAWaitEndedBeginsANewOne() = runTest {
        queueForApp(1, 2)
        meetLimit(1)
        downloads.markSpaceWaitNotified()
        downloads.pause(videoId(1), WEDNESDAY)
        downloads.remove(videoId(2))
        downloads.endSpaceWaitIfOver()
        queueForApp(3)

        meetLimit(3)

        assertEquals(SpaceWaitRow(exists = true, holds = true, notified = false, 1), wait())
    }

    @Test
    fun aNewWaitOverAStaleOneKeepsTheNewRowsBytes() = runTest {
        queueForApp(1, 2)
        meetLimit(1, bytes = 100)
        downloads.markSpaceWaitNotified()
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
            downloads.markSpaceWaitNotified()
            claim(1)
            queue.setProgress(videoId(1), 180, WEDNESDAY)
            if (endedInBetween) downloads.endSpaceWaitIfOver()

            queue.waitForSpace(videoId(1), youtubeTries = 0, WEDNESDAY)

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

        assertEquals(0, queue.waitForSpace(videoId(1), youtubeTries = 0, TUESDAY))

        assertEquals(DownloadState.PAUSED, downloads.row(videoId(1))?.state)
        assertFalse(wait().exists)
    }

    @Test
    fun aUsersRowGoesBackWithNoWait() = runTest {
        downloads.request(waiting(videoId(1)))
        queue.claimNext(TUESDAY)

        assertEquals(1, queue.waitForSpace(videoId(1), youtubeTries = 0, TUESDAY))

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
        downloads.markSpaceWaitNotified()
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

        downloads.endSpaceWaitIfOver()

        assertTrue(wait().holds)
    }
}
