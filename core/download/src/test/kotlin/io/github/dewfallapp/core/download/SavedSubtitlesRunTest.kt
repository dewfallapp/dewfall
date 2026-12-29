package io.github.dewfallapp.core.download

import io.github.dewfallapp.core.data.download.QueueState
import io.github.dewfallapp.core.data.subscriptions.CheckOutcome
import io.github.dewfallapp.core.data.subtitles.OldSubtitles
import io.github.dewfallapp.core.model.YouTubeError
import io.github.dewfallapp.core.model.YouTubeResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout

/** How a run asks for a video's subtitles once its download finishes. */
internal class SavedSubtitlesRunTest : RunnerFixture() {
    @Test
    fun `a finished download asks for its subtitles once it is done`() = runTest {
        waiting(FIRST)

        assertEquals(RunOutcome.DONE, run())

        assertEquals(listOf("${FIRST.value} DOWNLOADED"), recordCalls)
        assertEquals(listOf("${FIRST.value} DOWNLOADED"), subtitleCalls)
    }

    @Test
    fun `a stop as the download finishes still records its save`() = runTest {
        waiting(FIRST)
        lateinit var run: Job
        queue.beforeFinish = { run.cancel() }

        run = launch { runner().run {} }
        run.join()

        // The record runs in the same non-cancellable block as the finish, so the overnight work
        // tries the save.
        assertEquals(QueueState.DOWNLOADED, queue.row(FIRST).state)
        assertEquals(listOf("${FIRST.value} DOWNLOADED"), recordCalls)
    }

    @Test
    fun `a download paused before its finish asks for no save`() = runTest {
        waiting(FIRST)
        queue.beforeFinish = { queue.pause(FIRST) }

        run()

        assertEquals(QueueState.PAUSED, queue.row(FIRST).state)
        assertEquals(emptyList(), recordCalls)
        assertEquals(emptyList(), subtitleCalls)
    }

    @Test
    fun `a download that fails asks for no subtitles`() = runTest {
        linkAnswers += YouTubeResult.Failure(YouTubeError.PRIVATE)
        waiting(FIRST)

        run()

        assertEquals(emptyList(), subtitleCalls)
    }

    @Test
    fun `a save that throws leaves the download finished, and the run goes on`() = runTest {
        onSave = { error("Not saved") }
        waiting(FIRST)
        waiting(SECOND, folder = "second")

        assertEquals(RunOutcome.DONE, run())

        assertEquals(QueueState.DOWNLOADED, queue.row(FIRST).state)
        assertEquals(QueueState.DOWNLOADED, queue.row(SECOND).state)
        assertEquals(2, subtitleCalls.size)
        assertTrue(lines.any { "Subtitle save failed" in it })
    }

    @Test
    fun `a stop during the save leaves the download finished`() = runTest {
        val saving = CompletableDeferred<Unit>()
        onSave = {
            saving.complete(Unit)
            awaitCancellation()
        }
        waiting(FIRST)

        // Real time, so a save that is never cancelled fails the test instead of hanging.
        withContext(Dispatchers.Default) {
            withTimeout(10.seconds) {
                val run = launch { runner().run {} }
                saving.await()
                run.cancel()
                run.join()
            }
        }

        assertEquals(QueueState.DOWNLOADED, queue.row(FIRST).state)
    }

    @Test
    fun `removing the download during the save stops the save`() = runTest {
        val saving = CompletableDeferred<Unit>()
        val stopped = CompletableDeferred<Unit>()
        onSave = {
            saving.complete(Unit)
            try {
                awaitCancellation()
            } finally {
                stopped.complete(Unit)
            }
        }
        waiting(FIRST)

        withContext(Dispatchers.Default) {
            withTimeout(10.seconds) {
                val run = launch { runner().run {} }
                saving.await()
                queue.remove(FIRST)
                stopped.await()
                run.join()
            }
        }

        assertTrue(queue.all().none { it.videoId == FIRST })
    }

    @Test
    fun `the app's own run saves each download's subtitles before its next claim`() = runTest {
        onSave = { events += "save" }
        waiting(FIRST, byApp = true)
        waiting(SECOND, folder = "second", byApp = true)

        assertEquals(AppRunOutcome.DONE, runApp())

        // "paused" ends the turn.
        assertEquals(listOf("next 1/2", "save", "next 2/2", "save", "paused"), events)
    }

    @Test
    fun `an overnight run whose download's save was blocked ends done and tries no waiting save`() =
        runTest {
            onSave = { saveFailures++ }
            waiting(FIRST, byApp = true)
            val log = Lines()

            overnight(log)

            assertEquals(QueueState.DOWNLOADED, queue.row(FIRST).state)
            assertTrue("App downloads ended outcome=DONE" in log.lines)
            assertEquals(0, savesRetried)

            // The next run starts after the failure, so it tries them.
            overnight(log)
            assertEquals(1, savesRetried)
        }

    /** One overnight run over the real queue's runner and the fixture's saves. */
    private suspend fun overnight(log: Lines) {
        val progress = OvernightProgressFactory(FakeProgressShade(), TestTimeSource(), log.logger)
        overnightRun(
            AnsweringChecker { CheckOutcome.FINISHED },
            QueueAppDownloads(queue, runner(), progress, subtitles, OldSubtitles { 0 }),
            FakeCheckEnded(recent = true),
            NoCleanup(),
            START,
            nextTry(),
            log.logger,
        )
    }
}
