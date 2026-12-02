package io.github.dewfallapp.core.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import coil3.compose.AsyncImage
import io.github.dewfallapp.core.model.Thumbnail
import io.github.dewfallapp.core.model.forWidth
import io.github.dewfallapp.core.model.imageWidthPx
import java.io.File

/** The link of the size of [thumbnails] to load into a space [widthPx] wide, or null for none. */
internal fun imageLink(thumbnails: List<Thumbnail>, widthPx: Int): String? =
    thumbnails.forWidth(widthPx)?.url

/**
 * What to load: the [savedImage]'s file while it hasn't [savedFailed], else the link of the size of
 * [thumbnails] that fits a space [widthPx] wide, or null for neither. See
 * openspec/specs/list-images/spec.md.
 */
internal fun imageModel(
    savedImage: String?,
    savedFailed: Boolean,
    thumbnails: List<Thumbnail>,
    widthPx: Int,
): Any? =
    if (savedImage != null && !savedFailed) {
        File(savedImage)
    } else {
        imageLink(thumbnails, widthPx)
    }

/**
 * A [savedImage], the path of a download's saved thumbnail or a subscribed channel's saved picture,
 * when there is one, or else the size of [thumbnails] that fits a space [width] wide at the default
 * font size, drawn to fill the space and cut to it, over whatever placeholder lies under it. While
 * it loads, and when it can't, it draws nothing, so the placeholder shows. A saved image that
 * fails, such as a missing file, gives way to the links. The failure is remembered only while the
 * image stays composed, so a row that scrolls back into view tries the file once more. It asks for
 * nothing when there is neither. It is hidden from screen readers: the row's text says what it
 * shows.
 */
@Composable
internal fun RemoteImage(
    thumbnails: List<Thumbnail>,
    width: Dp,
    modifier: Modifier = Modifier,
    savedImage: String? = null,
) {
    val density = LocalDensity.current
    var savedFailed by remember(savedImage) { mutableStateOf(false) }
    val model =
        imageModel(
            savedImage,
            savedFailed,
            thumbnails,
            imageWidthPx(width.value, density.fontScale, density.density),
        )
    if (model != null) {
        AsyncImage(
            model = model,
            contentDescription = null,
            modifier = modifier,
            contentScale = ContentScale.Crop,
            onError = if (model is File) { _ -> savedFailed = true } else null,
        )
    }
}
