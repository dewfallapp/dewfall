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
import java.util.UUID
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest

/** A check that answers [runInBackground] with [answer], and never starts for the user. */
internal class AnsweringChecker(private val answer: suspend () -> CheckOutcome) : UploadsChecker {
    override val state = MutableStateFlow(UploadsCheck())

    override fun start() = error("Not used by the overnight work")

    override suspend fun runInBackground(): CheckOutcome = answer()
}

internal class Lines {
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
    fun `a try's request keeps the period and constraints, and sets the next run`() {
        val at = 1_000_000_000L
        val spec = tryRequest(at).workSpec

        assertEquals(12.hours.inWholeMilliseconds, spec.intervalDuration)
        assertEquals(NetworkType.UNMETERED, spec.constraints.requiredNetworkType)
        assertTrue(spec.constraints.requiresCharging())
        assertEquals(at, spec.nextScheduleTimeOverride)
        assertEquals(OvernightWorker::class.java.name, spec.workerClassName)
        assertEquals(Long.MAX_VALUE, overnightRequest().workSpec.nextScheduleTimeOverride)
    }

    @Test
    fun `after the first period, a try runs 15 minutes or more after the period began`() {
        // WorkRequest.workSpec and WorkSpec are WorkManager's restricted API, so an update of
        // WorkManager may break this test. It reads how WorkManager places the try, which the
        // background-sync spec's waits rest on.
        val periodStart = 1_000_000_000L
        val fifteen = tryRequest(periodStart + 15.minutes.inWholeMilliseconds).workSpec
        val five = tryRequest(periodStart + 5.minutes.inWholeMilliseconds).workSpec

        val later = fifteen.copy(periodCount = 1, lastEnqueueTime = periodStart)
        val sooner = five.copy(periodCount = 1, lastEnqueueTime = periodStart)

        assertEquals(periodStart + 15.minutes.inWholeMilliseconds, later.calculateNextRunTime())
        assertEquals(periodStart + 15.minutes.inWholeMilliseconds, sooner.calculateNextRunTime())
        // The override wins over WorkManager's backoff after stops.
        val stopped = later.copy(runAttemptCount = 9)
        assertEquals(periodStart + 15.minutes.inWholeMilliseconds, stopped.calculateNextRunTime())
    }

    @Test
    fun `the waits are 15 minutes, then doubled up to 4 hours`() {
        assertEquals(
            listOf(15.minutes, 30.minutes, 1.hours, 2.hours, 4.hours),
            (1..OVERNIGHT_TRIES).map(::tryWait),
        )
    }

    @Test
    fun `a first run checks, queues, records the check and downloads`() = runTest {
        val log = Lines()
        val downloads = FakeAppDownloads(queued = 3)
        val ended = FakeCheckEnded()
        val tries = FakeTries(count = 2)

        val result =
            overnightRun(
                AnsweringChecker { CheckOutcome.FINISHED },
                downloads,
                ended,
                NoCleanup(),
                START,
                NextTry(tries, FakeSchedule()),
                log.logger,
            )

        assertEquals(ListenableWorker.Result.success(), result)
        assertEquals(listOf("queue", "run"), downloads.calls)
        assertEquals(1, ended.marks)
        // Nothing to try again starts the count again.
        assertEquals(0, tries.count)
        assertEquals(
            listOf(
                "Background check started",
                "Background check ended outcome=FINISHED",
                "App downloads queued queued=3",
                "App downloads ended outcome=DONE",
            ),
            log.lines,
        )
    }

    @Test
    fun `a relaunch during the downloads settles no try`() = runTest {
        val log = Lines()
        val tries = FakeTries(count = 2)
        val schedule = FakeSchedule()
        val downloads =
            FakeAppDownloads(outcome = AppRunOutcome.WAITING, onRun = { awaitCancellation() })
        val watch = OvernightJobWatch({ false }, schedule, log.logger)

        val result =
            runWatched(UUID.randomUUID(), watch) {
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

        assertEquals(ListenableWorker.Result.success(), result)
        // Only the relaunch's wait: the downloads' WAITING never reached NextTry.
        assertEquals(listOf(RELAUNCH_WAIT), schedule.waits)
        assertEquals(2, tries.count)
        assertEquals(0, tries.writes)
        assertEquals("App downloads stopped", log.lines.last())
    }

    @Test
    fun `a run that ends after its relaunch was set settles no try`() = runTest {
        val log = Lines()
        val tries = FakeTries(count = 2)
        val schedule = FakeSchedule()
        val end = RunEnd().apply { relaunch { true } }

        val result =
            overnightRun(
                AnsweringChecker { CheckOutcome.FINISHED },
                FakeAppDownloads(outcome = AppRunOutcome.WAITING),
                FakeCheckEnded(),
                NoCleanup(),
                START,
                NextTry(tries, schedule),
                log.logger,
                end,
            )

        assertEquals(ListenableWorker.Result.success(), result)
        // The downloads' WAITING would ask for a try, but the relaunch already set the next run.
        assertEquals(emptyList(), schedule.waits)
        assertEquals(2, tries.count)
        assertEquals(0, tries.writes)
        assertEquals("App downloads ended outcome=WAITING", log.lines.last())
    }

    @Test
    fun `a failed check queues, isn't recorded, and asks for a try`() = runTest {
        val failures = CheckOutcome.entries - CheckOutcome.FINISHED - CheckOutcome.STOPPED
        for (outcome in failures) {
            val log = Lines()
            val downloads = FakeAppDownloads()
            val ended = FakeCheckEnded()
            val schedule = FakeSchedule()

            val result =
                overnightRun(
                    AnsweringChecker { outcome },
                    downloads,
                    ended,
                    NoCleanup(),
                    START,
                    NextTry(FakeTries(), schedule),
                    log.logger,
                )

            assertEquals(ListenableWorker.Result.success(), result, outcome.name)
            assertEquals(listOf("queue", "run"), downloads.calls, outcome.name)
            assertEquals(0, ended.marks, outcome.name)
            assertEquals(listOf(15.minutes), schedule.waits, outcome.name)
            assertEquals(
                listOf(
                    "Background check started",
                    "Background check ended outcome=${outcome.name}",
                    "App downloads queued queued=0",
                    "App downloads ended outcome=DONE",
                    "Overnight try set try=1 minutes=15",
                ),
                log.lines,
                outcome.name,
            )
        }
    }

    @Test
    fun `a try after a failed check checks again`() = runTest {
        val ended = FakeCheckEnded(remembers = true)
        var checks = 0
        val checker = AnsweringChecker {
            checks++
            if (checks == 1) CheckOutcome.YOUTUBE_NOT_LOADING else CheckOutcome.FINISHED
        }
        val nextTry = nextTry()

        // The failed check, the try that checks again and finishes, and a run in the same period.
        repeat(3) {
            overnightRun(
                checker,
                FakeAppDownloads(),
                ended,
                NoCleanup(),
                START,
                nextTry,
                Lines().logger,
            )
        }

        assertEquals(2, checks)
        assertEquals(1, ended.marks)
    }

    @Test
    fun `each try waits twice as long, and the sixth asks for none`() = runTest {
        val tries = FakeTries()
        val schedule = FakeSchedule()
        val log = Lines()
        val nextTry = NextTry(tries, schedule)

        repeat(OVERNIGHT_TRIES + 1) {
            overnightRun(
                AnsweringChecker { CheckOutcome.CANT_REACH_YOUTUBE },
                FakeAppDownloads(),
                FakeCheckEnded(),
                NoCleanup(),
                START,
                nextTry,
                log.logger,
            )
        }

        assertEquals(
            listOf(15.minutes, 30.minutes, 1.hours, 2.hours, 4.hours),
            schedule.waits,
        )
        assertEquals(0, tries.count)
        assertEquals(
            listOf(
                "Overnight try set try=1 minutes=15",
                "Overnight try set try=2 minutes=30",
                "Overnight try set try=3 minutes=60",
                "Overnight try set try=4 minutes=120",
                "Overnight try set try=5 minutes=240",
                "Overnight tries used up",
            ),
            log.lines.filter { it.startsWith("Overnight") },
        )
    }

    @Test
    fun `a download that waits or downloads that throw ask for a try`() = runTest {
        for (downloads in
            listOf(
                FakeAppDownloads(outcome = AppRunOutcome.WAITING),
                FakeAppDownloads(runError = IllegalStateException("broken")),
            )) {
            val schedule = FakeSchedule()
            val tries = FakeTries(count = 1)

            overnightRun(
                AnsweringChecker { error("No check in this run") },
                downloads,
                FakeCheckEnded(recent = true),
                NoCleanup(),
                START,
                NextTry(tries, schedule),
                Lines().logger,
            )

            assertEquals(listOf(30.minutes), schedule.waits)
            assertEquals(2, tries.count)
        }
    }

    @Test
    fun `no room or a YouTube block ends the night, even after a failed check`() = runTest {
        for (outcome in listOf(AppRunOutcome.NO_ROOM, AppRunOutcome.YOUTUBE)) {
            val schedule = FakeSchedule()
            val tries = FakeTries(count = 3)
            val log = Lines()

            overnightRun(
                AnsweringChecker { CheckOutcome.YOUTUBE_NOT_LOADING },
                FakeAppDownloads(outcome = outcome),
                FakeCheckEnded(),
                NoCleanup(),
                START,
                NextTry(tries, schedule),
                log.logger,
            )

            assertEquals(emptyList(), schedule.waits, outcome.name)
            assertEquals(0, tries.count, outcome.name)
            assertEquals("App downloads ended outcome=${outcome.name}", log.lines.last())
        }
    }

    @Test
    fun `a check that says it stopped while the run goes on queues nothing, and asks for no try`() =
        runTest {
            val log = Lines()
            val downloads = FakeAppDownloads()
            val ended = FakeCheckEnded()
            val tries = FakeTries(count = 2)
            val schedule = FakeSchedule()

            val result =
                overnightRun(
                    AnsweringChecker { CheckOutcome.STOPPED },
                    downloads,
                    ended,
                    NoCleanup(),
                    START,
                    NextTry(tries, schedule),
                    log.logger,
                )

            assertEquals(ListenableWorker.Result.success(), result)
            assertEquals(listOf("run"), downloads.calls)
            assertEquals(0, ended.marks)
            assertEquals(emptyList(), schedule.waits)
            // Its downloads were done, so the count starts again.
            assertEquals(0, tries.count)
            assertEquals(
                listOf(
                    "Background check started",
                    "Background check ended outcome=STOPPED",
                    "App downloads ended outcome=DONE",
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
            overnightRun(checker, downloads, ended, NoCleanup(), START, nextTry(), Lines().logger)
        }
        testScheduler.runCurrent()
        assertEquals(emptyList(), downloads.calls)
        userCheck.complete(CheckOutcome.FINISHED)

        assertEquals(ListenableWorker.Result.success(), run.await())
        assertEquals(listOf("queue", "run"), downloads.calls)
        assertEquals(1, ended.marks)
    }

    @Test
    fun `a run after this period's check goes straight to the downloads`() = runTest {
        val log = Lines()
        val downloads = FakeAppDownloads(outcome = AppRunOutcome.WAITING)
        val ended = FakeCheckEnded(recent = true)

        val result =
            overnightRun(
                AnsweringChecker { error("No check in this run") },
                downloads,
                ended,
                NoCleanup(),
                START,
                nextTry(),
                log.logger,
            )

        assertEquals(ListenableWorker.Result.success(), result)
        assertEquals(listOf("run"), downloads.calls)
        assertEquals(0, ended.marks)
        assertEquals(
            listOf("App downloads ended outcome=WAITING", "Overnight try set try=1 minutes=15"),
            log.lines,
        )
    }

    @Test
    fun `a check that throws queues, isn't recorded, and asks for a try`() = runTest {
        val log = Lines()
        val downloads = FakeAppDownloads()
        val ended = FakeCheckEnded()
        val schedule = FakeSchedule()

        val result =
            overnightRun(
                AnsweringChecker { throw IllegalStateException("broken") },
                downloads,
                ended,
                NoCleanup(),
                START,
                NextTry(FakeTries(), schedule),
                log.logger,
            )

        assertEquals(ListenableWorker.Result.success(), result)
        assertTrue(log.lines.any { it.startsWith("Background check failed") })
        assertEquals(listOf("queue", "run"), downloads.calls)
        assertEquals(0, ended.marks)
        assertEquals(listOf(15.minutes), schedule.waits)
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
                nextTry(),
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
                nextTry(),
                log.logger,
            )

        assertEquals(ListenableWorker.Result.success(), result)
        assertTrue(log.lines.any { it.startsWith("App downloads failed") })
    }

    @Test
    fun `a stop during the check queues nothing, asks for no try, and is thrown on`() = runTest {
        val log = Lines()
        val downloads = FakeAppDownloads()
        val ended = FakeCheckEnded()
        val tries = FakeTries(count = 2)
        val schedule = FakeSchedule()

        assertFailsWith<CancellationException> {
            overnightRun(
                AnsweringChecker { throw CancellationException("stopped") },
                downloads,
                ended,
                NoCleanup(),
                START,
                NextTry(tries, schedule),
                log.logger,
            )
        }
        assertEquals(emptyList(), downloads.calls)
        assertEquals(0, ended.marks)
        assertEquals(emptyList(), schedule.waits)
        assertEquals(2, tries.count)
        assertEquals(0, tries.writes)
        assertEquals(listOf("Background check started", "Background check stopped"), log.lines)
    }

    @Test
    fun `a stop during the downloads asks for no try, and is thrown on`() = runTest {
        val log = Lines()
        val downloads = FakeAppDownloads(runError = CancellationException("stopped"))
        val ended = FakeCheckEnded()
        val tries = FakeTries(count = 2)
        val schedule = FakeSchedule()

        assertFailsWith<CancellationException> {
            overnightRun(
                AnsweringChecker { CheckOutcome.CANT_REACH_YOUTUBE },
                downloads,
                ended,
                NoCleanup(),
                START,
                NextTry(tries, schedule),
                log.logger,
            )
        }
        assertEquals(0, ended.marks)
        assertEquals(emptyList(), schedule.waits)
        assertEquals(0, tries.writes)
        assertEquals("App downloads stopped", log.lines.last())
    }

    @Test
    fun `a stop after the downloads ended asks for no try, and is thrown on`() = runTest {
        val tries = FakeTries(count = 2)
        val schedule = FakeSchedule()
        val downloads =
            FakeAppDownloads(
                outcome = AppRunOutcome.WAITING,
                onRun = { currentCoroutineContext().cancel() },
            )

        val run = async {
            overnightRun(
                AnsweringChecker { CheckOutcome.CANT_REACH_YOUTUBE },
                downloads,
                FakeCheckEnded(),
                NoCleanup(),
                START,
                NextTry(tries, schedule),
                Lines().logger,
            )
        }

        assertFailsWith<CancellationException> { run.await() }
        assertEquals(emptyList(), schedule.waits)
        assertEquals(0, tries.writes)
        assertEquals(0, downloads.retries)
    }

    @Test
    fun `a try whose UPDATE throws isn't set, and the count starts again`() = runTest {
        val log = Lines()
        val tries = FakeTries(count = 1)
        val schedule = TrySchedule { throw SecurityException("refused") }

        val result =
            overnightRun(
                AnsweringChecker { CheckOutcome.CANT_REACH_YOUTUBE },
                FakeAppDownloads(),
                FakeCheckEnded(),
                NoCleanup(),
                START,
                NextTry(tries, schedule),
                log.logger,
            )

        assertEquals(ListenableWorker.Result.success(), result)
        assertEquals(0, tries.count)
        assertTrue(log.lines.last().startsWith("Overnight try not set"))
    }

    @Test
    fun `a count that throws is logged, and the run is still a success`() = runTest {
        val log = Lines()
        val tries =
            object : OvernightTries {
                override suspend fun read(): Int = throw SecurityException("refused")

                override suspend fun write(count: Int): Boolean = throw SecurityException("refused")
            }

        val result =
            overnightRun(
                AnsweringChecker { CheckOutcome.CANT_REACH_YOUTUBE },
                FakeAppDownloads(),
                FakeCheckEnded(),
                NoCleanup(),
                START,
                NextTry(tries, FakeSchedule()),
                log.logger,
            )

        assertEquals(ListenableWorker.Result.success(), result)
        assertTrue(log.lines.last().startsWith("Overnight try failed"))
    }

    @Test
    fun `WorkManager's try updates the overnight work with the try's time`() = runTest {
        val now = 1_000_000_000L
        val calls = mutableListOf<Triple<String, ExistingPeriodicWorkPolicy, PeriodicWorkRequest>>()
        val clock =
            object : Clock {
                override fun now() = Instant.fromEpochMilliseconds(now)
            }
        val schedule =
            WorkManagerTrySchedule(
                enqueue = { name, policy, request ->
                    calls += Triple(name, policy, request)
                    true
                },
                clock = clock,
            )

        assertTrue(schedule.set(15.minutes))

        val (name, policy, request) = calls.single()
        assertEquals("overnight", name)
        assertEquals(ExistingPeriodicWorkPolicy.UPDATE, policy)
        assertEquals(
            now + 15.minutes.inWholeMilliseconds,
            request.workSpec.nextScheduleTimeOverride,
        )
        assertEquals(12.hours.inWholeMilliseconds, request.workSpec.intervalDuration)
    }

    @Test
    fun `a count that can't be read counts as the limit`() = runTest {
        val log = Lines()
        val tries = FakeTries(readFails = true)
        val schedule = FakeSchedule()

        NextTry(tries, schedule).settle(CheckStep.FAILED, AppRunOutcome.DONE, log.logger)

        assertEquals(emptyList(), schedule.waits)
        assertEquals(0, tries.count)
        assertEquals(listOf("Overnight tries not read", "Overnight tries used up"), log.lines)
    }

    @Test
    fun `a count that can't be written sets no try`() = runTest {
        val log = Lines()
        val tries = FakeTries(writeFails = true)
        val schedule = FakeSchedule()

        NextTry(tries, schedule).settle(CheckStep.FAILED, AppRunOutcome.DONE, log.logger)

        assertEquals(emptyList(), schedule.waits)
        assertEquals(listOf("Overnight tries not written"), log.lines)
    }

    @Test
    fun `a try WorkManager doesn't set is logged, and the count starts again`() = runTest {
        val log = Lines()
        val tries = FakeTries(count = 1)
        val schedule = FakeSchedule(sets = false)

        NextTry(tries, schedule).settle(CheckStep.SKIPPED, AppRunOutcome.WAITING, log.logger)

        assertEquals(listOf(30.minutes), schedule.waits)
        assertEquals(0, tries.count)
        assertEquals(listOf("Overnight try not set"), log.lines)
    }

    @Test
    fun `the log lines name no video or channel`() = runTest {
        val log = Lines()
        overnightRun(
            AnsweringChecker { CheckOutcome.CANT_REACH_YOUTUBE },
            FakeAppDownloads(outcome = AppRunOutcome.WAITING),
            FakeCheckEnded(),
            NoCleanup(),
            START,
            nextTry(),
            log.logger,
        )

        // Every line is constant text with counts and states only.
        for (line in log.lines) {
            assertTrue(line.matches(Regex("[A-Za-z' ]+( [a-z]+=[A-Z_0-9]+)*")), line)
        }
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

/** The overnight work's cleanup step (#64), and how it meets the tries. */
class OvernightCleanupTest {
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
            nextTry(),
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
                nextTry(),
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
            nextTry(),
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
                nextTry(),
                log.logger,
            )

        assertEquals(ListenableWorker.Result.success(), result)
        assertEquals(listOf("run"), downloads.calls)
        assertTrue(log.lines.any { it.startsWith("Cleanup failed") })
    }

    @Test
    fun `a cleanup that throws doesn't change the run's try`() = runTest {
        val log = Lines()
        val schedule = FakeSchedule()

        overnightRun(
            AnsweringChecker { CheckOutcome.FINISHED },
            FakeAppDownloads(outcome = AppRunOutcome.WAITING),
            FakeCheckEnded(recent = true),
            NoCleanup(runError = IllegalStateException("disk I/O error")),
            START,
            NextTry(FakeTries(), schedule),
            log.logger,
        )

        assertEquals(listOf(15.minutes), schedule.waits)
        assertEquals(1, log.lines.count { it.startsWith("Overnight try set") })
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
            nextTry(),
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
                nextTry(),
                Lines().logger,
            )
        }
        assertEquals(emptyList(), downloads.calls)
    }
}

/** When the runs start. */
internal val START = Instant.parse("2026-12-07T23:00:00Z")

/**
 * Cleanup that records its calls in [events], which the other fakes can share, answers [startNight]
 * with [night], and throws [startError] or [runError] when given.
 */
internal class NoCleanup(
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

/** The app's downloads, which record their calls and answer as told. */
internal class FakeAppDownloads(
    /** Where the calls are also recorded, to compare their order with other fakes'. */
    private val events: MutableList<String>? = null,
    private val queued: Int = 0,
    private val outcome: AppRunOutcome = AppRunOutcome.DONE,
    private val queueError: Throwable? = null,
    private val runError: Throwable? = null,
    private val onRun: suspend () -> Unit = {},
    private val onRetry: suspend () -> Unit = {},
    private val deleted: Int = 0,
    private val onDeleteOld: suspend (Instant) -> Unit = {},
    var failures: Int = 0,
) : AppDownloads {
    val calls = mutableListOf<String>()

    /** How often the waiting subtitle saves were tried, apart from [calls]. */
    var retries = 0

    override suspend fun queue(): Int {
        calls += "queue"
        events?.add("queue")
        queueError?.let { throw it }
        return queued
    }

    override suspend fun run(): AppRunOutcome {
        calls += "run"
        events?.add("run")
        onRun()
        runError?.let { throw it }
        return outcome
    }

    /** The count of failed subtitle saves that each try of the waiting ones got. */
    val retriedWith = mutableListOf<Int>()

    override fun subtitleFailures(): Int = failures

    override suspend fun retrySubtitles(failuresAtStart: Int) {
        retries++
        retriedWith += failuresAtStart
        onRetry()
    }

    /** The run starts that old subtitles were deleted for, apart from [calls]. */
    val deletes = mutableListOf<Instant>()

    override suspend fun deleteOldSubtitles(runStart: Instant): Int {
        deletes += runStart
        onDeleteOld(runStart)
        return deleted
    }
}

/** A check time in memory, which says [recent] and counts its marks. */
internal class FakeCheckEnded(
    private val recent: Boolean = false,
    private val remembers: Boolean = false,
) : CheckEnded {
    var marks = 0

    override suspend fun isRecent() = recent || (remembers && marks > 0)

    override suspend fun mark() {
        marks++
    }
}

/** The tries in a row in memory, which can fail to read or write. */
internal class FakeTries(
    var count: Int = 0,
    private val readFails: Boolean = false,
    private val writeFails: Boolean = false,
) : OvernightTries {
    var writes = 0

    override suspend fun read(): Int? = if (readFails) null else count

    override suspend fun write(count: Int): Boolean {
        writes++
        if (writeFails) return false
        this.count = count
        return true
    }
}

/** A try's schedule that records each wait and answers [sets]. */
internal class FakeSchedule(private val sets: Boolean = true) : TrySchedule {
    val waits = mutableListOf<Duration>()

    override suspend fun set(wait: Duration): Boolean {
        waits += wait
        return sets
    }
}

internal fun nextTry() = NextTry(FakeTries(), FakeSchedule())
