package io.github.dewfallapp.core.download

import androidx.work.ListenableWorker
import io.github.dewfallapp.core.data.subscriptions.CheckOutcome
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest

/** How the overnight run tries the waiting subtitle saves after its downloads. */
internal class OvernightSubtitleStepTest {
    @Test
    fun `the waiting subtitle saves are tried after the downloads, before the try is settled`() =
        runTest {
            val events = mutableListOf<String>()
            val tries = FakeTries(count = 2)
            val downloads =
                FakeAppDownloads(
                    events,
                    outcome = AppRunOutcome.WAITING,
                    onRetry = { events += "subtitles with ${tries.count} tries" },
                )
            val schedule = FakeSchedule()

            val result =
                overnightRun(
                    AnsweringChecker { CheckOutcome.FINISHED },
                    downloads,
                    FakeCheckEnded(),
                    NoCleanup(),
                    START,
                    NextTry(tries, schedule),
                    Lines().logger,
                )

            assertEquals(ListenableWorker.Result.success(), result)
            assertEquals(listOf("queue", "run", "subtitles with 2 tries"), events)
            // The step counts toward no try: the downloads' WAITING set try 3, as without it.
            assertEquals(3, tries.count)
            assertEquals(listOf(1.hours), schedule.waits)
        }

    @Test
    fun `the subtitle saves are tried after downloads that found no room, finished or threw`() =
        runTest {
            for (downloads in
                listOf(
                    FakeAppDownloads(outcome = AppRunOutcome.NO_ROOM),
                    FakeAppDownloads(outcome = AppRunOutcome.DONE),
                    FakeAppDownloads(runError = IllegalStateException("broken")),
                )) {
                overnightRun(
                    AnsweringChecker { CheckOutcome.FINISHED },
                    downloads,
                    FakeCheckEnded(),
                    NoCleanup(),
                    START,
                    nextTry(),
                    Lines().logger,
                )

                assertEquals(1, downloads.retries)
            }
        }

    @Test
    fun `after a YouTube block the subtitle saves aren't tried`() = runTest {
        val downloads = FakeAppDownloads(outcome = AppRunOutcome.YOUTUBE)

        overnightRun(
            AnsweringChecker { CheckOutcome.FINISHED },
            downloads,
            FakeCheckEnded(),
            NoCleanup(),
            START,
            nextTry(),
            Lines().logger,
        )

        assertEquals(0, downloads.retries)
    }

    @Test
    fun `the step gets the count of failed saves from the run's start`() = runTest {
        val tries = FakeTries()
        val schedule = FakeSchedule()
        lateinit var downloads: FakeAppDownloads
        downloads =
            FakeAppDownloads(
                outcome = AppRunOutcome.WAITING,
                onRun = { downloads.failures++ },
                failures = 3,
            )

        overnightRun(
            AnsweringChecker {
                // A save after a watch mark can fail during the check too.
                downloads.failures++
                CheckOutcome.FINISHED
            },
            downloads,
            FakeCheckEnded(),
            NoCleanup(),
            START,
            NextTry(tries, schedule),
            Lines().logger,
        )

        assertEquals(5, downloads.failures)
        assertEquals(listOf(3), downloads.retriedWith)
        // The failed saves count toward no try: the downloads' WAITING set it.
        assertEquals(listOf(15.minutes), schedule.waits)
    }

    @Test
    fun `a run that the watch relaunched doesn't try the subtitle saves`() = runTest {
        val downloads = FakeAppDownloads()
        val end = RunEnd().apply { relaunch { true } }

        overnightRun(
            AnsweringChecker { CheckOutcome.FINISHED },
            downloads,
            FakeCheckEnded(),
            NoCleanup(),
            START,
            nextTry(),
            Lines().logger,
            end,
        )

        assertEquals(0, downloads.retries)
    }

    @Test
    fun `a subtitle step that fails is logged, and the run ends as its downloads decided`() =
        runTest {
            val log = Lines()
            val tries = FakeTries()
            val schedule = FakeSchedule()
            val downloads =
                FakeAppDownloads(
                    outcome = AppRunOutcome.WAITING,
                    onRetry = { throw IllegalStateException("broken") },
                )

            val result =
                overnightRun(
                    AnsweringChecker { CheckOutcome.FINISHED },
                    downloads,
                    FakeCheckEnded(),
                    NoCleanup(),
                    START,
                    NextTry(tries, schedule),
                    log.logger,
                )

            assertEquals(ListenableWorker.Result.success(), result)
            assertTrue(log.lines.any { it.startsWith("Subtitle saves failed") })
            assertEquals(listOf(15.minutes), schedule.waits)
            assertEquals(1, tries.count)
        }

    @Test
    fun `a stop during the subtitle step asks for no try, and is thrown on`() = runTest {
        val log = Lines()
        val tries = FakeTries(count = 2)
        val schedule = FakeSchedule()
        val downloads =
            FakeAppDownloads(
                outcome = AppRunOutcome.WAITING,
                onRetry = { throw CancellationException("stopped") },
            )

        assertFailsWith<CancellationException> {
            overnightRun(
                AnsweringChecker { CheckOutcome.FINISHED },
                downloads,
                FakeCheckEnded(),
                NoCleanup(),
                START,
                NextTry(tries, schedule),
                log.logger,
            )
        }
        assertEquals(emptyList(), schedule.waits)
        assertEquals(0, tries.writes)
        assertEquals("Subtitle saves stopped", log.lines.last())
    }
}
