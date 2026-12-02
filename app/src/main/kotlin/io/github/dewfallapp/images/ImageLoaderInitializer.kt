package io.github.dewfallapp.images

import android.content.Context
import androidx.startup.Initializer
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.serviceLoaderEnabled
import io.github.dewfallapp.core.data.download.downloadFiles
import io.github.dewfallapp.core.data.subscriptions.channelPictureFiles
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.Path.Companion.toOkioPath

/** The disk cache's folder, under the app's cache folder, which Android may clear. */
internal const val IMAGE_CACHE_FOLDER = "images"

/** The most bytes of images the disk cache keeps, 64 MiB. */
private const val IMAGE_CACHE_BYTES = 64L * 1024 * 1024

/**
 * The app's image loader: [ImageLinkRule] before anything else, which also lets a download's saved
 * thumbnail and a subscribed channel's saved picture through, so Coil's own file fetcher reads
 * them, no fetcher that Coil finds on its own, the network fetcher with [sharedImageClient], a disk
 * cache of 64 MiB in the app's cache folder, and Coil's default memory cache. [filesDispatcher]
 * finds the folders of the saved images for ImageLinkRule. It sets no logger, so Coil writes
 * nothing to logcat. See ADR 0011.
 */
internal fun dewfallImageLoader(
    context: PlatformContext,
    filesDispatcher: CoroutineDispatcher = Dispatchers.IO,
): ImageLoader {
    // Read once, off the main thread, and only when a row asks for a File, because finding
    // noBackupFilesDir creates the folder when it is missing.
    val savedFiles = lazy { SavedImageFiles(downloadFiles(context), channelPictureFiles(context)) }
    return ImageLoader.Builder(context)
        .serviceLoaderEnabled(false)
        .components {
            add(ImageLinkRule { withContext(filesDispatcher) { savedFiles.value } })
            add(OkHttpNetworkFetcherFactory(callFactory = { sharedImageClient }))
        }
        .diskCache {
            DiskCache.Builder()
                .directory(context.cacheDir.resolve(IMAGE_CACHE_FOLDER).toOkioPath())
                .maxSizeBytes(IMAGE_CACHE_BYTES)
                .build()
        }
        .build()
}

/**
 * Sets Coil's singleton to [dewfallImageLoader] when the app starts. App Startup runs it under any
 * Application class, so the emulator tests, which run under HiltTestApplication, use the same
 * loader as the app.
 */
class ImageLoaderInitializer : Initializer<Unit> {
    override fun create(context: Context) {
        SingletonImageLoader.setSafe { dewfallImageLoader(it) }
    }

    override fun dependencies(): List<Class<out Initializer<*>>> = emptyList()
}
