package io.github.dewfallapp.core.data.licenses

import kotlinx.serialization.Serializable

/**
 * One project in licenses.json, with the fields that the app shows. `covers`, `version` and
 * `inside` are for the build's checks. [license] is an SPDX identifier, [texts] are file names in
 * the same folder, and [removed] marks a project of which the release APK holds nothing.
 * docs/testing.md#the-license-checks explains each field.
 */
@Serializable
internal data class LicenseEntry(
    val id: String,
    val name: String,
    val license: String,
    val copyright: List<String>,
    val texts: List<String>,
    val links: List<LicenseEntryLink>,
    val removed: Boolean = false,
)

/** A link of an entry, whose [kind] is `source` or `website`. */
@Serializable
internal data class LicenseEntryLink(
    val kind: String,
    val address: String,
    val versionInDewfallsSource: Boolean = false,
)
