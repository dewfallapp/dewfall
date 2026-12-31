package io.github.dewfallapp.buildlogic.licenses

/** An artifact that the release build uses, with the [licenses] that its own POM names. */
internal data class Component(
    val group: String,
    val artifact: String,
    val version: String,
    val licenses: List<PomLicense> = emptyList(),
) {
    /** The artifact without its version, as a pattern names it. */
    val module: String
        get() = "$group:$artifact"
}

/** A license as a POM names it. */
internal data class PomLicense(val name: String, val url: String)

/** The SPDX identifiers of the license addresses that the shipped artifacts' POMs name. */
private val licensesByAddress =
    mapOf(
        "www.apache.org/licenses/LICENSE-2.0.txt" to "Apache-2.0",
        "www.apache.org/licenses/LICENSE-2.0" to "Apache-2.0",
        "opensource.org/licenses/BSD-3-Clause" to "BSD-3-Clause",
        "github.com/google/desugar_jdk_libs/blob/master/LICENSE" to
            "GPL-2.0-with-classpath-exception",
        "www.gnu.org/licenses/gpl-3.0.txt" to "GPL-3.0-or-later",
        "jsoup.org/license" to "MIT",
        "www.mozilla.org/MPL/2.0/index.txt" to "MPL-2.0",
    )

/** The license's SPDX identifier, or null for an address that isn't in the table. */
internal val PomLicense.spdx: String?
    get() = licensesByAddress[url.substringAfter("://")]

/**
 * Compares licenses.json with what the release build uses, and returns one message for each
 * difference, or none. [textFiles] are the names of the license texts in the assets folders. See
 * docs/testing.md#the-license-checks.
 */
internal fun licenseProblems(
    entries: List<LicenseEntry>,
    components: List<Component>,
    textFiles: Set<String>,
): List<String> =
    duplicateProblems(entries) +
        components.sortedBy { it.module }.flatMap { componentProblems(it, entries) } +
        entries.flatMap { unusedProblems(it, entries, components) } +
        textProblems(entries, textFiles)

/** The entry and the pattern that cover [component], or null. The most exact pattern wins. */
internal fun coveringEntry(
    component: Component,
    entries: List<LicenseEntry>,
): Pair<LicenseEntry, String>? =
    entries
        .flatMap { entry -> entry.covers.map { pattern -> entry to pattern } }
        .filter { (_, pattern) -> matches(pattern, component) }
        // A pattern for one artifact holds a colon and beats every group. Of two groups, the longer
        // one is the more exact.
        .maxWithOrNull(compareBy({ (_, pattern) -> ':' in pattern }, { it.second.length }))

private fun matches(pattern: String, component: Component): Boolean {
    if (':' in pattern) return pattern == component.module
    val group = pattern.removeSuffix(".*")
    return pattern.endsWith(".*") &&
        (component.group == group || component.group.startsWith("$group."))
}

private fun duplicateProblems(entries: List<LicenseEntry>): List<String> {
    val ids = entries.groupBy { it.id }.filterValues { it.size > 1 }.keys
    val patterns = entries.flatMap { it.covers }.groupBy { it }.filterValues { it.size > 1 }.keys
    return ids.map { "Two entries in $LIST_FILE have the id \"$it\". Give one another id." } +
        patterns.map { "\"$it\" is in \"covers\" twice in $LIST_FILE. Remove one." }
}

private fun componentProblems(component: Component, entries: List<LicenseEntry>): List<String> {
    val name = "${component.module}:${component.version}"
    val (entry, pattern) =
        coveringEntry(component, entries)
            ?: return listOf(
                "$name ships, but no entry covers it. Add \"${component.module}\" to \"covers\" " +
                    "of its project's entry in $LIST_FILE, or add this entry and fill in every " +
                    "TODO:\n" +
                    entryToPaste(component, component.licenses.singleOrNull()?.spdx),
            )
    return licenseProblem(component, name, entry, pattern) + versionProblem(component, name, entry)
}

private fun licenseProblem(
    component: Component,
    name: String,
    entry: LicenseEntry,
    pattern: String,
): List<String> {
    val where = "entry \"${entry.id}\" in $LIST_FILE"
    val unknown = component.licenses.filter { it.spdx == null }
    val named = component.licenses.mapNotNull { it.spdx }.toSet()
    return when {
        component.licenses.isEmpty() && ':' !in pattern -> {
            listOf(
                "$name names no license in its own POM, and only \"$pattern\" covers it. Read " +
                    "its license at its source, then add \"${component.module}\" to \"covers\" " +
                    "of the $where, or of an entry with that license.",
            )
        }
        unknown.isNotEmpty() -> {
            unknown.map {
                "$name names a license that the check doesn't know: \"${it.name}\", ${it.url}. " +
                    "If AGENTS.md's license rule allows it, add the address to licensesByAddress " +
                    "in build-logic's LicenseRules.kt, and check the $where."
            }
        }
        named.isNotEmpty() && named != setOf(entry.license) -> {
            listOf(
                "$name is under ${named.joinToString(" and ")}, but the $where says " +
                    "${entry.license}. Change that entry's \"license\" and \"texts\", or add " +
                    "this entry for the artifact and fill in every TODO:\n" +
                    entryToPaste(component, named.singleOrNull()),
            )
        }
        else -> emptyList()
    }
}

private fun versionProblem(
    component: Component,
    name: String,
    entry: LicenseEntry,
): List<String> =
    if (entry.version == null || entry.version == component.version) {
        emptyList()
    } else {
        listOf(
            "$name ships, but the entry \"${entry.id}\" in $LIST_FILE is for ${entry.version}. " +
                "Take the notices and the source link from ${component.version}, then set the " +
                "entry's \"version\" to \"${component.version}\".",
        )
    }

private fun unusedProblems(
    entry: LicenseEntry,
    entries: List<LicenseEntry>,
    components: List<Component>,
): List<String> {
    val used = components.mapNotNull { coveringEntry(it, entries)?.second }.toSet()
    val unused =
        entry.covers
            .filter { it !in used }
            .map {
                "Nothing that ships matches \"$it\" any more. Remove it from \"covers\" of the " +
                    "entry \"${entry.id}\" in $LIST_FILE, or the whole entry if nothing is left."
            }
    val inside = entry.inside?.artifact
    val holderGone = inside != null && components.none { it.module == inside }
    return if (holderGone) {
        val gone =
            "$inside, which holds the project of the entry \"${entry.id}\", doesn't ship any " +
                "more. Change the entry's \"inside\" in $LIST_FILE, or remove the entry."
        unused + gone
    } else {
        unused
    }
}

private fun textProblems(entries: List<LicenseEntry>, textFiles: Set<String>): List<String> {
    val noText =
        entries
            .filter { it.texts.isEmpty() }
            .map { "The entry \"${it.id}\" in $LIST_FILE has no \"texts\". Add its license." }
    val missing = entries.flatMap { entry ->
        entry.texts
            .filter { it !in textFiles }
            .map {
                "The entry \"${entry.id}\" in $LIST_FILE names the text $it, which isn't in " +
                    "$TEXT_FOLDERS. Add the file, or change the entry's \"texts\"."
            }
    }
    val named = entries.flatMap { it.texts }.toSet()
    val unused =
        (textFiles - named).sorted().map {
            "No entry in $LIST_FILE names the text $it. Add it to an entry's \"texts\", or " +
                "delete the file."
        }
    return noText + missing + unused
}
