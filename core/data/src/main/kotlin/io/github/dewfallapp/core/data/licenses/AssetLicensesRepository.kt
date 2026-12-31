package io.github.dewfallapp.core.data.licenses

import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.LicenseId
import io.github.dewfallapp.core.model.LicenseLink
import io.github.dewfallapp.core.model.LicenseLinkKind
import io.github.dewfallapp.core.model.LicensedProject
import io.github.dewfallapp.core.model.ProjectLicense
import java.io.IOException
import java.io.InputStream
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

/** The list's file name, next to the texts. */
private const val LIST = "licenses.json"

/** Dewfall's own entry, which comes first. */
private const val DEWFALL = "dewfall"

/** Opens a file of the assets' licenses folder by its name. */
internal fun interface LicenseFiles {
    /** Opens [name]. It may throw IOException. Blocking, so call it off the main thread. */
    fun open(name: String): InputStream
}

/**
 * Reads licenses.json and the texts it names from [files], on [dispatcher], each time a screen
 * asks. The build checks the list against what ships, so a failure here means that the phone
 * couldn't read the app's own files.
 */
internal class AssetLicensesRepository
@Inject
constructor(
    private val files: LicenseFiles,
    @LicensesDispatcher private val dispatcher: CoroutineDispatcher,
    logger: Logger,
) : LicensesRepository {
    private val log = logger.withTag("Licenses")

    override suspend fun projects(): List<LicensedProject>? = read { entries ->
        entries
            .map { it.project() }
            .sortedWith(compareBy({ it.id != DEWFALL }, { it.name.lowercase() }))
    }

    override suspend fun project(id: String): ProjectLicense? = read { entries ->
        entries
            .firstOrNull { it.id == id }
            ?.let { entry ->
                ProjectLicense(
                    project = entry.project(),
                    copyright = entry.copyright,
                    links = entry.links.map { it.link() },
                    texts = entry.texts.map { paragraphs(text(it)) },
                )
            }
    }

    /** Runs [block] with the entries that the app shows, or gives null when a read failed. */
    private suspend fun <T> read(block: (List<LicenseEntry>) -> T?): T? =
        withContext(dispatcher) {
            try {
                val entries = json.decodeFromString<List<LicenseEntry>>(text(LIST))
                block(entries.filterNot { it.removed })
            } catch (error: IOException) {
                log.warn("Licenses couldn't be read", error = error)
                null
            } catch (error: SerializationException) {
                log.warn("Licenses couldn't be read", error = error)
                null
            }
        }

    private fun text(name: String): String =
        files.open(name).use { it.readBytes().toString(Charsets.UTF_8) }
}

/** The fields that only the build checks aren't in [LicenseEntry]. */
private val json = Json { ignoreUnknownKeys = true }

private fun LicenseEntry.project(): LicensedProject =
    LicensedProject(id, name, LicenseId.entries.first { it.spdx == license })

private fun LicenseEntryLink.link(): LicenseLink =
    LicenseLink(
        kind = LicenseLinkKind.entries.first { it.name.lowercase() == kind },
        address = address,
        versionInDewfallsSource = versionInDewfallsSource,
    )

/**
 * The parts of [text] between its empty lines, so a screen can draw a long license part by part.
 * The line breaks and the spaces inside a part stay as they are.
 */
internal fun paragraphs(text: String): List<String> {
    val paragraphs = mutableListOf<MutableList<String>>()
    var open = false
    for (line in text.lineSequence()) {
        if (line.isBlank()) {
            open = false
        } else {
            if (!open) paragraphs += mutableListOf<String>()
            paragraphs.last() += line
            open = true
        }
    }
    return paragraphs.map { it.joinToString("\n") }
}
