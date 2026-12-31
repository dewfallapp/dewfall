package io.github.dewfallapp.core.model

/** A license of something that the app ships, with [spdx], its SPDX identifier. */
enum class LicenseId(val spdx: String) {
    APACHE_2_0("Apache-2.0"),
    BSD_3_CLAUSE("BSD-3-Clause"),
    GPL_2_0_CLASSPATH("GPL-2.0-with-classpath-exception"),
    GPL_3_0("GPL-3.0"),
    GPL_3_0_OR_LATER("GPL-3.0-or-later"),
    MIT("MIT"),
    MPL_2_0("MPL-2.0"),
    OFL_1_1("OFL-1.1"),
}

/** A project whose work the app ships: the list's row of it. [id] names it inside the app. */
data class LicensedProject(val id: String, val name: String, val license: LicenseId)

/** Where a project's link goes. */
enum class LicenseLinkKind {
    SOURCE,
    WEBSITE,
}

/**
 * An https [address] of a project. With [versionInDewfallsSource], the address names no version,
 * and Dewfall's own source says which one the app ships.
 */
data class LicenseLink(
    val kind: LicenseLinkKind,
    val address: String,
    val versionInDewfallsSource: Boolean = false,
)

/**
 * Everything to show about one [project]: its [copyright] lines, its [links], and its [texts], the
 * notices first and then the license, each as its paragraphs.
 */
data class ProjectLicense(
    val project: LicensedProject,
    val copyright: List<String>,
    val links: List<LicenseLink>,
    val texts: List<List<String>>,
)
