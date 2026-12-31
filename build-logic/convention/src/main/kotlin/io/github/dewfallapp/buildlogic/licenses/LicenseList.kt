package io.github.dewfallapp.buildlogic.licenses

import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import java.io.File

/** The list's path, as the checks' messages name it. */
internal const val LIST_FILE = "core/data/src/main/assets/licenses/licenses.json"

/** The folders that hold the license texts, as the checks' messages name them. */
internal const val TEXT_FOLDERS =
    "core/data/src/main/assets/licenses/ or core/designsystem/src/main/assets/licenses/"

/**
 * One project in licenses.json, with the fields that the build checks. The app reads the others.
 *
 * [covers] holds patterns for the artifacts that ship: a `group:artifact`, or a group with
 * everything below it, such as `androidx.*`. [removed] is true when R8 leaves nothing of the
 * project in the release APK. [version] is set when the entry's texts and links belong to one
 * version. [inside] is set for data that sits inside an artifact of another project.
 */
internal data class LicenseEntry(
    val id: String,
    val license: String,
    val texts: List<String>,
    val covers: List<String> = emptyList(),
    val removed: Boolean = false,
    val version: String? = null,
    val inside: Inside? = null,
)

/** A [file] of the APK that comes from [artifact], as `group:artifact`. */
internal data class Inside(val artifact: String, val file: String)

/** Reads licenses.json. */
internal fun readLicenseList(file: File): List<LicenseEntry> =
    (JsonSlurper().parse(file) as List<*>).map { entry -> licenseEntry(entry as Map<*, *>) }

private fun licenseEntry(entry: Map<*, *>): LicenseEntry =
    LicenseEntry(
        id = entry["id"] as String,
        license = entry["license"] as String,
        texts = strings(entry["texts"]),
        covers = strings(entry["covers"]),
        removed = entry["removed"] == true,
        version = entry["version"] as String?,
        inside =
            (entry["inside"] as Map<*, *>?)?.let {
                Inside(artifact = it["artifact"] as String, file = it["file"] as String)
            },
    )

private fun strings(value: Any?): List<String> = (value as List<*>?).orEmpty().map { it as String }

/**
 * The files in [folders], each as its path inside its folder. The app looks a text up right in the
 * folder, so a text that moved to a folder below it is missing under its own name. It leaves out
 * hidden files, such as the .DS_Store that Finder writes.
 */
internal fun textNames(folders: Iterable<File>): Set<String> =
    folders
        .flatMap { folder ->
            val files = folder.walkTopDown().filter { it.isFile && !it.name.startsWith(".") }
            files.map { it.relativeTo(folder).invariantSeparatorsPath }
        }
        .toSet()

/** A whole entry for [component], for a person to paste into the list and complete. */
internal fun entryToPaste(component: Component, license: String?): String {
    val entry =
        linkedMapOf(
            "id" to component.artifact,
            "name" to "TODO: the project's name",
            "license" to (license ?: "TODO: its SPDX identifier"),
            "copyright" to listOf("TODO: its copyright lines"),
            "texts" to listOf("TODO: the files with its license and notices"),
            "links" to listOf(linkedMapOf("kind" to "source", "address" to "TODO: https://")),
            "covers" to listOf(component.module),
        )
    return JsonOutput.prettyPrint(JsonOutput.toJson(entry))
}
