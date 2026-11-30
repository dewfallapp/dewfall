package io.github.dewfallapp.core.data.download

import android.content.Context
import java.io.File

/** What a download's file holds. Its name is the file's name without the extension. */
enum class DownloadFileKind(internal val fileName: String) {
    /** The picture of a video whose sound is a file of its own. */
    VIDEO("video"),

    /** The sound of a video whose picture is a file of its own. */
    AUDIO("audio"),

    /** A format with both sound and picture. */
    MEDIA("media"),
}

/** The name of the folder under noBackupFilesDir that holds every download's folder. */
private const val DOWNLOADS_FOLDER = "downloads"

/**
 * The downloads' files under [context]'s `noBackupFilesDir`, as Hilt provides them. The image
 * loader in `:app` calls it too, to know which files are saved thumbnails. Reading
 * `noBackupFilesDir` creates the folder if it is missing, so call it off the main thread.
 */
fun downloadFiles(context: Context): DownloadFiles =
    DownloadFiles(File(context.noBackupFilesDir, DOWNLOADS_FOLDER))

/**
 * Where downloads keep their files: one folder per download under [root], which Hilt sets to
 * `noBackupFilesDir/downloads`, app-specific internal storage that no other app can read and that
 * Auto Backup never copies. [root] holds only download folders: each run of the queue deletes every
 * folder there that no download names, so nothing else may live in it. Each folder's name is a
 * random UUID, so no path holds a video ID. A file being written ends in `.part`. A complete media
 * file has its format's extension, and a finished download's saved thumbnail is `thumbnail`, with
 * no extension, because its bytes say whether it is a JPEG or a WebP. #56 plays the complete media
 * files. See docs/architecture.md#downloads-and-cleanup.
 *
 * Paths are user data, as file names are, so never log them.
 */
class DownloadFiles(val root: File) {
    /** The folder of the download named [folder]. */
    fun folder(folder: String): File = File(root, folder)

    /** The file that a [kind] of the download named [folder] is written to. */
    fun part(folder: String, kind: DownloadFileKind): File =
        File(folder(folder), kind.fileName + PART_SUFFIX)

    /** The complete file of a [kind] of the download named [folder], in [mimeType]. */
    fun complete(folder: String, kind: DownloadFileKind, mimeType: String): File =
        File(folder(folder), kind.fileName + "." + extensionOf(mimeType))

    /** The saved thumbnail of the download named [folder], which may not exist. */
    fun thumbnail(folder: String): File = File(folder(folder), THUMBNAIL)

    /** The file that the thumbnail of the download named [folder] is written to. */
    fun thumbnailPart(folder: String): File = File(folder(folder), THUMBNAIL + PART_SUFFIX)

    /**
     * Whether [file] is a download's saved thumbnail: an absolute path with no `.` or `..` part
     * that is exactly `root/<a folder>/thumbnail`. It reads only the path, never the disk, so the
     * image loader may call it on any thread. See ADR 0011.
     */
    fun isThumbnail(file: File): Boolean {
        val path = file.toPath()
        return file.isAbsolute &&
            path.none { it.toString() == "." || it.toString() == ".." } &&
            path.fileName?.toString() == THUMBNAIL &&
            path.parent?.parent == root.absoluteFile.toPath()
    }

    /** Deletes the download named [folder] with its files. Returns whether nothing is left. */
    fun delete(folder: String): Boolean = folder(folder).deleteRecursively()

    /** The names of the folders under [root], or none when it doesn't exist yet. */
    fun folders(): List<String> =
        root.listFiles()?.filter { it.isDirectory }?.map { it.name }.orEmpty()

    private companion object {
        const val PART_SUFFIX = ".part"
        const val THUMBNAIL = "thumbnail"
    }
}

/**
 * The file extension for a format's MIME type: mp4 for video/mp4, m4a for audio/mp4, webm for
 * either webm type, and bin for anything else, which no format of NewPipeExtractor v0.27.1 has.
 */
internal fun extensionOf(mimeType: String): String =
    when (mimeType.substringBefore(';').trim().lowercase()) {
        "video/mp4" -> "mp4"
        "audio/mp4" -> "m4a"
        "video/webm",
        "audio/webm" -> "webm"
        else -> "bin"
    }
