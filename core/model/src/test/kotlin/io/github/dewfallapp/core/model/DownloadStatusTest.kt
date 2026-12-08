package io.github.dewfallapp.core.model

import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DownloadStatusTest {
    private val none = DownloadProgress(downloadedBytes = 0, totalBytes = null)

    @Test
    fun `only the app's waiting downloads wait for space`() {
        assertFailsWith<IllegalArgumentException> { DownloadStatus.Waiting(none, forSpace = true) }
    }

    @Test
    fun `the app's waiting download may wait for space or not, the user's only not`() {
        assertTrue(DownloadStatus.Waiting(none, forSpace = true, byApp = true).forSpace)
        assertTrue(DownloadStatus.Waiting(none, forSpace = false, byApp = true).byApp)
        assertFalse(DownloadStatus.Waiting(none).byApp)
    }
}
