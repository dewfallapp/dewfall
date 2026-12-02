package io.github.dewfallapp.core.data.subscriptions

import android.content.Context
import java.io.File
import java.util.UUID

/** The name of the folder under noBackupFilesDir that holds the saved channel pictures. */
private const val CHANNEL_PICTURES_FOLDER = "channel-pictures"

/** A name that [ChannelPictureFiles] gives a picture: a UUID in its canonical lower-case form. */
private val PictureName = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")

/**
 * The saved channel pictures under [context]'s `noBackupFilesDir`, as Hilt provides them. The image
 * loader in `:app` calls it too, to know which files are saved channel pictures. Reading
 * `noBackupFilesDir` creates the folder if it is missing, so call it off the main thread.
 */
fun channelPictureFiles(context: Context): ChannelPictureFiles =
    ChannelPictureFiles(File(context.noBackupFilesDir, CHANNEL_PICTURES_FOLDER))

/**
 * Where a check keeps the subscribed channels' pictures: one file per picture, right under [root],
 * which Hilt sets to `noBackupFilesDir/channel-pictures`, app-specific internal storage that no
 * other app can read and that Auto Backup never copies. Each file's name is a random UUID, with no
 * extension, because its bytes say whether it is a JPEG or a WebP, so no path holds a channel ID. A
 * file being written ends in `.part`. Each subscribed channel's row names its file, and
 * ChannelPictures deletes every file in [root] that no row names, so nothing else may live in it.
 * See openspec/specs/subscriptions/spec.md.
 *
 * Paths are user data, as file names are, so never log them.
 */
class ChannelPictureFiles(val root: File) {
    /** A new name for a picture, which no file has yet. */
    fun newName(): String = UUID.randomUUID().toString()

    /** The saved picture named [name], which may not exist. */
    fun file(name: String): File = File(root, name)

    /** The file that the picture named [name] is written to. */
    fun part(name: String): File = File(root, name + PART_SUFFIX)

    /** The names of the files in [root], `.part` files included, or none when it doesn't exist. */
    fun names(): List<String> = root.listFiles()?.filter { it.isFile }?.map { it.name }.orEmpty()

    /**
     * Whether [file] is a saved channel picture: an absolute path with no `.` or `..` part that is
     * exactly `root/<a name that [newName] gives>`. It reads only the path, never the disk, so the
     * image loader may call it on any thread. See ADR 0011.
     */
    fun isPicture(file: File): Boolean {
        val path = file.toPath()
        return file.isAbsolute &&
            path.none { it.toString() == "." || it.toString() == ".." } &&
            path.fileName?.toString()?.let { PictureName.matches(it) } == true &&
            path.parent == root.absoluteFile.toPath()
    }

    private companion object {
        const val PART_SUFFIX = ".part"
    }
}
