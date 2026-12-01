package io.github.dewfallapp.core.model

/** The bytes in a gigabyte, 1,000 to a kilobyte, as `fileSize` in `:core:ui` counts. */
private const val BYTES_PER_GIGABYTE = 1_000_000_000L

/**
 * The storage limit's choices, in the order the Settings dialog offers them: the most space that
 * the downloads the app starts by itself may take on the phone. See the settings and downloads
 * specs in openspec/ and ADR 0005. The user picked it, so it is user data under ADR 0007: never log
 * it.
 */
// The choices are the numbers the user reads in the dialog, so naming them adds nothing.
@Suppress("MagicNumber")
enum class StorageLimit(val gigabytes: Int) {
    GB_5(5),
    GB_10(10),
    GB_20(20),
    GB_50(50);

    /** The limit in bytes, with 1,000,000,000 bytes to a gigabyte, so "10 GB" is exactly it. */
    val bytes: Long
        get() = gigabytes * BYTES_PER_GIGABYTE

    companion object {
        /** The limit until the user chooses one, the design brief's preselected choice. */
        val DEFAULT = GB_10

        /** The choice of [gigabytes], or null when no choice has that number. */
        fun ofGigabytes(gigabytes: Int): StorageLimit? = entries.firstOrNull {
            it.gigabytes == gigabytes
        }
    }
}
