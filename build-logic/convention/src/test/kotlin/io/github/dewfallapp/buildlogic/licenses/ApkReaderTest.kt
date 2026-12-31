package io.github.dewfallapp.buildlogic.licenses

import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith

private val COMPONENT = Component("org.example", "library", "1.0")

class ApkReaderTest {
    private val folder = kotlin.io.path.createTempDirectory("apk").toFile()

    @AfterTest
    fun tearDown() {
        folder.deleteRecursively()
    }

    @Test
    fun `it reads every dex file, the files and the mapping of an APK`() {
        val apk =
            zip(
                "app.apk",
                "classes.dex" to dex("a/B"),
                "classes2.dex" to dex("c/D", "c/E\$F"),
                "assets/list" to byteArrayOf(1, 2),
            )
        val mapping = File(folder, "mapping.txt").apply { writeText("a.B -> a.B:\n") }

        val contents = readApk(apk, mapping)

        assertEquals(setOf("a/B", "c/D", "c/E\$F"), contents.classes)
        assertEquals(setOf("a/B"), contents.mapped)
        assertContains(contents.files.keys, "assets/list")
    }

    @Test
    fun `it refuses a dex version that it can't read`() {
        val newer = dex("a/B").also { it[6] = '1'.code.toByte() }
        newer[5] = '4'.code.toByte()

        assertFailsWith<IllegalStateException> { dexClasses(newer) }
    }

    @Test
    fun `the mapping gives each class and each origin of inlined code`() {
        val mapping =
            """
            # compiler: R8
            a.B -> a.B:
            # {"id":"sourceFile","fileName":"B.java"}
                int field -> field
                1:1:void own(int):5:5 -> own
                2:2:void c.D.<init>(e.F):6:6 -> own
                java.lang.Object g.H${'$'}I.get() -> get
            j.K -> R8${'$'}${'$'}REMOVED${'$'}${'$'}CLASS${'$'}${'$'}0:
            """
                .trimIndent()

        // A parameter's type, e.F, is no trace of its class.
        assertEquals(setOf("a/B", "c/D", "g/H\$I", "j/K"), mappedClasses(mapping.lineSequence()))
    }

    @Test
    fun `a jar gives its classes and its other files`() {
        val jar =
            zip(
                "library.jar",
                "org/example/A.class" to byteArrayOf(1),
                "module-info.class" to byteArrayOf(1),
                "META-INF/versions/9/org/example/A.class" to byteArrayOf(1),
                "META-INF/MANIFEST.MF" to byteArrayOf(1),
                "META-INF/NOTICE.md" to byteArrayOf(1),
            )

        val contents = readArtifact(COMPONENT, jar, desugared = false)

        assertEquals(setOf("org/example/A"), contents.classes)
        assertEquals(setOf("META-INF/NOTICE.md"), contents.files.keys)
    }

    @Test
    fun `an aar gives the classes of its jars, its assets and its native libraries`() {
        val classes =
            zip(
                "classes.jar",
                "org/example/A.class" to byteArrayOf(1),
                "inside.txt" to byteArrayOf(3, 4),
            )
        val aar =
            zip(
                "library.aar",
                "classes.jar" to classes.readBytes(),
                "libs/more.jar" to
                    zip("more.jar", "org/example/B.class" to byteArrayOf(1)).readBytes(),
                "lint.jar" to
                    zip("lint.jar", "org/example/Lint.class" to byteArrayOf(1)).readBytes(),
                "assets/list" to byteArrayOf(1),
                "jni/x86/libone.so" to byteArrayOf(1),
                "proguard.txt" to byteArrayOf(1),
            )

        val contents = readArtifact(COMPONENT, aar, desugared = false)

        assertEquals(setOf("org/example/A", "org/example/B"), contents.classes)
        assertEquals(
            setOf("inside.txt", "assets/list", "lib/x86/libone.so"),
            contents.files.keys,
        )
        // The checksum of a file inside a jar inside the aar is the one that the APK would have.
        val apk = zip("app.apk", "inside.txt" to byteArrayOf(3, 4))
        val mapping = File(folder, "mapping.txt").apply { writeText("") }
        assertEquals(readApk(apk, mapping).files["inside.txt"], contents.files["inside.txt"])
    }

    @Test
    fun `the desugared library's classes have the names that the build gives them`() {
        val jar =
            zip(
                "desugar.jar",
                "java/net/URLDecoder.class" to byteArrayOf(1),
                "sun/nio/A.class" to byteArrayOf(1),
            )

        val contents = readArtifact(COMPONENT, jar, desugared = true)

        assertEquals(setOf("j$/net/URLDecoder", "j$/sun/nio/A"), contents.classes)
    }

    private fun zip(name: String, vararg files: Pair<String, ByteArray>): File {
        val bytes = ByteArrayOutputStream()
        ZipOutputStream(bytes).use { zip ->
            for ((path, content) in files) {
                zip.putNextEntry(ZipEntry(path))
                zip.write(content)
                zip.closeEntry()
            }
        }
        return File(folder, name).apply { writeBytes(bytes.toByteArray()) }
    }

    /** A dex file with only the tables that [dexClasses] reads: strings, types and classes. */
    private fun dex(vararg classes: String): ByteArray {
        val header = 0x70
        val strings = header
        val types = strings + classes.size * 4
        val definitions = types + classes.size * 4
        val texts = definitions + classes.size * 32
        val content = classes.map { "L$it;" }
        val dex =
            ByteBuffer.allocate(texts + content.sumOf { it.length + 2 })
                .order(ByteOrder.LITTLE_ENDIAN)
        dex.put("dex\n039\u0000".toByteArray())
        dex.putInt(0x3C, strings).putInt(0x44, types)
        dex.putInt(0x60, classes.size).putInt(0x64, definitions)
        var text = texts
        content.forEachIndexed { index, name ->
            dex.putInt(strings + index * 4, text)
            dex.putInt(types + index * 4, index)
            dex.putInt(definitions + index * 32, index)
            dex.position(text)
            dex.put(name.length.toByte()).put(name.toByteArray()).put(0)
            text += name.length + 2
        }
        return dex.array()
    }
}
