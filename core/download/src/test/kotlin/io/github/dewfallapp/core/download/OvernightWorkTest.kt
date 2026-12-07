package io.github.dewfallapp.core.download

import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequest
import io.github.dewfallapp.core.data.cleanup.Cleanup
import io.github.dewfallapp.core.data.subscriptions.CheckOutcome
import io.github.dewfallapp.core.data.subscriptions.UploadsChecker
import io.github.dewfallapp.core.logging.LogLevel
import io.github.dewfallapp.core.logging.LogWriter
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.CleanupRun
import io.github.dewfallapp.core.model.UploadsCheck
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest

/** A check that answers [runInBackground] with [answer], and never starts for the user. */
private class AnsweringChecker(private val answer: suspend () -> CheckOutcome) : UploadsChecker {
    override val state = MutableStateFlow(UploadsCheck())

    override fun start() = error("Not used by the overnight work")

    override suspend fun runInBackground(): CheckOutcome = answer()
}

/** When the runs start. */
private val START = Instant.parse("2026-12-07T23:00:00Z")

/**
 * Cleanup that records its calls in [events], which the other fakes can share, answers [startNight]
 * with [night], and throws [startError] or [runError] when given.
 */
private class NoCleanup(
    val events: MutableList<String> = mutableListOf(),
    private val night: CleanupRun.Overnight? = CleanupRun.Overnight(START, night = true),
    private val startError: Throwable? = null,
    private val runError: Throwable? = null,
) : Cleanup {
    var ranWith: CleanupRun.Overnight? = null

    override suspend fun startNight(runStart: Instant): CleanupRun.Overnight? {
        events += "startNight $runStart"
        startError?.let { throw it }
        return night
    }

    override suspend fun runOvernight(night: CleanupRun.Overnight?): Int {
        events += "cleanup"
        ranWith = night
        runError?.let { throw it }
        return 0
    }

    override suspend fun runRightAway() = error("Not used by the overnight work")
}

private class Lines {
    val lines = mutableListOf<String>()
    val logger = Logger(LogWriter { _, _, text -> lines += text }, LogLevel.DEBUG)
}

class OvernightWorkTest {
    @Test
    fun `the request runs every 12 hours, first after an hour, only charging and unmetered`() {
        val spec = overnightRequest().workSpec

        assertEquals(12.hours.inWholeMilliseconds, spec.intervalDuration)
        assertEquals(spec.intervalDuration, spec.flexDuration)
        assertEquals(1.hours.inWholeMilliseconds, spec.initialDelay)
        assertEquals(NetworkType.UNMETERED, spec.constraints.requiredNetworkType)
        assertTrue(spec.constraints.requiresCharging())
        assertEquals(OvernightWorker::class.java.name, spec.workerClassName)
    }

    @Test
    fun `scheduling keeps the unique overnight work`() = runTest {
        val calls = mutableListOf<Triple<String, ExistingPeriodicWorkPolicy, PeriodicWorkRequest>>()
        val schedule =
            OvernightSchedule(
                enqueue = { name, policy, request ->
                    calls += Triple(name, policy, request)
                    true
                },
                scope = backgroundScope,
                logger = Lines().logger,
            )

        schedule.schedule()
        testScheduler.runCurrent()

        val (name, policy, request) = calls.single()
        assertEquals("overnight", name)
        assertEquals(ExistingPeriodicWorkPolicy.KEEP, policy)
        assertEquals(OvernightWorker::class.java.name, request.workSpec.workerClassName)
    }

    @Test
    fun `a schedule that fails is logged`() = runTest {
        val log = Lines()
        val schedule = OvernightSchedule({ _, _, _ -> false }, backgroundScope, log.logger)

        schedule.schedule()
        testScheduler.runCurrent()

        assertEquals(listOf("Overnight work not scheduled"), log.lines)
    }

    @Test
    fun `a first run checks, queues, records the check and downloads`() = runTest {
        val log = Lines()
        val downloads = FakeAppDownloads(queued = 3)
        val ended = FakeCheckEnded()

        val result =
            overnightRun(
                AnsweringChecker { CheckOutcome.FINISHED },
                downloads,
                ended,
                NoCleanup(),
                START,
                log.logger,
            )

        assertEquals(ListenableWorker.Result.success(), result)
        assertEquals(listOf("queue", "run"), downloads.calls)
        assertEquals(1, ended.marks)
        assertEquals(
            listOf(
                "Background check started",
                "Background check ended outcome=FINISHED",
                "App downloads queued queued=3",
                "App downloads ended done=true",
            ),
            log.lines,
        )
    }

    @Test
    fun `every outcome but a stop queues, logged by its name, and every run is a success`() =
        runTest {
            for (outcome in CheckOutcome.entries - CheckOutcome.STOPPED) {
                val log = Lines()
                val downloads = FakeAppDownloads()
                val ended = FakeCheckEnded()

                val checker = AnsweringChecker { outcome }

                val result = overnightRun(checker, downloads, ended, NoCleanup(), START, log.logger)

                assertEquals(ListenableWorker.Result.success(), result, outcome.name)
                assertEquals(listOf("queue", "run"), downloads.calls, outcome.name)
                assertEquals(1, ended.marks, outcome.name)
                assertEquals(
                    listOf(
                        "Background check started",
                        "Background check ended outcome=${outcome.name}",
                        "App downloads queued queued=0",
                        "App downloads ended done=true",
                    ),
                    log.lines,
                    outcome.name,
                )
            }
        }

    @Test
    fun `a check that says it stopped while the run goes on queues nothing`() = runTest {
        val log = Lines()
        val downloads = FakeAppDownloads()
        val ended = FakeCheckEnded()

        val result =
            overnightRun(
                AnsweringChecker { CheckOutcome.STOPPED },
                downloads,
                ended,
                NoCleanup(),
                START,
                log.logger,
            )

        assertEquals(ListenableWorker.Result.success(), result)
        assertEquals(listOf("run"), downloads.calls)
        assertEquals(0, ended.marks)
        assertEquals(
            listOf(
                "Background check started",
                "Background check ended outcome=STOPPED",
                "App downloads ended done=true",
            ),
            log.lines,
        )
    }

    @Test
    fun `a run that waited for the user's check queues too`() = runTest {
        // runInBackground waits for a check the user started and returns its outcome, which the
        // background-sync spec counts as the app's own.
        val userCheck = CompletableDeferred<CheckOutcome>()
        val downloads = FakeAppDownloads()
        val ended = FakeCheckEnded()
        val checker = AnsweringChecker { userCheck.await() }

        val run = async {
            overnightRun(checker, downloads, ended, NoCleanup(), START, Lines().logger)
        }
        testScheduler.runCurrent()
        assertEquals(emptyList(), downloads.calls)
        userCheck.complete(CheckOutcome.FINISHED)

        assertEquals(ListenableWorker.Result.success(), run.await())
        assertEquals(listOf("queue", "run"), downloads.calls)
    }

    @Test
    fun `a run after this period's check goes straight to the downloads`() = runTest {
        val log = Lines()
        val downloads = FakeAppDownloads(outcome = RunOutcome.RETRY)
        val ended = FakeCheckEnded(recent = true)

        val result =
            overnightRun(
                AnsweringChecker { error("No check in this run") },
                downloads,
                ended,
                NoCleanup(),
                START,
                log.logger,
            )

        assertEquals(ListenableWorker.Result.success(), result)
        assertEquals(listOf("run"), downloads.calls)
        assertEquals(0, ended.marks)
        assertEquals(listOf("App downloads ended done=false"), log.lines)
    }

    @Test
    fun `a check that throws counts as ended, with a warning`() = runTest {
        val log = Lines()
        val downloads = FakeAppDownloads()
        val ended = FakeCheckEnded()

        val result =
            overnightRun(
                AnsweringChecker { throw IllegalStateException("broken") },
                downloads,
                ended,
                NoCleanup(),
                START,
                log.logger,
            )

        assertEquals(ListenableWorker.Result.success(), result)
        assertTrue(log.lines.any { it.startsWith("Background check failed") })
        assertEquals(listOf("queue", "run"), downloads.calls)
        assertEquals(1, ended.marks)
    }

    @Test
    fun `a queueing that throws still records the check and downloads`() = runTest {
        val log = Lines()
        val downloads = FakeAppDownloads(queueError = IllegalStateException("broken"))
        val ended = FakeCheckEnded()

        val result =
            overnightRun(
                AnsweringChecker { CheckOutcome.FINISHED },
                downloads,
                ended,
                NoCleanup(),
                START,
                log.logger,
            )

        assertEquals(ListenableWorker.Result.success(), result)
        assertTrue(log.lines.any { it.startsWith("App downloads not queued") })
        assertEquals(listOf("queue", "run"), downloads.calls)
        assertEquals(1, ended.marks)
    }

    @Test
    fun `downloads that throw are a success with a warning`() = runTest {
        val log = Lines()
        val downloads = FakeAppDownloads(runError = IllegalStateException("broken"))

        val result =
            overnightRun(
                AnsweringChecker { CheckOutcome.FINISHED },
                downloads,
                FakeCheckEnded(),
                NoCleanup(),
                START,
                log.logger,
            )

        assertEquals(ListenableWorker.Result.success(), result)
        assertTrue(log.lines.last().startsWith("App downloads failed"))
    }

    @Test
    fun `a stop during the check queues nothing, and is thrown on`() = runTest {
        val log = Lines()
        val downloads = FakeAppDownloads()
        val ended = FakeCheckEnded()

        assertFailsWith<CancellationException> {
            overnightRun(
                AnsweringChecker { throw CancellationException("stopped") },
                downloads,
                ended,
                NoCleanup(),
                START,
                log.logger,
            )
        }
        assertEquals(emptyList(), downloads.calls)
        assertEquals(0, ended.marks)
        assertEquals(listOf("Background check started", "Background check stopped"), log.lines)
    }

    @Test
    fun `a stop during the downloads is thrown on, after the check was recorded`() = runTest {
        val log = Lines()
        val downloads = FakeAppDownloads(runError = CancellationException("stopped"))
        val ended = FakeCheckEnded()

        assertFailsWith<CancellationException> {
            overnightRun(
                AnsweringChecker { CheckOutcome.FINISHED },
                downloads,
                ended,
                NoCleanup(),
                START,
                log.logger,
            )
        }
        assertEquals(1, ended.marks)
        assertEquals("App downloads stopped", log.lines.last())
    }

    @Test
    fun `the night starts first, then the check, cleanup, and the downloads`() = runTest {
        val events = mutableListOf<String>()
        val cleanup = NoCleanup(events)
        val downloads = FakeAppDownloads(events = events)

        overnightRun(
            AnsweringChecker {
                events += "check"
                CheckOutcome.FINISHED
            },
            downloads,
            FakeCheckEnded(),
            cleanup,
            START,
            Lines().logger,
        )

        assertEquals(listOf("startNight $START", "check", "queue", "cleanup", "run"), events)
        assertEquals(CleanupRun.Overnight(START, night = true), cleanup.ranWith)
    }

    @Test
    fun `the night is recorded even when the check is stopped`() = runTest {
        val cleanup = NoCleanup()

        assertFailsWith<CancellationException> {
            overnightRun(
                AnsweringChecker { throw CancellationException("stopped") },
                FakeAppDownloads(),
                FakeCheckEnded(),
                cleanup,
                START,
                Lines().logger,
            )
        }
        assertEquals(listOf("startNight $START"), cleanup.events)
    }

    @Test
    fun `a run after this period's check still cleans up before the downloads`() = runTest {
        val events = mutableListOf<String>()

        overnightRun(
            AnsweringChecker { error("Not run") },
            FakeAppDownloads(events = events),
            FakeCheckEnded(recent = true),
            NoCleanup(events),
            START,
            Lines().logger,
        )

        assertEquals(listOf("startNight $START", "cleanup", "run"), events)
    }

    @Test
    fun `a cleanup that throws is logged, and the downloads still run`() = runTest {
        val log = Lines()
        val downloads = FakeAppDownloads()

        val result =
            overnightRun(
                AnsweringChecker { CheckOutcome.FINISHED },
                downloads,
                FakeCheckEnded(recent = true),
                NoCleanup(runError = IllegalStateException("disk I/O error")),
                START,
                log.logger,
            )

        assertEquals(ListenableWorker.Result.success(), result)
        assertEquals(listOf("run"), downloads.calls)
        assertTrue(log.lines.any { it.startsWith("Cleanup failed") })
    }

    @Test
    fun `a night that can't be started cleans up nothing, and the downloads still run`() = runTest {
        val log = Lines()
        val cleanup = NoCleanup(startError = IllegalStateException("no space"))
        val downloads = FakeAppDownloads()

        overnightRun(
            AnsweringChecker { CheckOutcome.FINISHED },
            downloads,
            FakeCheckEnded(recent = true),
            cleanup,
            START,
            log.logger,
        )

        assertEquals(null, cleanup.ranWith)
        assertEquals(listOf("run"), downloads.calls)
        assertTrue(log.lines.first().startsWith("Cleanup night failed"))
    }

    @Test
    fun `a stop during cleanup is thrown on, and the downloads don't run`() = runTest {
        val downloads = FakeAppDownloads()

        assertFailsWith<CancellationException> {
            overnightRun(
                AnsweringChecker { CheckOutcome.FINISHED },
                downloads,
                FakeCheckEnded(recent = true),
                NoCleanup(runError = CancellationException("stopped")),
                START,
                Lines().logger,
            )
        }
        assertEquals(emptyList(), downloads.calls)
    }

    @Test
    fun `a check counts for 12 hours, and a time in the future counts as none`() {
        val now = 100.hours.inWholeMilliseconds

        assertTrue(isRecentCheck(now, now))
        assertTrue(isRecentCheck(now - 12.hours.inWholeMilliseconds + 1, now))
        assertFalse(isRecentCheck(now - 12.hours.inWholeMilliseconds, now))
        assertFalse(isRecentCheck(now + 1, now))
    }
}

/** The app's downloads, which record their calls and answer as told. */
private class FakeAppDownloads(
    private val queued: Int = 0,
    private val outcome: RunOutcome = RunOutcome.DONE,
    private val queueError: Throwable? = null,
    private val runError: Throwable? = null,
    /** Where the calls are also recorded, to compare their order with other fakes'. */
    private val events: MutableList<String>? = null,
) : AppDownloads {
    val calls = mutableListOf<String>()

    override suspend fun queue(): Int {
        calls += "queue"
        events?.add("queue")
        queueError?.let { throw it }
        return queued
    }

    override suspend fun run(): RunOutcome {
        calls += "run"
        events?.add("run")
        runError?.let { throw it }
        return outcome
    }
}

/** A check time in memory, which says [recent] and counts its marks. */
private class FakeCheckEnded(private val recent: Boolean = false) : CheckEnded {
    var marks = 0

    override suspend fun isRecent() = recent

    override suspend fun mark() {
        marks++
    }
}
