package io.github.dewfallapp.core.data.subtitles

import io.github.dewfallapp.core.data.database.FixedClock
import io.github.dewfallapp.core.database.SubtitlesState
import io.github.dewfallapp.core.model.YouTubeError
import io.github.dewfallapp.core.model.YouTubeResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

/** How the overnight work tries the waiting subtitle saves again, and when it sends nothing. */
// runCurrent is still marked experimental.
@OptIn(ExperimentalCoroutinesApi::class)
internal class RoomSubtitleRetryTest : SubtitleSavesFixture() {
    @Test
    fun `the overnight retry tries the waiting saves, the one tried longest ago first`() = runTest {
        val dao = FakeSubtitlesDao()
        dao.rows[OTHER] = waitingRow(OTHER).copy(tries = 2, triedAt = EARLIER)
        dao.rows[ID] = waitingRow(ID).copy(tries = 1, triedAt = NOW)
        dao.rows[NEW] = waitingRow(NEW)
        val remote =
            FakeRemote(
                tracks =
                    mutableListOf(
                        YouTubeResult.Success(emptyList()),
                        YouTubeResult.Failure(YouTubeError.PRIVATE),
                        YouTubeResult.Success(listOf(track("en"))),
                    ),
                lines = mutableListOf(YouTubeResult.Success(LINES)),
            )

        saves(dao, remote).retryWaiting(0)

        // A save never tried comes first, then the one tried longest ago. A failure about one
        // video doesn't stop the others.
        assertEquals(SubtitlesState.NONE, dao.rows.getValue(NEW).state)
        assertEquals(SubtitlesState.UNAVAILABLE, dao.rows.getValue(OTHER).state)
        assertEquals(SubtitlesState.SAVED, dao.rows.getValue(ID).state)
        assertTrue(logLines.any { "Waiting subtitle saves tried tried=3 waiting=3" in it })
    }

    @Test
    fun `the overnight retry stops when nothing from YouTube loads`() = runTest {
        val dao = FakeSubtitlesDao()
        dao.rows[NEW] = waitingRow(NEW)
        dao.rows[ID] = waitingRow(ID).copy(tries = 1, triedAt = NOW)
        val remote = FakeRemote(tracks = mutableListOf(YouTubeResult.Failure(YouTubeError.BLOCKED)))

        saves(dao, remote).retryWaiting(0)

        assertEquals(listOf("tracks"), remote.calls)
        assertEquals(1, dao.rows.getValue(NEW).tries)
        assertEquals(1, dao.rows.getValue(ID).tries)
    }

    @Test
    fun `the overnight retry also stops at NETWORK from the details and BROKEN from the tracks`() =
        runTest {
            val fromDetails = FakeSubtitlesDao()
            fromDetails.rows[NEW] = waitingRow(NEW)
            fromDetails.rows[ID] = waitingRow(ID).copy(tries = 1, triedAt = NOW)
            val detailsRemote = FakeRemote()
            val fromTracks = FakeSubtitlesDao()
            fromTracks.rows[NEW] = waitingRow(NEW)
            fromTracks.rows[ID] = waitingRow(ID).copy(tries = 1, triedAt = NOW)
            val tracksRemote =
                FakeRemote(tracks = mutableListOf(YouTubeResult.Failure(YouTubeError.BROKEN)))

            saves(fromDetails, detailsRemote, details = YouTubeResult.Failure(YouTubeError.NETWORK))
                .retryWaiting(0)
            saves(fromTracks, tracksRemote).retryWaiting(0)

            // The first try fails at the details, so no track list is asked for, and the second
            // save isn't tried.
            assertEquals(emptyList(), detailsRemote.calls)
            assertEquals(1, fromDetails.rows.getValue(NEW).tries)
            assertEquals(1, fromDetails.rows.getValue(ID).tries)
            assertEquals(listOf("tracks"), tracksRemote.calls)
            assertEquals(1, fromTracks.rows.getValue(NEW).tries)
            assertEquals(1, fromTracks.rows.getValue(ID).tries)
        }

    @Test
    fun `the overnight retry skips a save that an earlier try ended or used up`() = runTest {
        val dao = FakeSubtitlesDao()
        dao.rows[NEW] = waitingRow(NEW)
        dao.rows[OTHER] = waitingRow(OTHER).copy(tries = 1, triedAt = EARLIER)
        dao.rows[ID] = waitingRow(ID).copy(tries = 1, triedAt = NOW)
        // While the first save's try runs, other tries end the second save and use up the third,
        // as a watch save that held the lock when the overnight work read the list would.
        val remote =
            FakeRemote(
                tracks = mutableListOf(YouTubeResult.Success(emptyList())),
                onTracks = {
                    dao.rows[OTHER] = dao.rows.getValue(OTHER).copy(state = SubtitlesState.NONE)
                    dao.rows[ID] = dao.rows.getValue(ID).copy(tries = SAVE_TRIES)
                },
            )

        saves(dao, remote).retryWaiting(0)

        assertEquals(listOf("tracks"), remote.calls)
        assertEquals(SubtitlesState.NONE, dao.rows.getValue(NEW).state)
        assertEquals(SubtitlesState.NONE, dao.rows.getValue(OTHER).state)
        assertEquals(1, dao.rows.getValue(OTHER).tries)
        assertEquals(SubtitlesState.WAITING, dao.rows.getValue(ID).state)
        assertEquals(SAVE_TRIES, dao.rows.getValue(ID).tries)
        assertTrue(logLines.any { "Waiting subtitle saves tried tried=1 waiting=3" in it })
    }

    @Test
    fun `the overnight retry leaves a save that had its 6 tries`() = runTest {
        val dao = FakeSubtitlesDao()
        dao.rows[ID] = waitingRow(ID).copy(tries = SAVE_TRIES, triedAt = EARLIER)
        val remote = FakeRemote()

        saves(dao, remote).retryWaiting(0)

        assertEquals(emptyList(), remote.calls)
        assertEquals(SAVE_TRIES, dao.rows.getValue(ID).tries)
    }

    @Test
    fun `the overnight retry throws when the database fails`() = runTest {
        val dao = FakeSubtitlesDao(failedError = IllegalStateException("database"))
        dao.rows[ID] = waitingRow(ID)
        val remote = FakeRemote(tracks = mutableListOf(YouTubeResult.Failure(YouTubeError.NETWORK)))

        assertFailsWith<IllegalStateException> { saves(dao, remote).retryWaiting(0) }
    }

    @Test
    fun `after a download's save that YouTube blocked or broke, the retry sends nothing`() =
        runTest {
            for (error in listOf(YouTubeError.BLOCKED, YouTubeError.NETWORK, YouTubeError.BROKEN)) {
                logLines.clear()
                val dao = FakeSubtitlesDao()
                val waiting = waitingRow(OTHER).copy(tries = 2, triedAt = EARLIER)
                dao.rows[OTHER] = waiting
                val remote = failingRemote(error)
                val saves = saves(dao, remote)
                val start = saves.youTubeFailures()

                saves.afterDownload(VIDEO)
                saves.retryWaiting(start)

                // Only the download's own save asked for its tracks.
                assertEquals(listOf("tracks"), remote.calls)
                assertEquals(waiting, dao.rows.getValue(OTHER))
                assertEquals(1, dao.rows.getValue(ID).tries)
                assertEquals(
                    "Dewfall.Subtitles Waiting subtitle saves skipped waiting=2",
                    logLines.last(),
                )
            }
        }

    @Test
    fun `the next run tries the saves that a blocked run skipped`() = runTest {
        val dao = FakeSubtitlesDao()
        dao.rows[OTHER] = waitingRow(OTHER).copy(tries = 2, triedAt = EARLIER)
        val remote = failingRemote(YouTubeError.BLOCKED, thenSaves = 2)
        val saves = saves(dao, remote)
        val firstRun = saves.youTubeFailures()
        saves.afterDownload(VIDEO)
        saves.retryWaiting(firstRun)
        assertEquals(SubtitlesState.WAITING, dao.rows.getValue(OTHER).state)

        saves.retryWaiting(saves.youTubeFailures())

        assertEquals(SubtitlesState.SAVED, dao.rows.getValue(OTHER).state)
        assertEquals(2, dao.rows.getValue(OTHER).tries)
        assertEquals(SubtitlesState.SAVED, dao.rows.getValue(ID).state)
    }

    @Test
    fun `a new process tries the saves after a failure in the old one`() = runTest {
        val dao = FakeSubtitlesDao()
        saves(dao, failingRemote(YouTubeError.BLOCKED)).afterDownload(VIDEO)

        val restarted = saves(dao, savingRemote())
        restarted.retryWaiting(restarted.youTubeFailures())

        assertEquals(SubtitlesState.SAVED, dao.rows.getValue(ID).state)
    }

    @Test
    fun `a private video or a database failure doesn't hold the retry back`() = runTest {
        val privateDao = FakeSubtitlesDao()
        privateDao.rows[OTHER] = waitingRow(OTHER)
        val privateSaves = saves(privateDao, failingRemote(YouTubeError.PRIVATE, thenSaves = 1))
        val brokenDao = FakeSubtitlesDao(saveError = IllegalStateException("database"))
        brokenDao.rows[OTHER] = waitingRow(OTHER)
        val brokenRemote =
            FakeRemote(
                tracks = MutableList(3) { YouTubeResult.Success(listOf(track("en"))) },
                lines = MutableList(3) { YouTubeResult.Success(LINES) },
            )
        val brokenSaves = saves(brokenDao, brokenRemote)

        privateSaves.afterDownload(VIDEO)
        privateSaves.retryWaiting(0)
        brokenSaves.afterDownload(VIDEO)
        brokenSaves.retryWaiting(0)

        assertEquals(SubtitlesState.SAVED, privateDao.rows.getValue(OTHER).state)
        // The download's save and the retry's two each read the tracks and the lines.
        assertEquals(3, brokenRemote.calls.count { it == "tracks" })
        assertEquals(1, brokenDao.rows.getValue(OTHER).tries)
        assertEquals(2, brokenDao.rows.getValue(ID).tries)
    }

    @Test
    fun `a watch mark's save that is blocked while the retry waits for it holds the retry back`() =
        runTest {
            val dao = FakeSubtitlesDao()
            dao.rows[OTHER] = waitingRow(OTHER).copy(tries = 1, triedAt = EARLIER)
            val gate = CompletableDeferred<Unit>()
            val remote = failingRemote(YouTubeError.BLOCKED, thenSaves = 1, gate = gate)
            val saves = saves(dao, remote)
            val start = saves.youTubeFailures()
            saves.afterWatched(VIDEO)
            runCurrent()
            val retry = launch { saves.retryWaiting(start) }
            runCurrent()

            gate.complete(Unit)
            retry.join()

            assertEquals(listOf("tracks"), remote.calls)
            assertEquals(1, dao.rows.getValue(OTHER).tries)
        }

    @Test
    fun `a watch mark's save that is blocked between two tries stops the rest`() = runTest {
        val dao = FakeSubtitlesDao()
        dao.rows[NEW] = waitingRow(NEW)
        dao.rows[OTHER] = waitingRow(OTHER).copy(tries = 1, triedAt = EARLIER)
        val gate = CompletableDeferred<Unit>()
        val remote =
            FakeRemote(
                tracks =
                    mutableListOf(
                        YouTubeResult.Success(emptyList()),
                        YouTubeResult.Failure(YouTubeError.BLOCKED),
                    ),
                gate = gate,
            )
        val saves = saves(dao, remote)
        val retry = launch { saves.retryWaiting(0) }
        runCurrent()
        // The mark's save waits for the lock that the retry's first try holds, and gets it next.
        saves.afterWatched(VIDEO)
        runCurrent()

        gate.complete(Unit)
        retry.join()

        assertEquals(listOf("tracks", "tracks"), remote.calls)
        assertEquals(SubtitlesState.NONE, dao.rows.getValue(NEW).state)
        assertEquals(1, dao.rows.getValue(OTHER).tries)
        assertTrue(logLines.any { "Waiting subtitle saves tried tried=1 waiting=2" in it })
    }

    @Test
    fun `a clock that moves during the run neither hides a failure nor invents one`() = runTest {
        val dao = FakeSubtitlesDao()
        dao.rows[OTHER] = waitingRow(OTHER).copy(tries = 1, triedAt = EARLIER)
        val clock = FixedClock(NOW)
        val remote = failingRemote(YouTubeError.BLOCKED, thenSaves = 2)
        val saves = saves(dao, remote, clock = clock)
        val start = saves.youTubeFailures()

        clock.now = NOW - 1.hours
        saves.afterDownload(VIDEO)
        saves.retryWaiting(start)
        assertEquals(listOf("tracks"), remote.calls)

        // The next run starts at a time before the failure's.
        clock.now = NOW - 2.hours
        saves.retryWaiting(saves.youTubeFailures())
        assertEquals(SubtitlesState.SAVED, dao.rows.getValue(OTHER).state)
    }

    @Test
    fun `a blocked save whose write fails still holds the retry back`() = runTest {
        val dao = FakeSubtitlesDao(failedError = IllegalStateException("database"))
        dao.rows[OTHER] = waitingRow(OTHER)
        val remote = failingRemote(YouTubeError.BLOCKED)
        val saves = saves(dao, remote)

        saves.afterDownload(VIDEO)
        saves.retryWaiting(0)

        assertEquals(listOf("tracks"), remote.calls)
    }
}
