package io.github.dewfallapp.core.model

import kotlin.math.ceil

/**
 * The width of a video row's thumbnail box at the default font size, in dp, as in the design
 * system's VideoRow. The box grows with the font size. `:core:ui` draws it, and the download job
 * saves a thumbnail for it.
 */
const val VIDEO_ROW_THUMBNAIL_WIDTH_DP = 72f

/**
 * The largest font scale that Android offers: "Starting in Android 14, the system supports font
 * scaling up to 200%" (developer.android.com/about/versions/14/features#non-linear-font-scaling).
 */
const val MAX_FONT_SCALE = 2f

/**
 * The width in pixels of a space [widthDp] wide at the default font size, which grows with
 * [fontScale] but never shrinks below it, as the rows' boxes and emblems do, on a screen of
 * [density] pixels per dp. Rounded up, so the image is never narrower than its space.
 */
fun imageWidthPx(widthDp: Float, fontScale: Float, density: Float): Int =
    ceil(widthDp * fontScale.coerceAtLeast(1f) * density).toInt()

/**
 * The width in pixels that a download's saved thumbnail is picked for, on a screen of [density]
 * pixels per dp: a video row's box at the largest font scale, so no font size stretches it when
 * YouTube gives a size that wide. A larger display size later still can. See
 * openspec/specs/downloads/spec.md.
 */
fun savedThumbnailWidthPx(density: Float): Int =
    imageWidthPx(VIDEO_ROW_THUMBNAIL_WIDTH_DP, MAX_FONT_SCALE, density)

/**
 * The width of a channel's emblem on an inbox card and in a Channels screen row, at the default
 * font size, in dp, as in the "Inbox" and "Channels" frames. The emblem grows with the font size.
 * The screens draw it, and a check saves a subscribed channel's picture for it.
 */
const val CHANNEL_CARD_EMBLEM_DP = 40f

/**
 * The width in pixels that a subscribed channel's saved picture is picked for, on a screen of
 * [density] pixels per dp: a card's emblem at the largest font scale. YouTube may give no size that
 * wide, and then the widest is saved. See openspec/specs/subscriptions/spec.md.
 */
fun savedChannelPictureWidthPx(density: Float): Int =
    imageWidthPx(CHANNEL_CARD_EMBLEM_DP, MAX_FONT_SCALE, density)

/**
 * The size of an image to load into a space [widthPx] pixels wide: the smallest size with a width
 * that is at least [widthPx] wide, or the widest when none is. Sizes whose width YouTube didn't
 * give count only when no size has a width, and then the first of them is the one. Null for an
 * empty list. Sizes of the same width keep the list's order, so the first of them wins.
 */
fun List<Thumbnail>.forWidth(widthPx: Int): Thumbnail? {
    val sized = mapNotNull { thumbnail -> thumbnail.width?.let { width -> thumbnail to width } }
    if (sized.isEmpty()) return firstOrNull()
    val wideEnough = sized.filter { (_, width) -> width >= widthPx }
    val chosen =
        if (wideEnough.isNotEmpty()) {
            wideEnough.minBy { (_, width) -> width }
        } else {
            sized.maxBy { (_, width) -> width }
        }
    return chosen.first
}
