package io.github.dewfallapp.buildlogic.licenses

import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals

private val APACHE =
    PomLicense("The Apache License", "https://www.apache.org/licenses/LICENSE-2.0.txt")
private val MIT = PomLicense("The MIT License", "https://jsoup.org/license")

private val LIBRARY = Component("org.example", "library", "1.0", listOf(APACHE))
private val ENTRY =
    LicenseEntry("example", "Apache-2.0", listOf("Apache-2.0.txt"), listOf("org.example.*"))
private val TEXTS = setOf("Apache-2.0.txt")

class LicenseRulesTest {
    @Test
    fun `a list that matches has no problems`() {
        assertEquals(emptyList(), licenseProblems(listOf(ENTRY), listOf(LIBRARY), TEXTS))
    }

    @Test
    fun `an artifact that no entry covers fails with an entry to paste`() {
        val other = Component("org.other", "thing", "2.1", listOf(MIT))

        val problem = licenseProblems(listOf(ENTRY), listOf(LIBRARY, other), TEXTS).single()

        assertContains(problem, "org.other:thing:2.1 ships, but no entry covers it")
        assertContains(problem, LIST_FILE)
        assertContains(problem, "\"id\": \"thing\"")
        assertContains(problem, "\"license\": \"MIT\"")
        assertContains(problem, "\"org.other:thing\"")
        assertContains(problem, "TODO: its copyright lines")
    }

    @Test
    fun `a pattern covers its group and the groups below it, and no group that starts alike`() {
        val below = LIBRARY.copy(group = "org.example.deep")
        val alike = LIBRARY.copy(group = "org.examples")

        assertEquals("example", coveringEntry(LIBRARY, listOf(ENTRY))?.first?.id)
        assertEquals("example", coveringEntry(below, listOf(ENTRY))?.first?.id)
        assertEquals(null, coveringEntry(alike, listOf(ENTRY)))
    }

    @Test
    fun `the most exact pattern wins`() {
        val deeper = ENTRY.copy(id = "deeper", covers = listOf("org.example.deep.*"))
        val exact = ENTRY.copy(id = "exact", covers = listOf("org.example.deep:library"))
        val entries = listOf(exact, ENTRY, deeper)
        val deep = LIBRARY.copy(group = "org.example.deep")

        assertEquals("exact", coveringEntry(deep, entries)?.first?.id)
        assertEquals("deeper", coveringEntry(deep.copy(artifact = "other"), entries)?.first?.id)
        assertEquals("example", coveringEntry(LIBRARY, entries)?.first?.id)
    }

    @Test
    fun `another license than the entry's fails and names both`() {
        val problem =
            licenseProblems(listOf(ENTRY), listOf(LIBRARY.copy(licenses = listOf(MIT))), TEXTS)
                .single()

        assertContains(problem, "org.example:library:1.0 is under MIT")
        assertContains(problem, "the entry \"example\" in $LIST_FILE says Apache-2.0")
        assertContains(problem, "\"covers\": [\n        \"org.example:library\"")
    }

    @Test
    fun `a second license next to the entry's fails`() {
        val both = LIBRARY.copy(licenses = listOf(APACHE, MIT))

        val problem = licenseProblems(listOf(ENTRY), listOf(both), TEXTS).single()

        assertContains(problem, "under Apache-2.0 and MIT")
        assertContains(problem, "entry \"example\"")
    }

    @Test
    fun `a license address that the check doesn't know fails`() {
        val unknown = PomLicense("Some License", "https://example.org/license")

        val problem =
            licenseProblems(listOf(ENTRY), listOf(LIBRARY.copy(licenses = listOf(unknown))), TEXTS)
                .single()

        assertContains(problem, "\"Some License\", https://example.org/license")
        assertContains(problem, "licensesByAddress")
        assertContains(problem, "entry \"example\"")
    }

    @Test
    fun `an artifact whose POM names no license needs a pattern of its own`() {
        val silent = LIBRARY.copy(licenses = emptyList())
        val exact = ENTRY.copy(covers = listOf("org.example:library"))

        val problem = licenseProblems(listOf(ENTRY), listOf(silent), TEXTS).single()

        assertContains(problem, "org.example:library:1.0 names no license in its own POM")
        assertContains(
            problem,
            "add \"org.example:library\" to \"covers\" of the entry \"example\"",
        )
        assertEquals(emptyList(), licenseProblems(listOf(exact), listOf(silent), TEXTS))
    }

    @Test
    fun `a pattern that covers nothing any more fails`() {
        val entry = ENTRY.copy(covers = listOf("org.example.*", "org.gone:thing"))

        val problem = licenseProblems(listOf(entry), listOf(LIBRARY), TEXTS).single()

        assertContains(problem, "\"org.gone:thing\"")
        assertContains(problem, "entry \"example\"")
    }

    @Test
    fun `a pattern whose artifacts all have a more exact one fails`() {
        val exact = ENTRY.copy(id = "exact", covers = listOf("org.example:library"))

        val problem = licenseProblems(listOf(ENTRY, exact), listOf(LIBRARY), TEXTS).single()

        assertContains(problem, "\"org.example.*\"")
        assertContains(problem, "entry \"example\"")
    }

    @Test
    fun `data inside an artifact that no longer ships fails`() {
        val data =
            LicenseEntry(
                "data",
                "MPL-2.0",
                listOf("MPL.txt"),
                inside = Inside("a:gone", "assets/x"),
            )
        val texts = TEXTS + "MPL.txt"

        val problem = licenseProblems(listOf(ENTRY, data), listOf(LIBRARY), texts).single()

        assertContains(problem, "a:gone, which holds the project of the entry \"data\"")
        val held = data.copy(inside = Inside("org.example:library", "assets/x"))
        assertEquals(emptyList(), licenseProblems(listOf(ENTRY, held), listOf(LIBRARY), texts))
    }

    @Test
    fun `another version than the entry's fails and names both`() {
        val entry = ENTRY.copy(version = "0.9")

        val problem = licenseProblems(listOf(entry), listOf(LIBRARY), TEXTS).single()

        assertContains(problem, "org.example:library:1.0 ships")
        assertContains(problem, "the entry \"example\" in $LIST_FILE is for 0.9")
        assertContains(problem, "\"version\" to \"1.0\"")
        val same = ENTRY.copy(version = "1.0")
        assertEquals(emptyList(), licenseProblems(listOf(same), listOf(LIBRARY), TEXTS))
    }

    @Test
    fun `a text that is in neither folder fails`() {
        val problem = licenseProblems(listOf(ENTRY), listOf(LIBRARY), emptySet()).single()

        assertContains(problem, "The entry \"example\" in $LIST_FILE names the text Apache-2.0.txt")
        assertContains(problem, "core/data/src/main/assets/licenses/")
        assertContains(problem, "core/designsystem/src/main/assets/licenses/")
    }

    @Test
    fun `a text that no entry names fails`() {
        val problem = licenseProblems(listOf(ENTRY), listOf(LIBRARY), TEXTS + "Unused.txt").single()

        assertContains(problem, "No entry in $LIST_FILE names the text Unused.txt")
    }

    @Test
    fun `an entry without a text fails`() {
        val entry = ENTRY.copy(texts = emptyList())

        val problem = licenseProblems(listOf(entry), listOf(LIBRARY), emptySet()).single()

        assertContains(problem, "The entry \"example\" in $LIST_FILE has no \"texts\"")
    }

    @Test
    fun `the same id or pattern twice fails`() {
        val problems = licenseProblems(listOf(ENTRY, ENTRY), listOf(LIBRARY), TEXTS)

        assertEquals(2, problems.size)
        assertContains(problems[0], "id \"example\"")
        assertContains(problems[1], "\"org.example.*\" is in \"covers\" twice")
    }
}
