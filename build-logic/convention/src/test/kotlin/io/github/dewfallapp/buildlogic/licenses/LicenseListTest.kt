package io.github.dewfallapp.buildlogic.licenses

import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class LicenseListTest {
    private val list = File.createTempFile("licenses", ".json")

    @AfterTest
    fun tearDown() {
        list.delete()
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
    fun `an entry to paste can be read`() {
        val component = Component("org.example", "library", "1.0")

        list.writeText("[${entryToPaste(component, "MIT")}]")

        val entry = readLicenseList(list).single()
        assertEquals("library", entry.id)
        assertEquals("MIT", entry.license)
        assertEquals(listOf("org.example:library"), entry.covers)
    }
}
