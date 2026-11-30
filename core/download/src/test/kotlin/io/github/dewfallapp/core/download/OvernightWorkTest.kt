package io.github.dewfallapp.core.download

import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequest
import io.github.dewfallapp.core.data.subscriptions.CheckOutcome
import io.github.dewfallapp.core.data.subscriptions.UploadsChecker
import io.github.dewfallapp.core.logging.LogLevel
import io.github.dewfallapp.core.logging.LogWriter
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.UploadsCheck
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runTest

/** A check that answers [runInBackground] with [answer], and never starts for the user. */
private class AnsweringChecker(private val answer: suspend () -> CheckOutcome) : UploadsChecker {
    override val state = MutableStateFlow(UploadsCheck())

    override fun start() = error("Not used by the overnight work")

    override suspend fun runInBackground(): CheckOutcome = answer()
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
    fun `every outcome is a success, logged by its name`() = runTest {
        for (outcome in CheckOutcome.entries) {
            val log = Lines()

            val result = overnightRun(AnsweringChecker { outcome }, log.logger)

            assertEquals(ListenableWorker.Result.success(), result, outcome.name)
            assertEquals(
                listOf(
                    "Background check started",
                    "Background check ended outcome=${outcome.name}",
                ),
                log.lines,
            )
        }
    }

    @Test
    fun `a check that throws is a success with a warning`() = runTest {
        val log = Lines()

        val result =
            overnightRun(AnsweringChecker { throw IllegalStateException("broken") }, log.logger)

        assertEquals(ListenableWorker.Result.success(), result)
        assertTrue(log.lines.last().startsWith("Background check failed"))
    }

    @Test
    fun `a cancel is thrown on`() = runTest {
        val log = Lines()

        assertFailsWith<CancellationException> {
            overnightRun(AnsweringChecker { throw CancellationException("stopped") }, log.logger)
        }
        assertEquals(listOf("Background check started", "Background check stopped"), log.lines)
    }
}
