package io.github.dewfallapp.core.ui

import io.github.dewfallapp.core.model.Thumbnail
import java.io.File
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

    @Test
    fun `a saved thumbnail loads first, and the link after it failed`() {
        val sizes =
            listOf(Thumbnail("https://images.example.invalid/large.jpg", width = 336, height = 188))
        val saved = "/data/no_backup/downloads/folder-1/thumbnail"

        assertEquals(File(saved), imageModel(saved, savedFailed = false, sizes, widthPx = 189))
        assertEquals(sizes[0].url, imageModel(saved, savedFailed = true, sizes, widthPx = 189))
        assertEquals(sizes[0].url, imageModel(null, savedFailed = false, sizes, widthPx = 189))
        assertNull(imageModel(null, savedFailed = false, emptyList(), widthPx = 189))
        assertNull(imageModel(saved, savedFailed = true, emptyList(), widthPx = 189))
    }
}
