package io.github.dewfallapp.core.data.cleanup

import io.github.dewfallapp.core.data.database.FixedClock
import io.github.dewfallapp.core.data.download.DownloadFiles
import io.github.dewfallapp.core.data.download.row
import io.github.dewfallapp.core.database.DownloadState
import io.github.dewfallapp.core.logging.LogLevel
import io.github.dewfallapp.core.logging.LogWriter
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.CleanupRun
import io.github.dewfallapp.core.model.CleanupSettings
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.core.model.WatchedCleanup
import java.io.File
import java.nio.file.Files
import java.time.ZoneId
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

/** 23:00 in London, a night run. */
private val NIGHT = Instant.parse("2026-12-07T23:00:00Z")

/** 12:30 in London, a day run. */
private val DAY = Instant.parse("2026-12-07T12:30:00Z")

private val LONDON: ZoneId = ZoneId.of("Europe/London")

// runCurrent is still marked experimental.
@OptIn(ExperimentalCoroutinesApi::class)
class RoomCleanupTest {
    private val root: File = Files.createTempDirectory("downloads").toFile()
    private val files = DownloadFiles(root)
    private val lines = mutableListOf<String>()
    private val logger = Logger(LogWriter { _, _, text -> lines += text }, LogLevel.DEBUG)
    private val settings = FakeCleanupSettings()
    private val held = FakeHeldVideo()
    private val night = FakeCleanupNight()

    @AfterTest
    fun tearDown() {
        root.deleteRecursively()
    }

    private fun TestScope.cleanup(
        dao: FakeCleanupDao,
        now: Instant = NIGHT,
        lock: CleanupLock = CleanupLock(),
    ) =
        RoomCleanup(
            settings,
            held,
            dao,
            files,
            night,
            FixedClock(now),
            { LONDON },
            lock,
            StandardTestDispatcher(testScheduler),
            logger,
        )

    /** A finished download of [videoId] with a folder on disk. */
    private fun finished(videoId: String) =
        row(videoId, state = DownloadState.DOWNLOADED, folder = "f-$videoId").also {
            File(root, it.folder).mkdirs()
            File(root, it.folder + "/video.mp4").writeText("bytes")
        }

    @Test
    fun `a day run counts from its own start and leaves the record alone`() = runTest {
        val run = cleanup(FakeCleanupDao()).startNight(DAY)

        assertEquals(CleanupRun.Overnight(DAY, night = false), run)
        assertEquals(0, night.reads)
        assertEquals(emptyList(), night.writes)
    }

    @Test
    fun `the night's first run records its start, and a later run counts from it`() = runTest {
        val cleanup = cleanup(FakeCleanupDao())

        assertEquals(CleanupRun.Overnight(NIGHT, night = true), cleanup.startNight(NIGHT))
        val later = NIGHT + 90.minutes
        assertEquals(CleanupRun.Overnight(NIGHT, night = true), cleanup.startNight(later))
        assertEquals(listOf(NIGHT), night.writes)
    }

    @Test
    fun `a record that can't be read deletes nothing and records the night's earliest start`() =
        runTest {
            night.failReads = true

            assertNull(cleanup(FakeCleanupDao()).startNight(NIGHT))
            // 18:00 in London on the night's evening, so the night's next runs delete no more
            // than its first run would have.
            assertEquals(listOf(Instant.parse("2026-12-07T18:00:00Z")), night.writes)
            assertEquals(listOf("Cleanup night not read"), lines.map { it.substringBefore('\n') })
        }

    @Test
    fun `a record that can't be written deletes nothing`() = runTest {
        night.failWrites = true

        assertNull(cleanup(FakeCleanupDao()).startNight(NIGHT))
        assertTrue(lines.single().startsWith("Cleanup night not written"))
    }

    @Test
    fun `no overnight run and no settings delete nothing`() = runTest {
        val dao = FakeCleanupDao(rows = listOf(finished("aaaaaaaaaaa")))

        assertEquals(0, cleanup(dao).runOvernight(null))
        settings.forCleanup.value = null
        assertEquals(0, cleanup(dao).runOvernight(CleanupRun.Overnight(NIGHT, night = true)))
        assertEquals(0, cleanup(dao).runRightAway())
        assertEquals(emptyList(), dao.calls)
        assertTrue(File(root, "f-aaaaaaaaaaa").exists())
    }

    @Test
    fun `the night run passes its cutoffs and the held video`() = runTest {
        settings.forCleanup.value =
            CleanupSettings(WatchedCleanup.NEXT_NIGHT, clearUnwatched = true)
        held.video.value = VideoId("bbbbbbbbbbb")
        val dao = FakeCleanupDao()

        cleanup(dao).runOvernight(CleanupRun.Overnight(NIGHT, night = true))

        assertEquals(
            listOf("removeForCleanup ${NIGHT - 3.hours} ${NIGHT - 14.days} bbbbbbbbbbb"),
            dao.calls,
        )
    }

    @Test
    fun `right away runs only under Right away, and counts from now`() = runTest {
        val dao = FakeCleanupDao()

        assertEquals(0, cleanup(dao).runRightAway())
        assertEquals(emptyList(), dao.calls)

        settings.forCleanup.value = CleanupSettings(WatchedCleanup.RIGHT_AWAY, false)
        cleanup(dao, now = DAY).runRightAway()
        assertEquals(listOf("removeForCleanup $DAY null null"), dao.calls)
    }

    @Test
    fun `the returned rows' folders are deleted, and only theirs`() = runTest {
        settings.forCleanup.value = CleanupSettings(WatchedCleanup.RIGHT_AWAY, false)
        val gone = finished("aaaaaaaaaaa")
        finished("bbbbbbbbbbb")

        val count = cleanup(FakeCleanupDao(rows = listOf(gone))).runRightAway()

        assertEquals(1, count)
        assertFalse(File(root, "f-aaaaaaaaaaa").exists())
        assertTrue(File(root, "f-bbbbbbbbbbb").exists())
        assertEquals(listOf("Cleanup deleted downloads downloads=1"), lines)
    }

    @Test
    fun `nothing deleted logs nothing`() = runTest {
        settings.forCleanup.value = CleanupSettings(WatchedCleanup.RIGHT_AWAY, false)

        assertEquals(0, cleanup(FakeCleanupDao()).runRightAway())
        assertEquals(emptyList(), lines)
    }

    @Test
    fun `a database failure is thrown and deletes no folder`() = runTest {
        settings.forCleanup.value = CleanupSettings(WatchedCleanup.RIGHT_AWAY, false)
        val dao =
            FakeCleanupDao(
                rows = listOf(finished("aaaaaaaaaaa")),
                failure = IllegalStateException("disk I/O error"),
            )

        assertFailsWith<IllegalStateException> { cleanup(dao).runRightAway() }
        assertTrue(File(root, "f-aaaaaaaaaaa").exists())
    }

    @Test
    fun `a run cancelled during its delete still deletes the folders`() = runTest {
        settings.forCleanup.value = CleanupSettings(WatchedCleanup.RIGHT_AWAY, false)
        val gate = CompletableDeferred<Unit>()
        val dao = FakeCleanupDao(rows = listOf(finished("aaaaaaaaaaa")), gate = gate)

        val run = launch { cleanup(dao).runRightAway() }
        runCurrent()
        // As "Right away"'s next database change cancels the run while the delete runs.
        run.cancel()
        gate.complete(Unit)
        run.join()

        assertFalse(File(root, "f-aaaaaaaaaaa").exists())
        assertTrue(lines.single().startsWith("Cleanup deleted downloads"))
    }

    @Test
    fun `two runs never overlap`() = runTest {
        settings.forCleanup.value = CleanupSettings(WatchedCleanup.RIGHT_AWAY, false)
        val gate = CompletableDeferred<Unit>()
        val dao = FakeCleanupDao(gate = gate)
        val cleanup = cleanup(dao)

        val first = async { cleanup.runRightAway() }
        val second = async { cleanup.runOvernight(CleanupRun.Overnight(NIGHT, night = true)) }
        runCurrent()
        // The first holds the database, and the second waits for it before it asks.
        assertEquals(1, dao.calls.size)

        gate.complete(Unit)
        first.await()
        second.await()
        assertEquals(2, dao.calls.size)
    }

    @Test
    fun `a run waits for an import and reads the settings it saved`() = runTest {
        // The phone deletes watched videos right away. An import holds the lock while it saves the
        // file's "Never" and merges its watched marks, so the run waits, then reads "Never". The
        // phone's "Right away" stays until the import ends, so a run that didn't wait would delete.
        settings.forCleanup.value = CleanupSettings(WatchedCleanup.RIGHT_AWAY, false)
        val lock = CleanupLock()
        val merged = CompletableDeferred<Unit>()
        val dao = FakeCleanupDao(rows = listOf(finished("aaaaaaaaaaa")))
        val import = launch {
            lock.withLock {
                merged.await()
                settings.forCleanup.value = CleanupSettings(WatchedCleanup.NEVER, false)
            }
        }
        runCurrent()

        val run = async { cleanup(dao, lock = lock).runRightAway() }
        runCurrent()
        assertFalse(run.isCompleted)
        assertEquals(emptyList(), dao.calls)

        merged.complete(Unit)
        import.join()
        assertEquals(0, run.await())
        assertEquals(emptyList(), dao.calls)
        assertTrue(File(root, "f-aaaaaaaaaaa").exists())
    }
}
