package io.github.dewfallapp.buildlogic.licenses

import java.io.File
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class LicenseListTest {
    private val list = File.createTempFile("licenses", ".json")
    private val folder = createTempDirectory("licenses").toFile()

    @AfterTest
    fun tearDown() {
        list.delete()
        folder.deleteRecursively()
    }

    @Test
    fun `it reads the fields that the build checks`() {
        list.writeText(
            """
            [
              {"id": "a", "name": "A", "license": "MIT", "texts": ["a.txt"]},
              {
                "id": "b", "license": "MPL-2.0", "texts": ["b.txt", "c.txt"], "covers": ["b.*"],
                "removed": true, "version": "2", "inside": {"artifact": "c:d", "file": "assets/e"}
              }
            ]
            """
                .trimIndent(),
        )

        assertEquals(
            listOf(
                LicenseEntry("a", "MIT", listOf("a.txt")),
                LicenseEntry(
                    id = "b",
                    license = "MPL-2.0",
                    texts = listOf("b.txt", "c.txt"),
                    covers = listOf("b.*"),
                    removed = true,
                    version = "2",
                    inside = Inside("c:d", "assets/e"),
                ),
            ),
            readLicenseList(list),
        )
    }

    @Test
    fun `a text below a license folder keeps its path, so its name alone is missing`() {
        val first = folder.resolve("first").apply { mkdirs() }
        val second = folder.resolve("second/below").apply { mkdirs() }.parentFile
        first.resolve("a.txt").writeText("A")
        second.resolve("b.txt").writeText("B")
        second.resolve(".DS_Store").writeText("Finder's")
        second.resolve("below/c.txt").writeText("C")

        assertEquals(setOf("a.txt", "b.txt", "below/c.txt"), textNames(listOf(first, second)))
    }

    @Test
    fun `an entry to paste can be read`() {
        val component = Component("org.example", "library", "1.0")

        list.writeText("[${entryToPaste(component, "MIT")}]")

        val entry = readLicenseList(list).single()
        assertEquals("library", entry.id)
        assertEquals("MIT", entry.license)
        assertEquals(listOf("org.example:library"), entry.covers)
    }
}
