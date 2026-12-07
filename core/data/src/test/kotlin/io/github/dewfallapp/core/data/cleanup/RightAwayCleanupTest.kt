package io.github.dewfallapp.core.data.cleanup

import io.github.dewfallapp.core.data.download.FakeDownloadDao
import io.github.dewfallapp.core.logging.LogLevel
import io.github.dewfallapp.core.logging.LogWriter
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.CleanupRun
import io.github.dewfallapp.core.model.CleanupSettings
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.core.model.WatchedCleanup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

/** Counts the "Right away" runs, which throw while [failures] is above 0. */
private class FakeCleanup : Cleanup {
    var runs = 0
    var failures = 0

    override suspend fun startNight(runStart: Instant) = error("Not used")

    override suspend fun runOvernight(night: CleanupRun.Overnight?) = error("Not used")

    override suspend fun runRightAway(): Int {
        runs++
        if (failures > 0) {
            failures--
            throw IllegalStateException("disk I/O error")
        }
        return 0
    }
}

private val RIGHT_AWAY = CleanupSettings(WatchedCleanup.RIGHT_AWAY, clearUnwatched = false)
private const val A = "aaaaaaaaaaa"
private const val B = "bbbbbbbbbbb"

// runCurrent and advanceTimeBy are still marked experimental.
@OptIn(ExperimentalCoroutinesApi::class)
class RightAwayCleanupTest {
    private val settings = FakeCleanupSettings(RIGHT_AWAY)
    private val held = FakeHeldVideo()
    private val ids = MutableStateFlow(emptyList<String>())
    private val cleanup = FakeCleanup()
    private val lines = mutableListOf<String>()
    private val logger = Logger(LogWriter { _, _, text -> lines += text }, LogLevel.DEBUG)

    /** How many times the watched IDs were read. */
    private var reads = 0
    private val countedIds: Flow<List<String>> = flow {
        reads++
        emitAll(ids)
    }

    private fun TestScope.watch() {
        val rightAway =
            RightAwayCleanup(
                settings,
                held,
                FakeDownloadDao(watchedFinished = countedIds),
                cleanup,
                backgroundScope,
                logger,
            )
        backgroundScope.launch { rightAway.watch() }
        runCurrent()
    }

    @Test
    fun `it runs when a watched download is due`() = runTest {
        watch()
        assertEquals(0, cleanup.runs)

        ids.value = listOf(A)
        runCurrent()

        assertEquals(1, cleanup.runs)
    }

    @Test
    fun `it reads the downloads and runs only while Right away is chosen`() = runTest {
        settings.forCleanup.value = CleanupSettings.DEFAULT
        ids.value = listOf(A)
        watch()
        assertEquals(0, reads)
        assertEquals(0, cleanup.runs)

        settings.forCleanup.value = RIGHT_AWAY
        runCurrent()
        assertEquals(1, reads)
        assertEquals(1, cleanup.runs)

        settings.forCleanup.value = null
        runCurrent()
        ids.value = listOf(A, B)
        runCurrent()
        assertEquals(1, cleanup.runs)
    }

    @Test
    fun `the held video alone runs nothing, and its letting go runs`() = runTest {
        held.video.value = VideoId(A)
        ids.value = listOf(A)
        watch()
        assertEquals(0, cleanup.runs)

        held.video.value = null
        runCurrent()

        assertEquals(1, cleanup.runs)
    }

    @Test
    fun `a failed run is logged once and tried again with a doubling wait`() = runTest {
        cleanup.failures = 3
        ids.value = listOf(A)
        watch()
        assertEquals(1, cleanup.runs)

        advanceTimeBy(RIGHT_AWAY_FIRST_WAIT)
        runCurrent()
        assertEquals(2, cleanup.runs)

        // The second wait is twice the first.
        advanceTimeBy(RIGHT_AWAY_FIRST_WAIT * 2 - 1.milliseconds)
        runCurrent()
        assertEquals(2, cleanup.runs)
        advanceTimeBy(1.milliseconds)
        runCurrent()
        assertEquals(3, cleanup.runs)

        advanceTimeBy(RIGHT_AWAY_FIRST_WAIT * 4)
        runCurrent()
        assertEquals(4, cleanup.runs)
        assertEquals(1, lines.size)
        assertTrue(lines.single().startsWith("Right away cleanup failed"))
    }

    @Test
    fun `a Flow that throws is read again later`() = runTest {
        var failNext = true
        val failingIds = flow {
            if (failNext) {
                failNext = false
                throw IllegalStateException("database closed")
            }
            emitAll(ids)
        }
        ids.value = listOf(A)
        val rightAway =
            RightAwayCleanup(
                settings,
                held,
                FakeDownloadDao(watchedFinished = failingIds),
                cleanup,
                backgroundScope,
                logger,
            )
        backgroundScope.launch { rightAway.watch() }
        runCurrent()
        assertEquals(0, cleanup.runs)

        advanceTimeBy(RIGHT_AWAY_FIRST_WAIT)
        runCurrent()

        assertEquals(1, cleanup.runs)
        assertEquals(1, lines.size)
    }
}
