package io.github.dewfallapp.core.download

import io.github.dewfallapp.core.data.media.ImageCalls
import io.github.dewfallapp.core.data.subscriptions.ChannelPictureSaver
import io.github.dewfallapp.core.data.subscriptions.PictureSave
import io.github.dewfallapp.core.logging.LogField
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.Thumbnail
import io.github.dewfallapp.core.model.forWidth
import io.github.dewfallapp.core.model.isYouTubeAvatarLink
import io.github.dewfallapp.core.model.savedChannelPictureWidthPx
import java.io.File
import javax.inject.Inject
import kotlinx.coroutines.CoroutineDispatcher
import okhttp3.Call

/**
 * Saves a subscribed channel's picture for the check, through [ImageFileFetch] and the image client
 * that the rows load images with: the size for a card's emblem at the largest font scale on this
 * screen, only from yt3.ggpht.com or yt3.googleusercontent.com. A request that fails before the
 * whole answer came, such as a host that can't be reached or the 30-second limit, is UNREACHABLE,
 * which makes the check ask for no more pictures. An answer it doesn't keep, or a file it can't
 * write, is REFUSED, and the check goes on. It logs one warning with the reason's name, never the
 * link or the path. See openspec/specs/subscriptions/spec.md and ADR 0011.
 */
internal class FetchChannelPictureSaver
@Inject
constructor(
    @ImageCalls calls: Call.Factory,
    private val screen: ScreenDensity,
    @DownloadDispatcher dispatcher: CoroutineDispatcher,
    logger: Logger,
) : ChannelPictureSaver {
    private val log = logger.withTag("ChannelPictures")
    private val fetch = ImageFileFetch(calls, dispatcher)

    override fun linkToSave(avatars: List<Thumbnail>): String? =
        avatars.forWidth(savedChannelPictureWidthPx(screen.density()))?.url?.takeIf {
            isYouTubeAvatarLink(it)
        }

    override suspend fun save(link: String, part: File, target: File): PictureSave {
        // linkToSave already checked it. Checked again, so no caller can send another link.
        if (!isYouTubeAvatarLink(link)) return PictureSave.REFUSED
        val miss = fetch.save(link, part, target)
        if (miss != null) log.warn("Channel picture not saved", LogField.state("reason", miss))
        return when (miss) {
            null -> PictureSave.SAVED
            ImageMiss.IO -> PictureSave.UNREACHABLE
            else -> PictureSave.REFUSED
        }
    }
}
