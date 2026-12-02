package io.github.dewfallapp.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ThumbnailSizeTest {
    private fun size(name: String, width: Int?) =
        Thumbnail(url = "https://images.example.invalid/$name.jpg", width = width, height = null)

    private val small = size("small", 120)
    private val medium = size("medium", 320)
    private val large = size("large", 480)

    @Test
    fun `the smallest size at least as wide as the space is picked`() {
        assertEquals(medium, listOf(small, medium, large).forWidth(189))
        assertEquals(medium, listOf(large, small, medium).forWidth(189))
    }

    @Test
    fun `an exact width is picked`() {
        assertEquals(medium, listOf(small, medium, large).forWidth(320))
    }

    @Test
    fun `the widest size is picked when none is wide enough`() {
        assertEquals(large, listOf(small, medium, large).forWidth(600))
    }

    @Test
    fun `of two sizes with the same width, the first is picked`() {
        val other = size("other", 320)
        assertEquals(medium, listOf(small, medium, other).forWidth(189))
        assertEquals(other, listOf(other, medium).forWidth(600))
    }

    @Test
    fun `sizes with no width count only when no size has one`() {
        val unknown = size("unknown", null)
        val unknownToo = size("unknownToo", null)
        assertEquals(small, listOf(unknown, small).forWidth(600))
        assertEquals(unknown, listOf(unknown, unknownToo).forWidth(600))
    }

    @Test
    fun `an empty list has no size`() {
        assertNull(emptyList<Thumbnail>().forWidth(189))
    }

    @Test
    fun `the width grows with the font size and the density, rounded up`() {
        assertEquals(72, imageWidthPx(widthDp = 72f, fontScale = 1f, density = 1f))
        assertEquals(189, imageWidthPx(widthDp = 72f, fontScale = 1f, density = 2.625f))
        assertEquals(432, imageWidthPx(widthDp = 72f, fontScale = 2f, density = 3f))
        assertEquals(109, imageWidthPx(widthDp = 72f, fontScale = 1.5f, density = 1.005f))
    }

    @Test
    fun `a font scale below 1 counts as 1, as the boxes never shrink`() {
        assertEquals(144, imageWidthPx(widthDp = 72f, fontScale = 0.85f, density = 2f))
    }

    @Test
    fun `a saved thumbnail is picked for the row's box at twice the font size`() {
        assertEquals(378, savedThumbnailWidthPx(density = 2.625f))
        assertEquals(144, savedThumbnailWidthPx(density = 1f))
        assertEquals(290, savedThumbnailWidthPx(density = 2.01f))
        assertEquals(large, listOf(small, medium, large).forWidth(savedThumbnailWidthPx(2.625f)))
    }

    @Test
    fun `a saved channel picture is picked for a card's emblem at twice the font size`() {
        assertEquals(210, savedChannelPictureWidthPx(density = 2.625f))
        assertEquals(80, savedChannelPictureWidthPx(density = 1f))
        // A check's answer gives channel pictures at 72, 120 and 160 pixels, so the widest wins.
        val avatars = listOf(size("s72", 72), size("s120", 120), size("s160", 160))
        assertEquals(avatars[2], avatars.forWidth(savedChannelPictureWidthPx(2.625f)))
        assertEquals(avatars[1], avatars.forWidth(savedChannelPictureWidthPx(1.5f)))
    }
}
