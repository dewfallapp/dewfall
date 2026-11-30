package io.github.dewfallapp.images

import coil3.toUri
import io.github.dewfallapp.core.data.download.DownloadFiles
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import okhttp3.HttpUrl.Companion.toHttpUrl

// The links are made up: real image hosts with made-up paths, or made-up hosts.
class ImageLinkRuleTest {
    private val youTubeLink = "https://i.ytimg.com/vi/aaaaaaaaaa1/mqdefault.jpg"
    private val files = DownloadFiles(Files.createTempDirectory("downloads").toFile())

    private fun isLoadable(data: Any) = isLoadableImageData(data, files::isThumbnail)

    @Test
    fun `a YouTube image link passes in each form`() {
        assertTrue(isLoadable(youTubeLink))
        assertTrue(isLoadable(youTubeLink.toUri()))
        assertTrue(isLoadable(youTubeLink.toHttpUrl()))
    }

    @Test
    fun `a download's saved thumbnail passes as a File`() {
        assertTrue(isLoadable(files.thumbnail("folder-1")))
    }

    @Test
    fun `any other file fails`() {
        assertFalse(isLoadable(File("/data/data/io.github.dewfallapp/files/a.jpg")))
        assertFalse(isLoadable(File(files.root, "folder-1/video.mp4")))
        assertFalse(isLoadable(File(files.root, "folder-1/../folder-1/thumbnail")))
        assertFalse(isLoadable(File(files.root, "thumbnail")))
    }

    @Test
    fun `a saved thumbnail as a link fails, so only the row's File opens it`() {
        val path = files.thumbnail("folder-1").absolutePath
        assertFalse(isLoadable("file://$path"))
        assertFalse(isLoadable("file://$path".toUri()))
        assertFalse(isLoadable(path))
    }

    @Test
    fun `links to the phone and to other hosts fail in each form`() {
        val refused =
            listOf(
                "file:///data/data/io.github.dewfallapp/cache/a.png",
                "content://media/external/images/1",
                "data:image/png;base64,iVBORw0KGgo=",
                "android.resource://io.github.dewfallapp/drawable/a",
                "https://images.example.invalid/a.jpg",
                "http://i.ytimg.com/vi/aaaaaaaaaa1/default.jpg",
            )
        for (link in refused) {
            assertFalse(isLoadable(link), link)
            assertFalse(isLoadable(link.toUri()), link)
        }
        assertFalse(isLoadable("https://images.example.invalid/a.jpg".toHttpUrl()))
    }

    @Test
    fun `other kinds of data fail`() {
        assertFalse(isLoadable(1))
        assertFalse(isLoadable(byteArrayOf(1, 2, 3)))
        assertFalse(isLoadable(StringBuilder(youTubeLink)))
    }
}
