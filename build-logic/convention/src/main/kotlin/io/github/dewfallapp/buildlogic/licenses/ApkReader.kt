package io.github.dewfallapp.buildlogic.licenses

import java.io.File
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipInputStream

private const val CLASS = ".class"

/** The places of a dex file's header that hold the offsets of its tables. See [dexClasses]. */
private const val STRING_IDS = 0x3C
private const val TYPE_IDS = 0x44
private const val CLASS_COUNT = 0x60
private const val CLASS_DEFS = 0x64
private const val CLASS_DEF_SIZE = 32

/** Reads what [apk] holds, with the class names from [mapping], R8's mapping file. */
internal fun readApk(apk: File, mapping: File): ApkContents =
    ZipFile(apk).use { zip ->
        val entries = zip.entries().asSequence().filterNot { it.isDirectory }.toList()
        ApkContents(
            classes =
                entries
                    .filter { it.name.matches(Regex("""classes\d*\.dex""")) }
                    .flatMap { dexClasses(zip.getInputStream(it).readBytes()) }
                    .toSet(),
            mapped = mapping.useLines { mappedClasses(it) },
            files = entries.associate { it.name to it.crc },
        )
    }

/**
 * The names of the classes that a dex file defines, as `a/b/C`. The format's header, string_ids,
 * type_ids and class_defs are at https://source.android.com/docs/core/runtime/dex-format. The
 * container format of version 041 puts several dex files in one, which this doesn't read, so it
 * fails on it.
 */
internal fun dexClasses(dex: ByteArray): Set<String> {
    val version = String(dex, 4, 3, Charsets.US_ASCII)
    check(version < "041") { "The check of the release APK can't read dex version $version." }
    val data = ByteBuffer.wrap(dex).order(ByteOrder.LITTLE_ENDIAN)
    val stringIds = data.getInt(STRING_IDS)
    val typeIds = data.getInt(TYPE_IDS)
    val classDefs = data.getInt(CLASS_DEFS)
    return (0 until data.getInt(CLASS_COUNT))
        .map { index ->
            val type = data.getInt(classDefs + index * CLASS_DEF_SIZE)
            val descriptor = data.getInt(typeIds + type * Int.SIZE_BYTES)
            val text = data.getInt(stringIds + descriptor * Int.SIZE_BYTES)
            // A descriptor such as "La/b/C;".
            dexString(dex, text).removePrefix("L").removeSuffix(";")
        }
        .toSet()
}

/** The string at [offset], which starts with its length, in as many bytes as have the top bit. */
private fun dexString(dex: ByteArray, offset: Int): String {
    var start = offset
    while (dex[start] < 0) start++
    start++
    var end = start
    while (dex[end] != 0.toByte()) end++
    return String(dex, start, end - start, Charsets.UTF_8)
}

/**
 * The classes that R8's mapping file names, as `a/b/C`: each class with its line, and each class
 * that a line of a method names as the origin of inlined code. The format is at
 * https://r8.googlesource.com/r8/+/refs/heads/main/doc/retrace.md.
 */
internal fun mappedClasses(lines: Sequence<String>): Set<String> {
    val classes = mutableSetOf<String>()
    for (line in lines) {
        when {
            line.startsWith("#") || line.isBlank() -> Unit
            !line[0].isWhitespace() -> classes += line.substringBefore(" -> ").replace('.', '/')
            '(' in line -> {
                // "1:1:void a.b.C.method(int):5:5 -> x". Without a class, the method is the
                // class's own.
                val method = line.substringBefore('(').substringAfterLast(' ')
                if ('.' in method) classes += method.substringBeforeLast('.').replace('.', '/')
            }
        }
    }
    return classes
}

/**
 * What [artifact], a jar or an aar, would leave in the APK. With [desugared], it is the desugared
 * library, whose classes the build renames from `java` to `j$`.
 */
internal fun readArtifact(
    component: Component,
    artifact: File,
    desugared: Boolean,
): ArtifactContents {
    val classes = mutableSetOf<String>()
    val files = mutableMapOf<String, Long>()
    ZipFile(artifact).use { zip ->
        for (entry in zip.entries()) {
            val name = entry.name
            when {
                entry.isDirectory -> Unit
                artifact.extension == "aar" && name.endsWith(".jar") -> {
                    if (name == "classes.jar" || name.startsWith("libs/")) {
                        readJar(zip.getInputStream(entry), classes, files)
                    }
                }
                artifact.extension == "aar" -> pathInApk(name)?.let { files[it] = entry.crc }
                else -> addJarEntry(entry, entry.crc, classes, files)
            }
        }
    }
    val names = if (desugared) classes.mapTo(mutableSetOf(), ::desugaredName) else classes
    return ArtifactContents(component, names, files)
}

private fun readJar(
    input: InputStream,
    classes: MutableSet<String>,
    files: MutableMap<String, Long>,
) {
    ZipInputStream(input).use { jar ->
        generateSequence { jar.nextEntry }
            .filterNot { it.isDirectory }
            .forEach { entry ->
                // Reading to its end makes the stream know the entry's checksum.
                jar.readBytes()
                jar.closeEntry()
                addJarEntry(entry, entry.crc, classes, files)
            }
    }
}

private fun addJarEntry(
    entry: ZipEntry,
    checksum: Long,
    classes: MutableSet<String>,
    files: MutableMap<String, Long>,
) {
    val name = entry.name
    when {
        name.endsWith("module-info$CLASS") || name.startsWith("META-INF/versions/") -> Unit
        name.endsWith(CLASS) -> classes += name.removeSuffix(CLASS)
        // Every jar and every APK has a manifest of its own.
        name != "META-INF/MANIFEST.MF" -> files[name] = checksum
    }
}

/** Where a file of an aar sits in the APK, or null for one that only the build reads. */
private fun pathInApk(name: String): String? =
    when {
        name.startsWith("assets/") -> name
        name.startsWith("jni/") -> "lib/${name.removePrefix("jni/")}"
        else -> null
    }

private fun desugaredName(name: String): String =
    if (name.startsWith("java/")) "j$/${name.removePrefix("java/")}" else "j$/$name"
