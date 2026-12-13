package io.github.dewfallapp.core.download

import androidx.work.ListenableWorker
import io.github.dewfallapp.core.data.subscriptions.CheckOutcome
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest

/** How the overnight run deletes old subtitles right after its cleanup. */
internal class OvernightOldSubtitlesTest {
    @Test
    fun `old subtitles are deleted after cleanup and before the downloads, for the run's start`() =
        runTest {
            val cleanup = NoCleanup()
            val downloads =
                FakeAppDownloads(
                    cleanup.events,
                    onDeleteOld = { cleanup.events += "delete old $it" },
                )

            val result =
                overnightRun(
                    AnsweringChecker { CheckOutcome.FINISHED },
                    downloads,
                    FakeCheckEnded(),
                    cleanup,
                    START,
                    nextTry(),
                    Lines().logger,
                )

            assertEquals(ListenableWorker.Result.success(), result)
            assertEquals(
                listOf("startNight $START", "queue", "cleanup", "delete old $START", "run"),
                cleanup.events,
            )
        }

    @Test
    fun `the step runs when the check failed and when YouTube blocked the downloads`() = runTest {
        val failedCheck = FakeAppDownloads()
        overnightRun(
            AnsweringChecker { CheckOutcome.CANT_REACH_YOUTUBE },
            failedCheck,
            FakeCheckEnded(),
            NoCleanup(),
            START,
            nextTry(),
            Lines().logger,
        )
        val blocked = FakeAppDownloads(outcome = AppRunOutcome.YOUTUBE)
        overnightRun(
            AnsweringChecker { CheckOutcome.FINISHED },
            blocked,
            FakeCheckEnded(),
            NoCleanup(),
            START,
            nextTry(),
            Lines().logger,
        )

        assertEquals(listOf(START), failedCheck.deletes)
        assertEquals(listOf(START), blocked.deletes)
        // YouTube's block still skips the subtitle saves' requests.
        assertEquals(0, blocked.retries)
    }

    @Test
    fun `the step runs when cleanup failed`() = runTest {
        val downloads = FakeAppDownloads()

        overnightRun(
            AnsweringChecker { CheckOutcome.FINISHED },
            downloads,
            FakeCheckEnded(),
            NoCleanup(runError = IllegalStateException("broken")),
            START,
            nextTry(),
            Lines().logger,
        )

        assertEquals(listOf(START), downloads.deletes)
        assertEquals(listOf("queue", "run"), downloads.calls)
    }

    @Test
    fun `a failed step changes neither the downloads nor the next try`() = runTest {
        val withStep = FakeTries(count = 2)
        val withStepSchedule = FakeSchedule()
        val log = Lines()
        val failing =
            FakeAppDownloads(
                outcome = AppRunOutcome.WAITING,
                onDeleteOld = { throw IllegalStateException("closed") },
            )
        overnightRun(
            AnsweringChecker { CheckOutcome.FINISHED },
            failing,
            FakeCheckEnded(),
            NoCleanup(),
            START,
            NextTry(withStep, withStepSchedule),
            log.logger,
        )
        val without = FakeTries(count = 2)
        val withoutSchedule = FakeSchedule()
        overnightRun(
            AnsweringChecker { CheckOutcome.FINISHED },
            FakeAppDownloads(outcome = AppRunOutcome.WAITING),
            FakeCheckEnded(),
            NoCleanup(),
            START,
            NextTry(without, withoutSchedule),
            Lines().logger,
        )

        assertEquals(listOf("queue", "run"), failing.calls)
        assertEquals(1, failing.retries)
        assertEquals(without.count, withStep.count)
        assertEquals(withoutSchedule.waits, withStepSchedule.waits)
        assertTrue(log.lines.any { it.startsWith("Old subtitles not deleted") })
    }

    @Test
    fun `a stop during the step is thrown on and runs no downloads`() = runTest {
        val tries = FakeTries(count = 2)
        val schedule = FakeSchedule()
        val downloads = FakeAppDownloads(onDeleteOld = { throw CancellationException("stopped") })

        assertFailsWith<CancellationException> {
            overnightRun(
                AnsweringChecker { CheckOutcome.FINISHED },
                downloads,
                FakeCheckEnded(),
                NoCleanup(),
                START,
                NextTry(tries, schedule),
                Lines().logger,
            )
        }

        assertEquals(listOf("queue"), downloads.calls)
        // A stop asks for no try.
        assertEquals(2, tries.count)
        assertEquals(emptyList(), schedule.waits)
    }

    @Test
    fun `the log says how many videos' subtitles went, and nothing when none did`() = runTest {
        val some = Lines()
        overnightRun(
            AnsweringChecker { CheckOutcome.FINISHED },
            FakeAppDownloads(deleted = 12),
            FakeCheckEnded(),
            NoCleanup(),
            START,
            nextTry(),
            some.logger,
        )
        val none = Lines()
        overnightRun(
            AnsweringChecker { CheckOutcome.FINISHED },
            FakeAppDownloads(deleted = 0),
            FakeCheckEnded(),
            NoCleanup(),
            START,
            nextTry(),
            none.logger,
        )

        assertEquals(
            listOf("Old subtitles deleted videos=12"),
            some.lines.filter { it.startsWith("Old subtitles") },
        )
        assertEquals(emptyList(), none.lines.filter { it.startsWith("Old subtitles") })
    }
}
