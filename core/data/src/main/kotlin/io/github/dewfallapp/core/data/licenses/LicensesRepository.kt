package io.github.dewfallapp.core.data.licenses

import io.github.dewfallapp.core.model.LicensedProject
import io.github.dewfallapp.core.model.ProjectLicense

/**
 * The licenses of everything the app ships, from files inside the app. It never uses the network.
 * See docs/architecture.md#the-open-source-licenses.
 */
interface LicensesRepository {
    /**
     * Dewfall first, then the other projects by name, or null when the files couldn't be read. A
     * project of which R8 leaves nothing in the release APK isn't among them.
     */
    suspend fun projects(): List<LicensedProject>?

    /** The project with [id] with its texts, or null when it couldn't be read. */
    suspend fun project(id: String): ProjectLicense?
}
