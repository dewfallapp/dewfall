package io.github.dewfallapp.core.data.subscriptions

import io.github.dewfallapp.core.model.ChannelId
import java.io.File
import java.io.IOException
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

private val CHANNEL = CheckPlace(ChannelId("UC" + "0".repeat(21) + "7"), "A channel")

class FileCheckProgressTest {
    private val folder = createTempDirectory("check-progress").toFile()
    private val file = File(folder, CHECK_PROGRESS_FILE)

    @AfterTest
    fun deleteFolder() {
        folder.deleteRecursively()
    }

    private fun TestScope.progress() =
        FileCheckProgress(file, StandardTestDispatcher(testScheduler))

    @Test fun `no file means no progress`() = runTest { assertNull(progress().lastAnswered()) }

    @Test
    fun `a saved channel reads back`() = runTest {
        progress().save(CHANNEL)

        assertEquals(CHANNEL, progress().lastAnswered())
        assertFalse(File(folder, "$CHECK_PROGRESS_FILE.new").exists())
    }

    @Test
    fun `a cleared progress reads as none`() = runTest {
        val progress = progress()
        progress.save(CHANNEL)

        progress.clear()

        assertNull(progress.lastAnswered())
        assertFalse(file.exists())
    }

    @Test
    fun `a name with a line break reads back whole`() = runTest {
        val place = CheckPlace(CHANNEL.id, "Two\nlines")
        progress().save(place)

        assertEquals(place, progress().lastAnswered())
    }

    @Test
    fun `text that isn't a channel ID reads as none`() = runTest {
        file.writeText("UC00000")

        assertNull(progress().lastAnswered())
    }

    @Test
    fun `a write that can't land throws IOException`() = runTest {
        // A folder in the file's place makes the rename fail.
        file.mkdir()
        File(file, "inside").writeText("")

        assertFailsWith<IOException> { progress().save(CHANNEL) }
    }
}
