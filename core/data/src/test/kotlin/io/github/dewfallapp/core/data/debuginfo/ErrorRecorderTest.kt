package io.github.dewfallapp.core.data.debuginfo

import io.github.dewfallapp.core.logging.LogField
import io.github.dewfallapp.core.logging.LogLevel
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.DownloadFailure
import java.io.File
import java.io.IOException
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private val START = Instant.parse("2026-12-31T08:00:00Z")

private const val LINK = "https://www.youtube.com/watch?v=abcdefghijk"
private const val TITLE = "A very private title"
private const val PATH = "/data/user/0/files/abcdefghijk.mp4"

private class FakeClock(var now: Instant = START) : Clock {
    override fun now(): Instant = now
}

// runCurrent is still marked experimental.
@OptIn(ExperimentalCoroutinesApi::class)
class ErrorRecorderTest {
    private val folder: File = createTempDirectory("errors").toFile()
    private val errorsFile = File(folder, "last-errors")
    private val crashFile = File(folder, "last-crash")
    private val clock = FakeClock()
    private var updated = START - 30.days

    @AfterTest
    fun tearDown() {
        folder.deleteRecursively()
    }

    /** A recorder as a new process makes it, over the same files. */
    private fun TestScope.recorder(folder: () -> File = { this@ErrorRecorderTest.folder }) =
        ErrorRecorder(
            folder = folder,
            lastUpdate = { updated },
            clock = clock,
            dispatcher = StandardTestDispatcher(testScheduler),
            scope = backgroundScope,
        )

    private fun logger(recorder: ErrorRecorder) = Logger(recorder, LogLevel.DEBUG)

    private suspend fun ErrorRecorder.texts(): List<String> = read().errors.map { it.text }

    @Test
    fun `warnings and errors are kept with their tag and age, and nothing below them`() = runTest {
        val recorder = recorder()
        val log = logger(recorder).withTag("Downloads")
        log.debug("Debug")
        log.info("Info")
        log.warn("Warning")
        clock.now += 1.minutes
        log.error("Error", LogField.count("tries", 3))
        clock.now += 1.hours

        val errors = recorder.read().errors

        assertEquals(listOf("Error tries=3", "Warning"), errors.map { it.text })
        assertEquals(listOf(1.hours, 1.hours + 1.minutes), errors.map { it.age })
        assertEquals(listOf("Dewfall.Downloads", "Dewfall.Downloads"), errors.map { it.tag })
    }

    @Test
    fun `a sixth line drops the oldest warning before any error`() = runTest {
        val recorder = recorder()
        val log = logger(recorder)
        log.error("Broken")
        log.warn("W1")
        log.warn("W2")
        log.warn("W3")
        log.warn("W4")
        log.warn("W5")

        assertEquals(listOf("W5", "W4", "W3", "W2", "Broken"), recorder.texts())
    }

    @Test
    fun `without a warning the oldest error goes, and the newest line always stays`() = runTest {
        val recorder = recorder()
        val log = logger(recorder)
        log.error("E1")
        log.error("E2")
        log.error("E3")
        log.error("E4")
        log.error("E5")
        log.warn("W1")

        assertEquals(listOf("W1", "E5", "E4", "E3", "E2"), recorder.texts())

        log.error("E6")

        assertEquals(listOf("E6", "E5", "E4", "E3", "E2"), recorder.texts())
    }

    @Test
    fun `the same line again takes the first one's place, but not from another part`() = runTest {
        val recorder = recorder()
        val log = logger(recorder)
        log.withTag("A").warn("Failed")
        log.withTag("B").warn("Failed")
        clock.now += 1.hours
        log.withTag("A").warn("Failed")

        val errors = recorder.read().errors

        assertEquals(listOf("Dewfall.A", "Dewfall.B"), errors.map { it.tag })
        assertEquals(listOf(Duration.ZERO, 1.hours), errors.map { it.age })
    }

    @Test
    fun `a failed download keeps the call that broke, with its class and frames`() = runTest {
        val recorder = recorder()
        val log = logger(recorder)
        log.withTag("YouTube").error("YouTube call failed", error = IOException(LINK))
        log.withTag("Downloads")
            .warn("Download failed", LogField.state("reason", DownloadFailure.YOUTUBE))

        val (failed, broken) = recorder.texts()

        assertEquals("Download failed reason=YOUTUBE", failed)
        assertEquals(listOf("YouTube call failed", "java.io.IOException"), broken.lines().take(2))
        assertTrue(broken.lines()[2].startsWith("  at ${ErrorRecorderTest::class.java.name}"))
    }

    @Test
    fun `a failed download keeps the unexpected answer before it, with its status`() = runTest {
        val recorder = recorder()
        val log = logger(recorder).withTag("Downloads")
        log.warn("Download answer unexpected", LogField.count("status", 410))
        log.warn("Download failed", LogField.state("reason", DownloadFailure.YOUTUBE))

        assertEquals(
            listOf("Download failed reason=YOUTUBE", "Download answer unexpected status=410"),
            recorder.texts(),
        )
    }

    @Test
    fun `an error and a crash hold no message of the exception or its cause`() = runTest {
        val error = IllegalStateException("$LINK $TITLE", IOException("$PATH $TITLE $LINK"))
        val first = recorder()
        logger(first).warn("Failed", error = error)
        first.recordCrash(error)
        runCurrent()

        val recorded = recorder().read()

        val texts = recorded.errors.map { it.text } + recorded.crash?.text.orEmpty()
        val files = listOf(errorsFile, crashFile).map { it.readText(Charsets.ISO_8859_1) }
        for (kept in texts + files) {
            assertTrue("java.lang.IllegalStateException" in kept)
            assertTrue("Caused by: java.io.IOException" in kept)
            for (private in listOf(LINK, "abcdefghijk", TITLE, PATH)) {
                assertFalse(private in kept)
            }
        }
    }

    @Test
    fun `a long error is kept in 8,000 characters with its last cause`() = runTest {
        var error: Throwable = UnsupportedOperationException()
        repeat(9) { error = IllegalStateException(error) }
        val recorder = recorder()
        logger(recorder).warn("Failed", error = error)
        recorder.recordCrash(error)

        val recorded = recorder.read()

        for (text in listOf(recorded.errors.single().text, recorded.crash?.text.orEmpty())) {
            assertTrue(text.length in 1..8_000)
            assertTrue("Caused by: java.lang.UnsupportedOperationException" in text)
            assertTrue(" more frames" in text)
        }
    }

    @Test
    fun `the next process reads the crash and the errors, and a new error leaves the crash`() =
        runTest {
            val first = recorder()
            logger(first).withTag("YouTube").warn("Before")
            first.recordCrash(IllegalStateException())
            runCurrent()

            val next = recorder()
            clock.now += 5.minutes
            // Logged before the files were read.
            logger(next).withTag("YouTube").warn("After")
            val recorded = next.read()

            assertEquals(listOf("After", "Before"), recorded.errors.map { it.text })
            assertEquals("Dewfall", recorded.crash?.tag)
            assertEquals(5.minutes, recorded.crash?.age)
            assertEquals(
                listOf("App crashed", "java.lang.IllegalStateException"),
                recorded.crash?.text?.lines()?.take(2),
            )
            runCurrent()
            assertEquals(listOf("After", "Before"), recorder().texts())
        }

    @Test
    fun `lines logged before the files were read count as if they came after`() = runTest {
        val first = logger(recorder())
        first.error("E1")
        first.error("E2")
        runCurrent()

        val next = recorder()
        val log = logger(next)
        log.error("E3")
        log.error("E4")
        log.error("E5")
        // The sixth, so it drops E1. E4 again then only takes its own place.
        log.warn("W1")
        log.error("E4")

        assertEquals(listOf("E4", "W1", "E5", "E3", "E2"), next.texts())
    }

    @Test
    fun `an error and a crash show for 7 days, and the next start deletes them`() = runTest {
        val first = recorder()
        logger(first).warn("Old")
        first.recordCrash(IllegalStateException())
        runCurrent()
        clock.now += 7.days

        assertEquals(listOf("Old"), first.texts())
        assertEquals(7.days, first.read().crash?.age)

        clock.now += 1.seconds

        assertEquals(emptyList(), first.texts())
        assertNull(first.read().crash)
        assertTrue(errorsFile.exists() && crashFile.exists())

        recorder()
        runCurrent()

        assertFalse(errorsFile.exists() || crashFile.exists())
    }

    @Test
    fun `the next start deletes only the old error`() = runTest {
        val first = recorder()
        logger(first).warn("Old")
        clock.now += 7.days
        logger(first).warn("New")
        clock.now += 1.days
        runCurrent()

        val next = recorder()
        runCurrent()

        assertEquals(listOf("New"), readLines(errorsFile)?.map { it.text })
        assertEquals(listOf("New"), next.texts())
    }

    @Test
    fun `an update and a time in the future end them`() = runTest {
        val first = recorder()
        logger(first).warn("Old version")
        first.recordCrash(IllegalStateException())
        runCurrent()

        clock.now -= 1.seconds
        assertEquals(emptyList(), first.texts())
        assertNull(first.read().crash)

        clock.now += 1.hours
        updated = START + 1.minutes
        assertEquals(emptyList(), first.texts())
        assertNull(first.read().crash)

        recorder()
        runCurrent()

        assertFalse(errorsFile.exists() || crashFile.exists())
    }

    @Test
    fun `making it and logging touch no disk on the caller's thread`() = runTest {
        var asked = 0
        val recorder = recorder {
            asked++
            folder
        }
        logger(recorder).warn("Failed")

        assertEquals(0, asked)
        assertFalse(errorsFile.exists())

        runCurrent()

        assertTrue(asked > 0 && errorsFile.exists())
        assertFalse(File(folder, "last-errors.new").exists())
    }

    @Test
    fun `the start deletes what an unfinished write left`() = runTest {
        val left = listOf(File(folder, "last-errors.new"), File(folder, "last-crash.new"))
        for (file in left) {
            file.writeText("half")
        }

        recorder()
        runCurrent()

        assertEquals(emptyList(), folder.list().orEmpty().toList())
    }

    @Test
    fun `a crash before the start's clean-up is over stays`() = runTest {
        crashFile.writeBytes(byteArrayOf())
        val recorder = recorder()
        recorder.recordCrash(IllegalStateException())
        runCurrent()

        assertEquals("Dewfall", recorder.read().crash?.tag)
        assertEquals("Dewfall", recorder().read().crash?.tag)
    }

    @Test
    fun `damaged files count as none, and new lines replace them`() = runTest {
        for (damage in listOf(byteArrayOf(), byteArrayOf(0, 0, 0, 9), ByteArray(64) { 1 })) {
            errorsFile.writeBytes(damage)
            crashFile.writeBytes(damage)

            val recorder = recorder()
            assertEquals(emptyList(), recorder.texts())
            assertNull(recorder.read().crash)
            assertFalse(errorsFile.exists() || crashFile.exists())

            logger(recorder).warn("New")
            runCurrent()
            assertEquals(listOf("New"), recorder().texts())
        }
    }

    @Test
    fun `a folder that can't be written keeps the errors in memory, and a crash says so`() =
        runTest {
            val recorder = recorder { File(folder, "missing") }
            logger(recorder).warn("Failed")
            runCurrent()

            assertEquals(listOf("Failed"), recorder.texts())
            assertFailsWith<IOException> { recorder.recordCrash(IllegalStateException()) }
        }
}
