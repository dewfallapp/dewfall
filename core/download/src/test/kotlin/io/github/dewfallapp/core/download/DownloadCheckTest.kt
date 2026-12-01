package io.github.dewfallapp.core.download

import io.github.dewfallapp.core.logging.LogLevel
import io.github.dewfallapp.core.logging.LogWriter
import io.github.dewfallapp.core.logging.Logger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.test.runTest

class CheckDelayTest {
    @Test
    fun `the first check comes 5 seconds after the first backoff`() {
        assertEquals(35.seconds, checkDelay(0))
    }

    @Test
    fun `each next check comes after the next backoff, which doubles`() {
        assertEquals(
            listOf(30.seconds, 60.seconds, 120.seconds, 240.seconds),
            (1..4).map(::checkDelay),
        )
    }

    @Test
    fun `the checks stay at JobScheduler's longest backoff of 5 hours`() {
        assertEquals(5.hours, checkDelay(11))
        assertEquals(5.hours, checkDelay(Int.MAX_VALUE))
    }
}

class CheckBackoffsTest {
    private val backups = FakeBackups()
    private val lines = mutableListOf<String>()
    private val logger = Logger(LogWriter { _, _, text -> lines += text }, LogLevel.DEBUG)

    /** Checks [step], where [next] is what arming the next check says, null for nothing armed. */
    private suspend fun check(step: Int = 3, waits: Boolean = true, next: Boolean? = true) =
        checkBackoffs(
            backups,
            step,
            waits = { waits },
            armNext = {
                if (next != null) backups.calls += "check ${step + 1}"
                next
            },
            logger = logger,
        )

    @Test
    fun `while a download waits for job 54 it arms the next check, then nudges`() = runTest {
        backups.queueJob = true

        check()

        assertEquals(listOf("check 4", "nudge"), backups.calls)
        assertEquals(listOf("Download check ran step=3"), lines)
    }

    @Test
    fun `while a download waits for a backup it arms the next check, then nudges`() = runTest {
        backups.scheduled = true

        check()

        assertEquals(listOf("check 4", "nudge"), backups.calls)
    }

    @Test
    fun `with no job scheduled it only nudges`() = runTest {
        check()

        assertEquals(listOf("nudge"), backups.calls)
    }

    @Test
    fun `with no download waiting, such as after a pause, it only nudges`() = runTest {
        backups.queueJob = true

        check(waits = false)

        assertEquals(listOf("nudge"), backups.calls)
    }

    @Test
    fun `when the next arm stands back for a run or a newer arm, it only nudges`() = runTest {
        backups.queueJob = true

        check(next = null)

        assertEquals(listOf("nudge"), backups.calls)
        assertEquals(listOf("Download check ran step=3"), lines)
    }

    @Test
    fun `a nudge that failed still leaves the next check armed`() = runTest {
        backups.queueJob = true
        backups.nudgeAccepts = false

        check()

        assertEquals(listOf("check 4", "nudge"), backups.calls)
        assertEquals("Download nudge failed", lines.last())
    }

    @Test
    fun `a check of the queue that throws still arms the next check`() = runTest {
        backups.queueJob = true

        checkBackoffs(
            backups,
            0,
            waits = { error("The database is closed") },
            armNext = {
                backups.calls += "check 1"
                true
            },
            logger = logger,
        )

        assertEquals(listOf("check 1", "nudge"), backups.calls)
        assertTrue(lines[1].startsWith("Download check failed"))
    }

    @Test
    fun `a refused arm is logged`() = runTest {
        backups.queueJob = true

        check(next = false)

        assertEquals("Download check not armed", lines[1])
    }
}

class CheckAlarmTest {
    private val backups = FakeBackups()
    private val runState = DownloadRunState()

    @Test
    fun `a run that asks to run again arms check 0 as a new generation`() {
        val before = runState.checkGenerationNow()

        assertTrue(armCheckAfterRun(backups, runState))

        assertEquals(listOf("check 0"), backups.calls)
        assertEquals(runState.checkGenerationNow(), backups.checkGeneration)
        assertTrue(backups.checkGeneration > before)
    }

    @Test
    fun `a run that finished the queue cancels the check when nothing armed it since its start`() {
        armCheckAfterRun(backups, runState)
        val seen = runState.checkGenerationNow()
        backups.calls.clear()

        cancelCheckAfterRun(backups, runState, seen)

        assertEquals(listOf("cancel check"), backups.calls)
    }

    @Test
    fun `a run that finished the queue leaves a newer run's check`() {
        val seen = runState.checkGenerationNow()
        // A newer run started after this one, asked to run again and armed its check.
        armCheckAfterRun(backups, runState)
        backups.calls.clear()

        cancelCheckAfterRun(backups, runState, seen)

        assertEquals(emptyList(), backups.calls)
    }

    @Test
    fun `a check arms the next step as a new generation`() {
        armCheckAfterRun(backups, runState)
        val alarm = backups.checkGeneration
        backups.calls.clear()

        assertEquals(true, armNextCheck(backups, runState, 2, alarm))

        assertEquals(listOf("check 3"), backups.calls)
        assertTrue(backups.checkGeneration > alarm)
    }

    @Test
    fun `a check whose alarm a newer arm replaced arms nothing`() {
        armCheckAfterRun(backups, runState)
        val alarm = backups.checkGeneration
        // A run asked to run again after that alarm went off, and armed check 0.
        armCheckAfterRun(backups, runState)
        backups.calls.clear()

        assertNull(armNextCheck(backups, runState, 2, alarm))

        assertEquals(emptyList(), backups.calls)
    }

    @Test
    fun `a check whose alarm a finished run cancelled arms nothing`() {
        armCheckAfterRun(backups, runState)
        val alarm = backups.checkGeneration
        // A run that started after that arm finished the queue and cancelled the alarm.
        cancelCheckAfterRun(backups, runState, seen = runState.checkGenerationNow())
        backups.calls.clear()

        assertNull(armNextCheck(backups, runState, 0, alarm))

        assertEquals(emptyList(), backups.calls)
    }

    @Test
    fun `a check in a process that only cancelled the alarm since arms nothing`() {
        // A new process whose first run finished the queue cancelled the alarm that an earlier
        // process set, which was already on its way.
        cancelCheckAfterRun(backups, runState, seen = runState.checkGenerationNow())
        backups.calls.clear()

        assertNull(armNextCheck(backups, runState, 0, alarmGeneration = 41))

        assertEquals(emptyList(), backups.calls)
    }

    @Test
    fun `a check in a process that armed or cancelled nothing yet arms the next step`() {
        assertEquals(true, armNextCheck(backups, runState, 0, alarmGeneration = 41))

        assertEquals(listOf("check 1"), backups.calls)
    }

    @Test
    fun `a check arms nothing while a run is registered`() {
        runState.jobRunRegistered = true

        assertNull(armNextCheck(backups, runState, 0, alarmGeneration = 0))

        assertEquals(emptyList(), backups.calls)
    }
}
