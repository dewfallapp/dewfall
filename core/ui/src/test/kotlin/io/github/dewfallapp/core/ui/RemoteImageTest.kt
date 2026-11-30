package io.github.dewfallapp.core.ui

import io.github.dewfallapp.core.model.Thumbnail
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RemoteImageTest {
    @Test
    fun `the link is the size that fits, and an empty list has none`() {
        val small = Thumbnail("https://images.example.invalid/small.jpg", width = 120, height = 68)
        val large = Thumbnail("https://images.example.invalid/large.jpg", width = 336, height = 188)

        assertEquals(large.url, imageLink(listOf(small, large), widthPx = 189))
        assertEquals(small.url, imageLink(listOf(small, large), widthPx = 72))
        assertNull(imageLink(emptyList(), widthPx = 189))
    }
}
