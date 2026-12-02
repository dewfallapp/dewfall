package io.github.dewfallapp

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import coil3.SingletonImageLoader
import coil3.request.ErrorResult
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import io.github.dewfallapp.core.data.subscriptions.ChannelPictureFiles
import io.github.dewfallapp.core.data.subscriptions.CheckOutcome
import io.github.dewfallapp.core.data.subscriptions.SubscriptionsRepository
import io.github.dewfallapp.core.data.subscriptions.UploadsChecker
import io.github.dewfallapp.fake.PictureChannel
import io.github.dewfallapp.fake.TestThumbnailImage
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

/** How long a check of one channel may take on a cold emulator. */
private const val CHECK_TIMEOUT_MS = 30_000L

/**
 * A check keeps a subscribed channel's picture, through the real checker and keeper, with
 * FakeYouTubeModule's channel and FakeImageCallsModule's image host: the file is in the pictures'
 * folder, the subscription names it, the image loader opens it and refuses a copy of it under
 * another name, and unsubscribing deletes it. No activity starts, so no screen ever shows the
 * channel, and Coil, which the tests don't replace, never sees its made-up link. See
 * docs/testing.md#emulator-tests.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class ChannelPictureTest {
    @get:Rule val hilt = HiltAndroidRule(this)

    @Inject lateinit var subscriptions: SubscriptionsRepository

    @Inject lateinit var checker: UploadsChecker

    @Inject lateinit var pictures: ChannelPictureFiles

    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @BeforeTest
    fun inject() {
        hilt.inject()
        pictures.root.deleteRecursively()
    }

    @AfterTest
    fun cleanUp() {
        pictures.root.deleteRecursively()
    }

    @Test
    fun aCheckKeepsThePictureUntilTheUserUnsubscribes() = runBlocking {
        subscriptions.subscribe(PictureChannel.channel)
        // Subscribing alone asks for no picture.
        assertEquals(null, subscriptions.subscribedChannel(PictureChannel.id).first()?.savedPicture)

        assertEquals(
            CheckOutcome.FINISHED,
            withTimeout(CHECK_TIMEOUT_MS) { checker.runInBackground() },
        )

        val path = subscriptions.subscribedChannel(PictureChannel.id).first()?.savedPicture
        val saved = File(assertNotNull(path))
        assertTrue(pictures.isPicture(saved))
        assertContentEquals(TestThumbnailImage, saved.readBytes())
        assertEquals(listOf(saved.name), pictures.names())

        // The app's own image loader opens the saved file, and no other file in its folder, even
        // one with the same readable image, so only the rule can refuse it.
        val loader = SingletonImageLoader.get(context)
        val opened = loader.execute(ImageRequest.Builder(context).data(saved).build())
        assertIs<SuccessResult>(opened)
        val other = File(pictures.root, "picture-copy")
        saved.copyTo(other)
        val refused = loader.execute(ImageRequest.Builder(context).data(other).build())
        assertIs<RefusedImageLink>(assertIs<ErrorResult>(refused).throwable)
        other.delete()

        // A second check finds the same link and the file, so it keeps the same picture.
        assertEquals(
            CheckOutcome.FINISHED,
            withTimeout(CHECK_TIMEOUT_MS) { checker.runInBackground() },
        )
        assertEquals(path, subscriptions.subscribedChannel(PictureChannel.id).first()?.savedPicture)

        subscriptions.unsubscribe(PictureChannel.id)

        assertFalse(saved.exists())
        assertEquals(emptyList(), pictures.names())
    }
}
