package io.github.dewfallapp.buildlogic.licenses

/**
 * What an artifact would leave in the APK: its [classes], as `a/b/C`, and its [files], each path in
 * the APK with the file's checksum.
 */
internal data class ArtifactContents(
    val component: Component,
    val classes: Set<String>,
    val files: Map<String, Long>,
)

/**
 * What the release APK holds: the [classes] in its dex files, its [files] with their checksums, and
 * [mapped], the classes that R8's mapping file names, also as the origin of inlined code.
 */
internal data class ApkContents(
    val classes: Set<String>,
    val mapped: Set<String>,
    val files: Map<String, Long>,
)

/**
 * Four annotations inside jsr305 that say in their own headers that they are under CC BY 2.5, which
 * AGENTS.md's license rule doesn't list. On December 31, 2026 the maintainer allowed jsr305 only as
 * long as the released app doesn't contain them, so a trace of one always fails, whatever
 * licenses.json says. Don't remove or weaken this rule without the maintainer's own answer.
 */
private val neverShipped =
    setOf("GuardedBy", "Immutable", "NotThreadSafe", "ThreadSafe").map {
        "javax/annotation/concurrent/$it"
    }

/** A class of the app itself, which every release APK holds, to prove that the reading works. */
private const val APP_CLASS = "io/github/dewfallapp/MainActivity"

/**
 * Compares the `removed` marks in licenses.json with what the release APK holds, and returns one
 * message for each difference, or none. An entry without artifacts, such as the font's, has nothing
 * to look for. See docs/testing.md#the-license-checks.
 */
internal fun apkProblems(
    entries: List<LicenseEntry>,
    artifacts: List<ArtifactContents>,
    apk: ApkContents,
): List<String> {
    if (APP_CLASS !in apk.classes || APP_CLASS !in apk.mapped) {
        return listOf(
            "The check found no $APP_CLASS in the release APK or in R8's mapping file, so it " +
                "can't tell what R8 left. Look at how ApkContents is read in build-logic.",
        )
    }
    // Only the stops if there are any, because an advice to change jsr305's mark would contradict
    // them.
    return neverShipped
        .mapNotNull { neverShippedProblem(it, apk) }
        .ifEmpty { entryProblems(entries, artifacts, apk) }
}

private fun entryProblems(
    entries: List<LicenseEntry>,
    artifacts: List<ArtifactContents>,
    apk: ApkContents,
): List<String> {
    val byEntry = artifacts.groupBy { coveringEntry(it.component, entries)?.first?.id }
    return entries
        .filter { it.covers.isNotEmpty() }
        .mapNotNull { markProblem(it, byEntry[it.id].orEmpty(), apk) } +
        entries.mapNotNull { insideProblem(it, apk) }
}

private fun neverShippedProblem(name: String, apk: ApkContents): String? {
    val held = name in apk.classes || name in apk.mapped
    if (!held) return null
    return "STOP. The release APK holds a trace of ${name.replace('/', '.')} from jsr305, " +
        "which is under CC BY 2.5. The maintainer allowed jsr305 only as long as the released " +
        "app doesn't contain it. Don't merge and don't release: ask the maintainer. No edit of " +
        "$LIST_FILE changes this rule."
}

private fun markProblem(
    entry: LicenseEntry,
    artifacts: List<ArtifactContents>,
    apk: ApkContents,
): String? {
    val trace = artifacts.firstNotNullOfOrNull { artifact -> traceOf(artifact, apk) }
    return when {
        entry.removed && trace != null -> {
            "The entry \"${entry.id}\" in $LIST_FILE says \"removed\", but the release APK holds " +
                "$trace. Remove \"removed\" from that entry, so the app lists the project."
        }
        !entry.removed && trace == null -> {
            "The release APK holds nothing of the entry \"${entry.id}\" in $LIST_FILE. Add " +
                "\"removed\": true to that entry, so the app doesn't list the project."
        }
        else -> null
    }
}

private fun traceOf(artifact: ArtifactContents, apk: ApkContents): String? {
    val from = "from ${artifact.component.module}"
    val held = artifact.classes.firstOrNull { it in apk.classes }
    val mapped = artifact.classes.firstOrNull { it in apk.mapped }
    val file = artifact.files.entries.firstOrNull { apk.files[it.key] == it.value }?.key
    return when {
        held != null -> "the class $held $from"
        mapped != null -> "code of the class $mapped $from, which R8's mapping file names"
        file != null -> "the file $file $from"
        else -> null
    }
}

private fun insideProblem(entry: LicenseEntry, apk: ApkContents): String? {
    val file = entry.inside?.file ?: return null
    val held = file in apk.files
    return when {
        held && entry.removed -> {
            "The entry \"${entry.id}\" in $LIST_FILE says \"removed\", but the release APK holds " +
                "$file. Remove \"removed\" from that entry."
        }
        !held && !entry.removed -> {
            "The release APK doesn't hold $file, which the entry \"${entry.id}\" in $LIST_FILE " +
                "is about. Change the entry's \"inside\", or add \"removed\": true to it."
        }
        else -> null
    }
}
