package io.github.dewfallapp.images

import coil3.intercept.Interceptor
import coil3.request.ErrorResult
import coil3.request.ImageResult
import io.github.dewfallapp.core.data.download.DownloadFiles
import io.github.dewfallapp.core.model.isYouTubeImageLink
import java.io.File
import okhttp3.HttpUrl

/**
 * Why the image loader refused a request: its data wasn't a YouTube image link. The message is
 * constant text, because the link is user data. See ADR 0007.
 */
internal class RefusedImageLink : Exception("The image loader refused a link")

/**
 * Whether the image loader may load [data]: a link that is a YouTube image link, or a File that
 * [isSavedThumbnail] says is a download's saved thumbnail. A link may come as a String, a Coil Uri,
 * an Android Uri or an OkHttp HttpUrl, and each is judged by its text, so a `file:`, `content:`,
 * `data:` or `android.resource:` link never reaches Coil's own fetchers, even one that names a
 * saved thumbnail. Any other data is refused.
 */
internal fun isLoadableImageData(data: Any, isSavedThumbnail: (File) -> Boolean): Boolean =
    when (data) {
        is File -> isSavedThumbnail(data)
        is String -> isYouTubeImageLink(data)
        is coil3.Uri,
        is android.net.Uri,
        is HttpUrl -> isYouTubeImageLink(data.toString())
        else -> false
    }

/**
 * The image loader's first interceptor, which runs before Coil maps or fetches anything: it lets a
 * request through only when [isLoadableImageData] allows its data, and fails any other with
 * [RefusedImageLink], so the row keeps its placeholder. A File passes only when it is a saved
 * thumbnail in the downloads' files that [savedFiles] gives, which it asks for only for a File,
 * because finding the downloads' folder may touch the disk. See ADR 0011.
 */
internal class ImageLinkRule(private val savedFiles: suspend () -> DownloadFiles) : Interceptor {
    override suspend fun intercept(chain: Interceptor.Chain): ImageResult {
        val request = chain.request
        val files = if (request.data is File) savedFiles() else null
        val allowed = isLoadableImageData(request.data) { files?.isThumbnail(it) == true }
        return if (allowed) {
            chain.proceed()
        } else {
            ErrorResult(image = null, request = request, throwable = RefusedImageLink())
        }
    }
}
