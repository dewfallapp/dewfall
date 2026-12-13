package io.github.dewfallapp.core.download

import io.github.dewfallapp.core.data.download.QueueState
import io.github.dewfallapp.core.data.subtitles.OldSubtitles
import io.github.dewfallapp.core.logging.LogLevel
import io.github.dewfallapp.core.logging.LogWriter
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.core.model.YouTubeError
import io.github.dewfallapp.core.model.YouTubeResult
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/** How long a test that runs in real time waits before it fails. */
private val LIMIT = 10.seconds

private val THIRD = VideoId("ccccccccccc")

/**
 * What the app's own run tells its report for the progress notification: the place of each video it
 * claims, of how many, and the end of each turn. See the downloads spec's "A notification shows the
 * progress of the app's own downloads".
 */
internal class AppRunReportTest : RunnerFixture() {
    private fun appRow(id: VideoId, published: Long) =
        queue.add(FakeRow(id, id.value + "-folder", byApp = true, published = published))

    @Test
    fun `each video's place counts the run's videos, and the turn's end is reported once`() =
        runTest {
            appRow(FIRST, published = 3)
            appRow(SECOND, published = 2)
            appRow(THIRD, published = 1)

            assertEquals(AppRunOutcome.DONE, runApp())

            assertEquals(listOf("next 1/3", "next 2/3", "next 3/3", "paused"), events)
            // The downloader's progress reaches the same report.
            assertTrue(reports.isNotEmpty())
            assertEquals(reports.last().downloadedBytes, reports.last().totalBytes)
        }

    @Test
    fun `a waiting video that leaves the inbox during the run lowers the total`() = runTest {
        appRow(FIRST, published = 3)
        appRow(SECOND, published = 2)
        appRow(THIRD, published = 1)
        queue.afterClaim = {
            if (queue.row(FIRST).state == QueueState.DOWNLOADING) queue.leftInbox += THIRD
        }

        assertEquals(AppRunOutcome.DONE, runApp())

        assertEquals(listOf("next 1/3", "next 2/2", "paused"), events)
    }

    @Test
    fun `a claimed video that leaves the queue counts as one of the run's ended videos`() =
        runTest {
            appRow(FIRST, published = 2)
            appRow(SECOND, published = 1)
            var removed = false

            // The user removes the first while it downloads.
            val outcome = runApp {
                if (!removed) {
                    removed = true
                    queue.remove(FIRST)
                }
            }

            assertEquals(AppRunOutcome.DONE, outcome)

            assertEquals(listOf("next 1/2", "next 2/2", "paused"), events)
        }

    @Test
    fun `a run with nothing to download reports one turn's end and no place`() = runTest {
        assertEquals(AppRunOutcome.DONE, runApp())

        assertEquals(listOf("paused"), events)
    }

    @Test
    fun `a turn that ends at a waiting download reports its end`() = runTest {
        val cases =
            listOf<Pair<AppRunOutcome, () -> Unit>>(
                AppRunOutcome.WAITING to
                    {
                        linkAnswers += YouTubeResult.Failure(YouTubeError.NETWORK)
                    },
                AppRunOutcome.WAITING to { queue.failNextFormats = true },
                AppRunOutcome.WAITING to { room = MAX_IMAGE_BYTES },
                AppRunOutcome.NO_ROOM to { free = 1_000 },
                AppRunOutcome.YOUTUBE to
                    {
                        linkAnswers += YouTubeResult.Failure(YouTubeError.BLOCKED)
                    },
            )
        for ((index, case) in cases.withIndex()) {
            val (outcome, setUp) = case
            queue.all().forEach { queue.remove(it.videoId) }
            events.clear()
            room = Long.MAX_VALUE
            free = Long.MAX_VALUE
            appRow(FIRST, published = 2)
            appRow(SECOND, published = 1)
            setUp()

            assertEquals(outcome, runApp(), "case $index")

            assertEquals(listOf("next 1/2", "paused"), events, "case $index")
        }
    }

    @Test
    fun `a cancel reports the turn's end`() = runTest {
        appRow(FIRST, published = 1)
        val writing = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        routed = media(1, video = holdFirstRange(writing, release))

        try {
            withContext(Dispatchers.Default) {
                withTimeout(LIMIT) {
                    val app = launch { runApp() }
                    writing.await()
                    app.cancel()
                    release.countDown()
                    app.join()
                }
            }
        } finally {
            release.countDown()
        }

        assertEquals(listOf("next 1/1", "paused"), events)
    }

    @Test
    fun `a stop while the run counts its videos puts the claimed video back`() = runTest {
        appRow(FIRST, published = 1)
        val counting = CompletableDeferred<Unit>()
        val stopped = CompletableDeferred<Unit>()
        queue.whileCounting = {
            counting.complete(Unit)
            stopped.await()
        }

        withContext(Dispatchers.Default) {
            withTimeout(LIMIT) {
                val app = launch { runApp() }
                counting.await()
                app.cancel()
                stopped.complete(Unit)
                app.join()
            }
        }

        assertEquals(QueueState.WAITING, queue.row(FIRST).state)
        assertEquals(listOf("next 1/1", "paused"), events)
    }

    @Test
    fun `a video that the run claims again after giving way keeps its place`() = runTest {
        appRow(FIRST, published = 2)
        appRow(SECOND, published = 1)
        waiting(THIRD)
        val atUsersRun = mutableListOf<String>()

        runAppGivingWay { atUsersRun += synchronized(events) { events.toList() } }

        assertEquals(listOf("next 1/2", "paused"), atUsersRun)
        assertEquals(listOf("next 1/2", "paused", "next 1/2", "next 2/2", "paused"), events)
    }

    @Test
    fun `a claimed video that the user downloads now counts as one of the run's ended videos`() =
        runTest {
            appRow(FIRST, published = 3)
            appRow(SECOND, published = 2)
            appRow(THIRD, published = 1)

            // "Download now" on the video that the run claimed and gave back.
            runAppGivingWay { queue.downloadNow(FIRST) }

            assertEquals(
                listOf("next 1/3", "paused", "next 2/3", "next 3/3", "paused"),
                events,
            )
            assertFalse(queue.row(FIRST).byApp)
        }

    @Test
    fun `a waiting video that the user downloads now lowers the total`() = runTest {
        appRow(FIRST, published = 3)
        appRow(SECOND, published = 2)
        appRow(THIRD, published = 1)

        // "Download now" on a video that the run hasn't claimed yet.
        runAppGivingWay { queue.downloadNow(THIRD) }

        assertEquals(listOf("next 1/3", "paused", "next 1/2", "next 2/2", "paused"), events)
        assertFalse(queue.row(THIRD).byApp)
    }

    @Test
    fun `each run of the overnight work gets a new progress notice`() = runTest {
        val shade = FakeProgressShade()
        val time = TestTimeSource()
        // Each read comes a pace after the last post, and finds the notification swiped away.
        shade.afterPost = { time += 2.seconds }
        shade.shown = false
        val factory =
            OvernightProgressFactory(shade, time, Logger(LogWriter { _, _, _ -> }, LogLevel.DEBUG))
        val downloads = QueueAppDownloads(queue, runner(), factory, subtitles, OldSubtitles { 0 })
        appRow(FIRST, published = 2)

        assertEquals(AppRunOutcome.DONE, downloads.run())
        appRow(SECOND, published = 1)
        assertEquals(AppRunOutcome.DONE, downloads.run())

        // The first run's notice found the swipe; the second run's posts again.
        assertEquals(
            listOf("post 1/1", "cancel", "post 1/1", "cancel"),
            shade.calls.map { it.substringBeforeLast(' ') },
        )
    }

    /**
     * Runs the app's downloads, which end DONE, while a run of the user's takes the run lock from
     * the app's first attempt as it holds its first range. [atUsersRun] runs once the user's run
     * holds the lock, while the app's run waits for it: after the user's run ends, the app's run
     * can claim again at once.
     */
    private suspend fun runAppGivingWay(atUsersRun: suspend () -> Unit) {
        val writing = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        routed = media(1, video = holdFirstRange(writing, release))
        try {
            withContext(Dispatchers.Default) {
                withTimeout(LIMIT) {
                    val app = async { runApp() }
                    writing.await()
                    runner().run(begin = atUsersRun) {}
                    release.countDown()
                    assertEquals(AppRunOutcome.DONE, app.await())
                }
            }
        } finally {
            release.countDown()
        }
    }

    /** The video's media holds its first range until [release] counts down, after [writing]. */
    private fun holdFirstRange(writing: CompletableDeferred<Unit>, release: CountDownLatch) =
        FakeMedia(video) { n, _ ->
            if (n == 1) {
                writing.complete(Unit)
                // Bounded, so a request that is never cancelled can't block forever.
                if (!release.await(LIMIT.inWholeSeconds, TimeUnit.SECONDS)) {
                    throw IOException("Never released")
                }
            }
            null
        }
}
