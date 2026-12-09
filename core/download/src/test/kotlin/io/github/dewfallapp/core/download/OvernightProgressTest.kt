package io.github.dewfallapp.core.download

import android.app.Notification
import io.github.dewfallapp.core.logging.LogLevel
import io.github.dewfallapp.core.logging.LogWriter
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.DownloadProgress
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest

/** Records what the notice asks of the notification, and answers whether it shows. */
internal class FakeProgressShade : ProgressShade {
    val calls = mutableListOf<String>()
    var afterPost: () -> Unit = {}
    var shown = true
    /** The answers of the next reads, before [shown] answers again. */
    val reads = ArrayDeque<Boolean>()
    var failPost = false
    var failRead = false
    var failCancel = false

    override fun post(look: ProgressLook) {
        if (failPost) throw IOException("No post")
        calls += "post ${look.place}/${look.of} ${look.percent}"
        afterPost()
    }

    override fun isShown(): Boolean {
        if (failRead) throw IOException("No read")
        return reads.removeFirstOrNull() ?: shown
    }

    override fun cancel() {
        if (failCancel) throw IOException("No cancel")
        calls += "cancel"
    }
}

/** A progress of [percent] of a 100-byte video. */
private fun at(percent: Int) = DownloadProgress(percent.toLong(), 100)

/**
 * The progress notification's rules, as the downloads spec's "A notification shows the progress of
 * the app's own downloads" and the requirements after it say.
 */
// currentTime, which shows how long a turn's end waits before it reads again, is experimental.
@OptIn(ExperimentalCoroutinesApi::class)
internal class OvernightProgressTest {
    private val shade = FakeProgressShade()
    private val time = TestTimeSource()
    private val lines = mutableListOf<String>()
    private val logger =
        Logger(LogWriter { _, _, text -> lines += text.lineSequence().first() }, LogLevel.DEBUG)
    private val factory = OvernightProgressFactory(shade, time, logger)
    private val notice = factory.create()

    @Test
    fun `nothing shows before the run's first progress`() = runTest {
        notice.next(1, 3)

        assertEquals(emptyList(), shade.calls)
    }

    @Test
    fun `the first progress posts the place, the total and the percent`() = runTest {
        notice.next(1, 3)
        notice.progress(at(10))

        assertEquals(listOf("post 1/3 10"), shade.calls)
    }

    @Test
    fun `a size not known yet posts no percent`() = runTest {
        notice.next(2, 3)
        notice.progress(DownloadProgress(10, null))

        assertEquals(listOf("post 2/3 null"), shade.calls)
    }

    @Test
    fun `the same percent posts nothing, a later new one posts`() = runTest {
        notice.next(1, 3)
        notice.progress(at(10))
        time += 2.seconds
        notice.progress(at(10))
        notice.progress(at(20))

        assertEquals(listOf("post 1/3 10", "post 1/3 20"), shade.calls)
    }

    @Test
    fun `reports less than a second apart post once a second, the latest each time`() = runTest {
        notice.next(1, 1)
        for (percent in 1..10) {
            notice.progress(at(percent))
            time += 300.milliseconds
        }

        // Posts at 0, 1.2 s and 2.4 s, each with the percent of its report.
        assertEquals(listOf("post 1/1 1", "post 1/1 5", "post 1/1 9"), shade.calls)
    }

    @Test
    fun `the next video's place shows at once after the pace, with no percent`() = runTest {
        notice.next(1, 3)
        notice.progress(at(100))
        time += 1.seconds
        notice.next(2, 3)

        assertEquals(listOf("post 1/3 100", "post 2/3 null"), shade.calls)
    }

    @Test
    fun `the next video's place within the pace waits for its first progress`() = runTest {
        notice.next(1, 3)
        notice.progress(at(100))
        time += 200.milliseconds
        notice.next(2, 3)
        time += 1.seconds
        notice.progress(at(5))

        assertEquals(listOf("post 1/3 100", "post 2/3 5"), shade.calls)
    }

    @Test
    fun `a swiped notification doesn't come back in the run`() = runTest {
        notice.next(1, 3)
        notice.progress(at(10))
        shade.shown = false
        time += 2.seconds
        notice.progress(at(20))
        notice.next(2, 3)
        notice.progress(at(5))
        notice.paused()
        // The run goes on after the user's download.
        notice.next(2, 3)
        notice.progress(at(6))

        assertEquals(listOf("post 1/3 10", "cancel"), shade.calls)
    }

    @Test
    fun `each turn's end takes it away, and the next turn posts it again`() = runTest {
        notice.next(1, 3)
        notice.progress(at(10))
        time += 2.seconds
        notice.paused()
        time += 2.seconds
        notice.next(1, 3)
        notice.progress(at(11))

        assertEquals(listOf("post 1/3 10", "cancel", "post 1/3 11"), shade.calls)
    }

    @Test
    fun `a turn's end with nothing posted takes nothing away`() = runTest {
        notice.next(1, 3)
        notice.paused()

        assertEquals(emptyList(), shade.calls)
    }

    @Test
    fun `a swipe found at a turn's end counts`() = runTest {
        notice.next(1, 3)
        notice.progress(at(10))
        shade.shown = false
        time += 2.seconds
        notice.paused()
        time += 2.seconds
        notice.next(1, 3)
        notice.progress(at(11))

        assertEquals(listOf("post 1/3 10", "cancel"), shade.calls)
    }

    @Test
    fun `a check right after a post is no swipe`() = runTest {
        notice.next(1, 3)
        notice.progress(at(10))
        // Android hasn't listed the post yet when the turn ends, and lists it within the pace.
        shade.reads += false
        time += 100.milliseconds
        notice.paused()
        time += 2.seconds
        notice.next(1, 3)
        notice.progress(at(11))

        assertEquals(listOf("post 1/3 10", "cancel", "post 1/3 11"), shade.calls)
        // The turn's end waited out the rest of the pace before it read again.
        assertEquals(900, currentTime)
    }

    @Test
    fun `a swipe within the pace before a turn's end counts`() = runTest {
        notice.next(1, 3)
        notice.progress(at(10))
        // The user swipes it half a second after the post, and the run gives way at once.
        shade.shown = false
        time += 500.milliseconds
        notice.paused()
        shade.shown = true
        time += 2.seconds
        notice.next(1, 3)
        notice.progress(at(11))

        assertEquals(listOf("post 1/3 10", "cancel"), shade.calls)
        assertEquals(500, currentTime)
    }

    @Test
    fun `a turn's end that finds it shown within the pace doesn't wait`() = runTest {
        notice.next(1, 3)
        notice.progress(at(10))
        time += 100.milliseconds
        notice.paused()

        assertEquals(listOf("post 1/3 10", "cancel"), shade.calls)
        assertEquals(0, currentTime)
    }

    @Test
    fun `a new run shows it again after a swipe in the last one`() = runTest {
        notice.next(1, 3)
        notice.progress(at(10))
        shade.shown = false
        time += 2.seconds
        notice.paused()
        shade.shown = true
        val next = factory.create()
        next.next(1, 2)
        next.progress(at(1))

        assertEquals(listOf("post 1/3 10", "cancel", "post 1/2 1"), shade.calls)
    }

    @Test
    fun `a failed post is logged, and a later report posts again`() = runTest {
        shade.failPost = true
        notice.next(1, 3)
        notice.progress(at(10))
        shade.failPost = false
        time += 2.seconds
        notice.progress(at(20))

        assertEquals(listOf("post 1/3 20"), shade.calls)
        assertEquals(listOf("Progress notification not changed"), lines)
    }

    @Test
    fun `a failed update leaves the last post, which the turn's end takes away`() = runTest {
        notice.next(1, 3)
        notice.progress(at(10))
        time += 2.seconds
        shade.failPost = true
        notice.progress(at(20))
        shade.failPost = false
        notice.paused()

        assertEquals(listOf("post 1/3 10", "cancel"), shade.calls)
        assertEquals(listOf("Progress notification not changed"), lines)
    }

    @Test
    fun `a failed update is tried again at the next report after the pace`() = runTest {
        notice.next(1, 3)
        notice.progress(at(10))
        time += 2.seconds
        shade.failPost = true
        notice.progress(at(20))
        shade.failPost = false
        time += 2.seconds
        notice.progress(at(30))

        assertEquals(listOf("post 1/3 10", "post 1/3 30"), shade.calls)
    }

    @Test
    fun `a swipe after a failed update counts`() = runTest {
        notice.next(1, 3)
        notice.progress(at(10))
        time += 2.seconds
        shade.failPost = true
        notice.progress(at(20))
        shade.failPost = false
        // The user swipes the first post away before the update is tried again.
        shade.shown = false
        time += 2.seconds
        notice.progress(at(30))
        notice.paused()

        // The old notice forgot the first post at the failure, so it posted 30 without a read.
        assertEquals(listOf("post 1/3 10", "cancel"), shade.calls)
    }

    @Test
    fun `a failed read counts as shown, and a failed removal is logged`() = runTest {
        notice.next(1, 3)
        notice.progress(at(10))
        shade.failRead = true
        time += 2.seconds
        notice.progress(at(20))
        shade.failCancel = true
        time += 2.seconds
        notice.paused()

        assertEquals(listOf("post 1/3 10", "post 1/3 20"), shade.calls)
        assertEquals(List(3) { "Progress notification not changed" }, lines)
    }

    @Test
    fun `a leftover from an ended process is taken away, and a failure is logged`() {
        val leftover = LeftoverProgress(shade, logger)
        leftover.clear()
        shade.failCancel = true
        leftover.clear()

        assertEquals(listOf("cancel"), shade.calls)
        assertEquals(listOf("Progress notification not cleared"), lines)
    }

    @Test
    fun `the notification is private, not ongoing, and names only the counts`() {
        val known = progressNotice(ProgressLook(3, 6, 45))
        val unknown = progressNotice(ProgressLook(4, 6, null))

        assertEquals(R.string.progress_notification_place_percent, known.text)
        assertEquals(listOf(3, 6, 45), known.args)
        assertEquals(45, known.bar)
        assertEquals(R.string.progress_notification_place, unknown.text)
        assertEquals(listOf(4, 6), unknown.args)
        assertEquals(null, unknown.bar)
        for (notice in listOf(known, unknown)) {
            assertEquals(Notification.VISIBILITY_PRIVATE, notice.visibility)
            assertFalse(notice.ongoing)
            assertEquals(Notification.CATEGORY_PROGRESS, notice.category)
        }
    }
}
