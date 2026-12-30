package io.github.dewfallapp

import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.w3c.dom.Element

/**
 * Checks the launcher icon's wiring, and its colors against the design tokens.
 *
 * The launcher draws the icon outside the app, where nothing can read Compose's MaterialTheme, so
 * the background and foreground layers copy two colors from tokens.json. This test keeps them tied
 * to it. See docs/design/app-icon/README.md.
 */
class AppIconTest {
    private val tokensFile = File(requireProperty("dewfall.designTokens"))
    private val appResources = File(requireProperty("dewfall.appResources"))
    private val appManifest = File(requireProperty("dewfall.appManifest"))

    @Test
    fun `the manifest names the adaptive icon`() {
        val application = parseXml(appManifest).children("application").single()

        assertEquals("@mipmap/ic_launcher", application.getAttribute("android:icon"))
        assertEquals("adaptive-icon", adaptiveIcon().tagName)
    }

    @Test
    fun `every layer is 108 dp in a viewport of 108`() {
        for (name in LAYERS) {
            val layer = layer(name)
            assertEquals("vector", layer.tagName, name)
            assertEquals("108dp", layer.getAttribute("android:width"), "$name width")
            assertEquals("108dp", layer.getAttribute("android:height"), "$name height")
            assertEquals("108", layer.getAttribute("android:viewportWidth"), "$name viewport")
            assertEquals("108", layer.getAttribute("android:viewportHeight"), "$name viewport")
        }
    }

    @Test
    fun `the background is the light primary token and the foreground is primary-fixed`() {
        assertEquals(lightToken("primary"), path("background").fillColor())
        assertEquals(lightToken("primary-fixed"), path("foreground").fillColor())
    }

    @Test
    fun `the monochrome layer has the foreground's shape and no brand color`() {
        assertEquals(
            path("foreground").getAttribute("android:pathData"),
            path("monochrome").getAttribute("android:pathData"),
        )
        assertEquals("#000000", path("monochrome").fillColor())
        // No alpha and no stroke, so the shape is opaque.
        val attributes = path("monochrome").attributes
        assertEquals(
            setOf("android:fillColor", "android:fillType", "android:pathData"),
            List(attributes.length) { attributes.item(it).nodeName }.toSet(),
        )
    }

    @Test
    fun `the moon is a hole in the drop`() {
        for (name in listOf("foreground", "monochrome")) {
            val path = path(name)
            // Without evenOdd, whether the moon shows would hang on the direction of its path.
            assertEquals("evenOdd", path.getAttribute("android:fillType"), name)
            // A second shape inside the drop is what evenOdd cuts out.
            val shapes = path.getAttribute("android:pathData").split("Z").filter { it.isNotBlank() }
            assertEquals(2, shapes.size, "$name has the drop and the moon")
            assertEquals(MOON, shapes.last().trim(), name)
        }
    }

    private fun adaptiveIcon(): Element =
        parseXml(File(appResources, "mipmap-anydpi/ic_launcher.xml"))

    private fun layer(name: String): Element {
        val reference = adaptiveIcon().children(name).single().getAttribute("android:drawable")
        assertTrue(reference.startsWith(DRAWABLE), "The $name layer names $reference")
        return parseXml(File(appResources, "drawable/${reference.removePrefix(DRAWABLE)}.xml"))
    }

    private fun path(name: String): Element = layer(name).children("path").single()

    private fun Element.fillColor(): String = getAttribute("android:fillColor").lowercase()

    private fun lightToken(name: String): String =
        Json.parseToJsonElement(tokensFile.readText())
            .jsonObject
            .getValue("color")
            .jsonObject
            .getValue("tokens")
            .jsonArray
            .map { it.jsonObject }
            .single { it.getValue("name").jsonPrimitive.content == name }
            .getValue("value")
            .jsonObject
            .getValue("light")
            .jsonPrimitive
            .content
            .lowercase()

    private fun requireProperty(name: String): String =
        checkNotNull(System.getProperty(name)) { "Run the tests through Gradle, which sets $name." }

    private fun parseXml(file: File): Element {
        assertTrue(file.isFile, "Expected file to exist: $file")
        return DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file).documentElement
    }

    /** Direct children only, so a path that a group scales or moves doesn't count. */
    private fun Element.children(tagName: String): List<Element> =
        List(childNodes.length) { index -> childNodes.item(index) }
            .filterIsInstance<Element>()
            .filter { it.tagName == tagName }

    private companion object {
        const val DRAWABLE = "@drawable/"
        /** The crescent: a circle's outer arc, and a smaller circle's arc back to its start. */
        const val MOON = "M63.76,63.56 A11.5,11.5 0 1 1 53.21,48 A9.4,9.4 0 1 0 63.76,63.56"
        val LAYERS = listOf("background", "foreground", "monochrome")
    }
}
