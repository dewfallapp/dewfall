package io.github.dewfallapp.core.data.cleanup

import java.io.File
import java.io.IOException
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

class FileCleanupNightTest {
    private val folder: File = createTempDirectory("night").toFile()
    private val file = File(folder, "cleanup-night")

    @AfterTest
    fun tearDown() {
        folder.deleteRecursively()
    }

    private fun TestScope.night() = FileCleanupNight(file, StandardTestDispatcher(testScheduler))

    @Test fun `a missing file is no stored time`() = runTest { assertNull(night().read()) }

    @Test
    fun `a written time reads back, and replaces the one before`() = runTest {
        val night = night()
        night.write(Instant.parse("2026-12-07T23:00:00Z"))
        night.write(Instant.parse("2026-12-08T19:00:00Z"))

        assertEquals(Instant.parse("2026-12-08T19:00:00Z"), night.read())
        assertFalse(File(folder, "cleanup-night.new").exists())
    }

    @Test
    fun `a file with no time can't be read`() = runTest {
        file.writeText("not a time")

        assertFailsWith<IOException> { night().read() }
    }

    @Test
    fun `a folder that can't be written fails the write`() = runTest {
        val night =
            FileCleanupNight(
                File(folder, "missing/cleanup-night"),
                StandardTestDispatcher(testScheduler),
            )

        assertFailsWith<IOException> { night.write(Instant.parse("2026-12-07T23:00:00Z")) }
    }
}
