package io.github.dewfallapp.core.data.subscriptions

import io.github.dewfallapp.core.model.Thumbnail
import java.io.File

/** How a request for a picture ended. It holds no link, so it can be logged by name. */
enum class PictureSave {
    /** The image is on the phone, at the target. */
    SAVED,

    /**
     * The image host answered with something the saver doesn't keep: not 200, not an image, too
     * large. Or the file couldn't be written.
     */
    REFUSED,

    /**
     * The request failed before the whole answer came, such as when the image host can't be
     * reached, the connection drops, or the 30-second limit ends it.
     */
    UNREACHABLE,
}

/**
 * Requests a subscribed channel's picture and writes it to a file, through the image client that
 * the rows' images load with, `@ImageCalls`, under ADR 0011's rules. `:core:download` implements
 * it, where the thumbnail saver's request lives, so both share one copy of the request's rules. See
 * openspec/specs/subscriptions/spec.md.
 */
interface ChannelPictureSaver {
    /**
     * The link of the size of [avatars] to save on this phone, or null when there is none, or when
     * that link isn't on one of YouTube's hosts for channel pictures, so nothing is asked for.
     */
    fun linkToSave(avatars: List<Thumbnail>): String?

    /**
     * Requests [link], writes the image into [part] and renames it to [target], and says how it
     * ended. A cancellation cancels the request, deletes [part] and goes on to the caller.
     * Main-safe.
     */
    suspend fun save(link: String, part: File, target: File): PictureSave
}
