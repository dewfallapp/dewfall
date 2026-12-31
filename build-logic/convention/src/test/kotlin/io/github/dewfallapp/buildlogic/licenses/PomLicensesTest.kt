package io.github.dewfallapp.buildlogic.licenses

import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

class PomLicensesTest {
    private val pom = File.createTempFile("test", ".pom")

    @AfterTest
    fun tearDown() {
        pom.delete()
    }

    @Test
    fun `it reads each license's name and address`() {
        pom.writeText(
            """
            <?xml version="1.0"?>
            <project xmlns="http://maven.apache.org/POM/4.0.0">
              <licenses>
                <license><name>One</name><url> https://example.org/1 </url></license>
                <license><name>Two</name></license>
              </licenses>
            </project>
            """
                .trimIndent(),
        )

        assertEquals(
            listOf(PomLicense("One", "https://example.org/1"), PomLicense("Two", "")),
            pomLicenses(pom),
        )
    }

    @Test
    fun `a license that only a dependency or the parent names doesn't count`() {
        pom.writeText(
            """
            <project>
              <parent><artifactId>parent</artifactId></parent>
              <dependencies><licenses><license><name>No</name></license></licenses></dependencies>
            </project>
            """
                .trimIndent(),
        )

        assertEquals(emptyList(), pomLicenses(pom))
    }
}
