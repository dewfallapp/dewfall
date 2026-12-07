package io.github.dewfallapp.core.download

import java.io.File
import java.nio.file.Files
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.runTest

class FileOvernightTriesTest {
    private val dir: File = Files.createTempDirectory("overnight-tries").toFile()
    private val file = File(dir, "overnight-tries")

    @AfterTest
    fun deleteDir() {
        dir.deleteRecursively()
    }

    private fun tries(dispatcher: TestDispatcher) = FileOvernightTries(file, dispatcher)

    @Test
    fun `no file is no tries`() = runTest {
        assertEquals(0, tries(StandardTestDispatcher(testScheduler)).read())
    }

    @Test
    fun `a count written is read back`() = runTest {
        val tries = tries(StandardTestDispatcher(testScheduler))

        assertTrue(tries.write(3))

        assertEquals(3, tries.read())
        assertEquals("3", file.readText())
    }

    @Test
    fun `junk or a count out of range can't be read`() = runTest {
        val tries = tries(StandardTestDispatcher(testScheduler))
        for (text in listOf("junk", "-1", (OVERNIGHT_TRIES + 1).toString(), "")) {
            file.writeText(text)

            assertNull(tries.read(), text)
        }
    }

    @Test
    fun `a file that can't be read or written says so`() = runTest {
        // A folder where the file should be fails both the read and the write.
        file.mkdirs()
        val tries = tries(StandardTestDispatcher(testScheduler))

        assertNull(tries.read())
        assertFalse(tries.write(1))
    }
}
