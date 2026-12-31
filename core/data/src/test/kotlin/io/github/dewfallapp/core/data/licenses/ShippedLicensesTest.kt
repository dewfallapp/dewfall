package io.github.dewfallapp.core.data.licenses

import io.github.dewfallapp.core.logging.LogLevel
import io.github.dewfallapp.core.logging.LogWriter
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.LicenseId
import io.github.dewfallapp.core.model.LicenseLink
import io.github.dewfallapp.core.model.LicenseLinkKind
import io.github.dewfallapp.core.model.ProjectLicense
import java.io.File
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest

/**
 * Reads the real license list and texts, those that the app ships, as the app does. The build's own
 * checks compare the list with what ships. See docs/testing.md#the-license-checks.
 */
class ShippedLicensesTest {
    private val folders =
        checkNotNull(System.getProperty("dewfall.licenseFolders")).split(":").map(::File)

    private fun TestScope.repository() =
        AssetLicensesRepository(
            files = { name -> folders.map { File(it, name) }.first { it.exists() }.inputStream() },
            dispatcher = StandardTestDispatcher(testScheduler),
            logger = Logger(LogWriter { _, _, text -> error(text) }, LogLevel.DEBUG),
        )

    private suspend fun TestScope.project(id: String): ProjectLicense =
        assertNotNull(repository().project(id))

    private val ProjectLicense.text: String
        get() = texts.flatten().joinToString("\n\n")

    @Test
    fun `every project that shows has a text and an https link to its source`() = runTest {
        val projects = assertNotNull(repository().projects())

        assertEquals("dewfall", projects.first().id)
        for (id in listOf("manrope", "material-symbols", "newpipe-extractor", "rhino")) {
            assertTrue(projects.any { it.id == id }, id)
        }
        for (listed in projects) {
            val project = project(listed.id)
            assertTrue(project.texts.isNotEmpty() && project.texts.all { it.isNotEmpty() })
            assertTrue(project.links.any { it.kind == LicenseLinkKind.SOURCE }, listed.id)
            assertTrue(project.links.all { it.address.startsWith("https://") }, listed.id)
        }
    }

    @Test
    fun `Rhino shows its whole notices, its license and the source of its version`() = runTest {
        val rhino = project("rhino")

        assertEquals(LicenseId.MPL_2_0, rhino.project.license)
        assertEquals(3, rhino.texts.size)
        assertContains(rhino.text, "V8 project authors")
        assertContains(rhino.text, "Raffaello Giulietti")
        assertContains(rhino.text, "Lucent Technologies")
        assertContains(rhino.text, "Mozilla Public License Version 2.0")
        assertTrue(rhino.links.any { "Rhino1_8_1_Release" in it.address })
    }

    @Test
    fun `Kotlin shows the notice and the license of ThreeTen too`() = runTest {
        val kotlin = project("kotlin")

        assertEquals(LicenseId.APACHE_2_0, kotlin.project.license)
        assertContains(kotlin.text, "Stephen Colebourne")
        assertContains(kotlin.text, "Apache License")
    }

    @Test
    fun `Manrope shows its copyright line and the font license`() = runTest {
        val manrope = project("manrope")

        assertTrue(manrope.copyright.single().startsWith("Copyright 2018 The Manrope Project"))
        assertContains(manrope.text, "SIL OPEN FONT LICENSE Version 1.1")
    }

    @Test
    fun `the two GPL libraries' source links leave the version to Dewfall's source`() = runTest {
        val marked = mutableMapOf<String, List<LicenseLink>>()
        for (listed in assertNotNull(repository().projects())) {
            marked[listed.id] = project(listed.id).links.filter { it.versionInDewfallsSource }
        }

        assertEquals(
            setOf("desugar-jdk-libs", "newpipe-extractor"),
            marked.filterValues { it.isNotEmpty() }.keys,
        )
    }
}
