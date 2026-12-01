package io.github.dewfallapp

import android.app.job.JobScheduler
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.WorkManager
import coil3.SingletonImageLoader
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import io.github.dewfallapp.core.data.download.DownloadFiles
import io.github.dewfallapp.core.data.download.DownloadsRepository
import io.github.dewfallapp.core.data.download.PlayableDownload
import io.github.dewfallapp.core.data.download.PlayableDownloads
import io.github.dewfallapp.core.model.DownloadStatus
import io.github.dewfallapp.fake.TestThumbnailImage
import io.github.dewfallapp.fake.TestThumbnails
import io.github.dewfallapp.fake.TestVideo
import io.github.dewfallapp.images.RefusedImageLink
import java.io.File
import javax.inject.Inject
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Rule
import org.junit.runner.RunWith

/** How long a download of the test video may take on a cold emulator. */
private const val DOWNLOAD_TIMEOUT_MS = 60_000L

/**
 * A download keeps its thumbnail through the real job and runner, with FakeImageCallsModule's image
 * host: the file is in the download's folder, the image loader opens it and refuses a copy of it
 * under another name, the download still plays from its files, and removing the download deletes
 * it. MainActivity shows, so the app is visible when the download is scheduled, as a user-initiated
 * job needs, but it shows only the empty inbox of the in-memory database. No screen ever lists the
 * test video, so Coil, which the tests don't replace, never sees its made-up link. See
 * docs/testing.md#emulator-tests.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class SavedThumbnailTest {
    @get:Rule(order = 0) val hilt = HiltAndroidRule(this)

    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    @Inject lateinit var downloads: DownloadsRepository

    @Inject lateinit var playable: PlayableDownloads

    @Inject lateinit var files: DownloadFiles

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    /** The test video, with the made-up thumbnail that only this test gives. */
    private val video = TestVideo.summary.copy(thumbnails = TestThumbnails)

    @BeforeTest
    fun inject() {
        hilt.inject()
        files.root.deleteRecursively()
    }

    @AfterTest
    fun cleanUp() {
        context.getSystemService(JobScheduler::class.java).cancelAll()
        WorkManager.getInstance(context).cancelAllWork().result.get()
        files.root.deleteRecursively()
    }

    @Test
    fun aFinishedDownloadKeepsItsThumbnailUntilItIsRemoved() = runBlocking {
        downloads.download(video)
        val done =
            withTimeout(DOWNLOAD_TIMEOUT_MS) {
                downloads.status(video.id).first { it is DownloadStatus.Downloaded }
            }

        val saved = File(assertNotNull(assertIs<DownloadStatus.Downloaded>(done).savedThumbnail))
        assertTrue(files.isThumbnail(saved))
        assertContentEquals(TestThumbnailImage, saved.readBytes())
        // The thumbnail isn't in the recorded bytes, so the download still plays from its files.
        assertIs<PlayableDownload.Separate>(playable.playable(video.id))

        // The app's own image loader opens the saved file, and no other file in its folder, even
        // one with the same readable image, so only the rule can refuse it.
        val loader = SingletonImageLoader.get(context)
        val opened = loader.execute(ImageRequest.Builder(context).data(saved).build())
        assertIs<SuccessResult>(opened)
        val other = File(saved.parentFile, "thumbnail-copy")
        saved.copyTo(other)
        val refused = loader.execute(ImageRequest.Builder(context).data(other).build())
        assertIs<RefusedImageLink>(assertIs<ErrorResult>(refused).throwable)
        other.delete()

        downloads.remove(video.id)
        withTimeout(DOWNLOAD_TIMEOUT_MS) {
            downloads.status(video.id).first { it is DownloadStatus.NotDownloaded }
        }
        assertFalse(saved.exists())
        assertEquals(emptyList(), files.folders())
    }
}
