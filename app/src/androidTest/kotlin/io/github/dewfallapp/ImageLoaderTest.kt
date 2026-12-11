package io.github.dewfallapp

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import coil3.SingletonImageLoader
import coil3.request.CachePolicy
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import io.github.dewfallapp.core.data.download.downloadFiles
import io.github.dewfallapp.images.IMAGE_CACHE_FOLDER
import io.github.dewfallapp.images.RefusedImageLink
import io.github.dewfallapp.images.dewfallImageLoader
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.CoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toOkioPath
import org.junit.runner.RunWith

/**
 * Checks that the emulator tests, which run under HiltTestApplication, use the app's image loader,
 * which ImageLoaderInitializer sets when the app starts, and not Coil's default one. The links are
 * ones that Coil's default loader would load without the network: a small image that the test
 * writes in the cache folder, and one of Android's own drawables. The app's loader refuses both
 * with RefusedImageLink, as it refuses a link to any host but YouTube's image hosts. It also builds
 * a loader of its own with [dewfallImageLoader] and a files dispatcher of the test's own, and loads
 * a saved thumbnail through it, so the folders of the saved images are found on the dispatcher the
 * loader was given. Nothing here reaches the network. See ADR 0011.
 */
@RunWith(AndroidJUnit4::class)
class ImageLoaderTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val loader = SingletonImageLoader.get(context)

    private fun refuses(data: Any) = runBlocking {
        val result = loader.execute(ImageRequest.Builder(context).data(data).build())
        assertIs<ErrorResult>(result, data.toString())
        assertIs<RefusedImageLink>(result.throwable, data.toString())
    }

    @Test
    fun theSingletonIsTheAppsLoader() {
        assertEquals(
            context.cacheDir.resolve(IMAGE_CACHE_FOLDER).toOkioPath(),
            loader.diskCache?.directory,
        )
    }

    @Test
    fun aFileLinkIsRefused() {
        val file = context.cacheDir.resolve("image-loader-test.png")
        file.outputStream().use { out ->
            Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
                .compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        try {
            refuses("file://${file.absolutePath}")
        } finally {
            file.delete()
        }
    }

    @Test
    fun aResourceLinkIsRefused() {
        refuses("android.resource://android/${android.R.drawable.ic_menu_add}")
    }

    @Test
    fun aLinkToAnotherHostIsRefused() {
        refuses("https://images.example.invalid/a.png")
    }

    @Test
    fun aLoaderFindsSavedImagesOnTheFilesDispatcherItWasGiven() {
        val dispatches = AtomicInteger()
        // The test's own dispatcher, which counts what it runs and hands it to Dispatchers.IO.
        val files =
            object : CoroutineDispatcher() {
                override fun dispatch(context: CoroutineContext, block: Runnable) {
                    dispatches.incrementAndGet()
                    Dispatchers.IO.dispatch(context, block)
                }
            }
        // A clearly named folder of the test's own, which no row names. A run of the queue deletes
        // every folder there that no download names, so a run that an earlier test left behind,
        // such as a backup job, could delete it before the load. The window is short.
        val thumbnail = downloadFiles(context).thumbnail("image-loader-test")
        thumbnail.parentFile!!.mkdirs()
        thumbnail.outputStream().use { out ->
            Bitmap.createBitmap(2, 2, Bitmap.Config.ARGB_8888)
                .compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        // Coil's DiskCache says "It is an error to have two [DiskCache] instances active in the
        // same directory at the same time". This loader names the singleton's cache folder, but
        // creates its disk cache only when a request uses it, so both caches stay off and the test
        // never reads its diskCache.
        val own = dewfallImageLoader(context, filesDispatcher = files)
        try {
            val result = runBlocking {
                own.execute(
                    ImageRequest.Builder(context)
                        .data(thumbnail)
                        .memoryCachePolicy(CachePolicy.DISABLED)
                        .diskCachePolicy(CachePolicy.DISABLED)
                        .build(),
                )
            }

            assertIs<SuccessResult>(result)
            assertTrue(dispatches.get() > 0)
        } finally {
            own.shutdown()
            thumbnail.parentFile!!.deleteRecursively()
        }
    }
}
