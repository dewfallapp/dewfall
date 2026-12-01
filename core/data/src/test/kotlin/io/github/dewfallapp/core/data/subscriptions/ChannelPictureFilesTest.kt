package io.github.dewfallapp.core.data.subscriptions

import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

private const val NAME = "0b4f5c1e-7d2a-4f6b-9c3d-2e1f0a9b8c7d"

class ChannelPictureFilesTest {
    private val root = Files.createTempDirectory("channel-pictures").toFile()
    private val files = ChannelPictureFiles(root)

    @Test
    fun `a picture lives right under the root, with its part next to it`() {
        assertEquals(File(root, NAME), files.file(NAME))
        assertEquals(File(root, "$NAME.part"), files.part(NAME))
    }

    @Test
    fun `each new name is a different canonical UUID`() {
        val first = files.newName()
        val second = files.newName()

        assertNotEquals(first, second)
        assertTrue(files.isPicture(files.file(first)))
        assertTrue(files.isPicture(files.file(second)))
    }

    @Test
    fun `a saved picture is a UUID-named file right under the root`() {
        assertTrue(files.isPicture(files.file(NAME)))
        assertTrue(files.isPicture(File(root.path + "/" + NAME)))
    }

    @Test
    fun `a part, another name or an upper-case UUID isn't a saved picture`() {
        assertFalse(files.isPicture(files.part(NAME)))
        assertFalse(files.isPicture(File(root, "thumbnail")))
        assertFalse(files.isPicture(File(root, NAME.uppercase())))
        assertFalse(files.isPicture(File(root, "$NAME.jpg")))
        assertFalse(files.isPicture(File(root, NAME.replace("-", ""))))
    }

    @Test
    fun `another depth, a relative path or another folder isn't a saved picture`() {
        assertFalse(files.isPicture(File(root, "folder/$NAME")))
        assertFalse(files.isPicture(File(root.parentFile, NAME)))
        assertFalse(files.isPicture(File(NAME)))
        assertFalse(files.isPicture(File(Files.createTempDirectory("other").toFile(), NAME)))
    }

    @Test
    fun `a path with a dot or two dots isn't a saved picture`() {
        assertFalse(files.isPicture(File(root.path + "/./" + NAME)))
        assertFalse(files.isPicture(File(root.path + "/x/../" + NAME)))
    }

    @Test
    fun `the names are the root's files, parts included, and none when it is missing`() {
        assertEquals(emptyList(), ChannelPictureFiles(File(root, "missing")).names())
        files.file(NAME).writeText("x")
        files.part("other").writeText("y")
        File(root, "folder").mkdirs()

        assertEquals(setOf(NAME, "other.part"), files.names().toSet())
    }
}
