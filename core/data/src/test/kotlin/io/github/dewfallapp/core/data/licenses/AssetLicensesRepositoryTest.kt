package io.github.dewfallapp.core.data.licenses

import io.github.dewfallapp.core.logging.LogLevel
import io.github.dewfallapp.core.logging.LogWriter
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.LicenseId
import io.github.dewfallapp.core.model.LicenseLink
import io.github.dewfallapp.core.model.LicenseLinkKind
import io.github.dewfallapp.core.model.LicensedProject
import io.github.dewfallapp.core.model.ProjectLicense
import java.io.FileNotFoundException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

private const val LIST =
    """
    [
      {"id": "zebra", "name": "Zebra", "license": "MIT", "copyright": ["Copyright Z"],
       "texts": ["notice.txt", "mit.txt"], "covers": ["z.*"], "version": "1",
       "links": [
         {"kind": "source", "address": "https://example.org/z", "versionInDewfallsSource": true},
         {"kind": "website", "address": "https://example.org"}
       ]},
      {"id": "gone", "name": "Gone", "license": "MIT", "copyright": [], "texts": ["mit.txt"],
       "links": [], "removed": true},
      {"id": "dewfall", "name": "Dewfall", "license": "GPL-3.0", "copyright": [],
       "texts": ["mit.txt"], "links": []},
      {"id": "apple", "name": "apple", "license": "OFL-1.1", "copyright": [],
       "texts": ["missing.txt"], "links": []}
    ]
    """

private val ZEBRA = LicensedProject("zebra", "Zebra", LicenseId.MIT)

class AssetLicensesRepositoryTest {
    private val files =
        mutableMapOf(
            "licenses.json" to LIST,
            "notice.txt" to "A notice\n",
            "mit.txt" to "First line\n  second line\n\nLast part\n",
        )
    private val logLines = mutableListOf<String>()

    private fun TestScope.repository(
        dispatcher: CoroutineDispatcher = StandardTestDispatcher(testScheduler),
    ) =
        AssetLicensesRepository(
            files = { name ->
                files[name]?.byteInputStream() ?: throw FileNotFoundException("licenses/$name")
            },
            dispatcher = dispatcher,
            logger = Logger(LogWriter { _, _, text -> logLines += text }, LogLevel.DEBUG),
        )

    @Test
    fun `Dewfall comes first, then the others by name, without the removed ones`() = runTest {
        assertEquals(listOf("dewfall", "apple", "zebra"), repository().projects()?.map { it.id })
        assertEquals(ZEBRA, repository().projects()?.last())
        assertEquals(emptyList(), logLines)
    }

    @Test
    fun `a project has its copyright, links, notices and license`() = runTest {
        val expected =
            ProjectLicense(
                project = ZEBRA,
                copyright = listOf("Copyright Z"),
                links =
                    listOf(
                        LicenseLink(LicenseLinkKind.SOURCE, "https://example.org/z", true),
                        LicenseLink(LicenseLinkKind.WEBSITE, "https://example.org"),
                    ),
                texts =
                    listOf(
                        listOf("A notice"),
                        listOf("First line\n  second line", "Last part"),
                    ),
            )

        assertEquals(expected, repository().project("zebra"))
    }

    @Test
    fun `a project that isn't in the list, or that is removed, gives null`() = runTest {
        assertNull(repository().project("other"))
        assertNull(repository().project("gone"))
    }

    @Test
    fun `a text that can't be read gives null and is logged without its message`() = runTest {
        assertNull(repository().project("apple"))

        assertEquals(1, logLines.size)
        assertEquals(false, "missing.txt" in logLines.single())
    }

    @Test
    fun `a list that can't be read gives null and is logged`() = runTest {
        files["licenses.json"] = "not JSON"
        assertNull(repository().projects())

        files -= "licenses.json"
        assertNull(repository().projects())
        assertEquals(2, logLines.size)
    }

    @Test
    fun `paragraphs keep their line breaks and spaces, and drop only empty lines`() {
        val text = "\n\n  A title\r\n\n\n1. One\n   more\n \nEnd"

        assertEquals(listOf("  A title", "1. One\n   more", "End"), paragraphs(text))
    }
}
