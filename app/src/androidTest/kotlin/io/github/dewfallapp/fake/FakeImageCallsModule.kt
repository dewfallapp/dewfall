package io.github.dewfallapp.fake

import android.graphics.Bitmap
import android.graphics.Color
import dagger.Module
import dagger.Provides
import dagger.hilt.components.SingletonComponent
import dagger.hilt.testing.TestInstallIn
import io.github.dewfallapp.core.data.media.ImageCalls
import io.github.dewfallapp.core.model.Channel
import io.github.dewfallapp.core.model.ChannelId
import io.github.dewfallapp.core.model.ChannelUploads
import io.github.dewfallapp.core.model.Thumbnail
import io.github.dewfallapp.images.ImageCallsModule
import java.io.ByteArrayOutputStream
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody

/**
 * A made-up thumbnail link on YouTube's image host, which only SavedThumbnailTest's video has. The
 * fake answers it, and no screen ever shows it, so Coil, whose loader the tests don't replace,
 * never asks for it.
 */
const val TEST_THUMBNAIL_LINK = "https://i.ytimg.com/vi/test-thumb/hqdefault.jpg"

/**
 * The channel that only ChannelPictureTest subscribes to, with [TEST_AVATAR_LINK] as its picture
 * and no videos, so the inbox never shows a card for it. No other test lists or subscribes to it.
 */
object PictureChannel {
    val id = ChannelId("UCdewfallPictureChannel0")

    val channel: Channel
        get() =
            Channel(
                id = id,
                name = "Dewfall picture channel",
                avatars = listOf(Thumbnail(TEST_AVATAR_LINK, width = 160, height = 160)),
                description = "",
            )

    val uploads: ChannelUploads
        get() = ChannelUploads(channel = channel, videos = emptyList())
}

/**
 * A made-up channel picture link on YouTube's host for channel pictures, which only
 * ChannelPictureTest's channel, [PictureChannel], has. The fake answers it, and no screen ever
 * shows that channel, so Coil never asks for it.
 */
const val TEST_AVATAR_LINK = "https://yt3.ggpht.com/made-up-test-avatar=s160"

/** The made-up thumbnail's one size. */
val TestThumbnails = listOf(Thumbnail(TEST_THUMBNAIL_LINK, width = 480, height = 360))

/** A small real PNG, drawn on the phone, so Coil can decode the saved file. */
val TestThumbnailImage: ByteArray by lazy {
    val bitmap = Bitmap.createBitmap(4, 3, Bitmap.Config.ARGB_8888)
    bitmap.eraseColor(Color.GRAY)
    ByteArrayOutputStream().use { out ->
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        out.toByteArray()
    }
}

/**
 * Replaces the download job's image calls in every emulator test. Its interceptor answers every
 * request itself and never calls `chain.proceed`: [TestThumbnailImage] for [TEST_THUMBNAIL_LINK]
 * and [TEST_AVATAR_LINK], and 404 for any other link, so no emulator test reaches YouTube's image
 * hosts. It replaces the calls of the download job and of the check's channel pictures only: the
 * image loader, which App Startup builds outside Hilt, keeps the real client. See
 * docs/testing.md#emulator-tests.
 */
@Module
@TestInstallIn(components = [SingletonComponent::class], replaces = [ImageCallsModule::class])
object FakeImageCallsModule {
    @Provides
    @ImageCalls
    fun provideImageCalls(): Call.Factory =
        OkHttpClient.Builder()
            .addInterceptor { chain ->
                val request = chain.request()
                val found = request.url.toString() in setOf(TEST_THUMBNAIL_LINK, TEST_AVATAR_LINK)
                Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(if (found) 200 else 404)
                    .message(if (found) "OK" else "Not Found")
                    .body(
                        if (found) {
                            TestThumbnailImage.toResponseBody("image/png".toMediaType())
                        } else {
                            ByteArray(0).toResponseBody("text/plain".toMediaType())
                        },
                    )
                    .build()
            }
            .build()
}
