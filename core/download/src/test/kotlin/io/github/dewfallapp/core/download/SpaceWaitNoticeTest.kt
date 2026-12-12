package io.github.dewfallapp.core.download

import io.github.dewfallapp.core.data.download.SpaceWaitRecord
import io.github.dewfallapp.core.data.download.SpaceWaitState
import io.github.dewfallapp.core.logging.LogLevel
import io.github.dewfallapp.core.logging.LogWriter
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.SpaceRoom
import io.github.dewfallapp.core.model.SpaceWait
import io.github.dewfallapp.core.model.StorageLimit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TestTimeSource
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private val THREE = SpaceWait(videos = 3, SpaceRoom.AtLimit(StorageLimit.GB_10))
private val FOUR = SpaceWait(videos = 4, SpaceRoom.AtLimit(StorageLimit.GB_10))
private val AT_10 = SpaceRoom.AtLimit(StorageLimit.GB_10)
private val TWO = SpaceWait(videos = 2, SpaceRoom.AtLimit(StorageLimit.GB_10))

private val NO_WAIT = SpaceWaitState(exists = false, holds = false, notified = false, wait = null)

/** A wait 1 whose row is still there but no longer holds. */
private val OVER =
    SpaceWaitState(exists = true, holds = false, notified = true, wait = null, waitId = 1)

private fun holding(wait: SpaceWait, notified: Boolean = false, waitId: Long = 1) =
    SpaceWaitState(exists = true, holds = true, notified = notified, wait = wait, waitId = waitId)

/**
 * A record of the wait for space that answers from [state], as the database would: marking the wait
 * with its ID notified sets [SpaceWaitState.notified], a mark of another wait changes nothing, and
 * ending a wait that no longer holds deletes its row. A test can make its next [failedReads]
 * collections, [failedMarks] marks or [failedEnds] ends throw.
 */
private class FakeRecord(initial: SpaceWaitState) : SpaceWaitRecord {
    val state = MutableStateFlow(initial)
    val writes = mutableListOf<String>()
    var failedReads = 0
    var failedMarks = 0
    var failedEnds = 0

    // Each collection reads again, as Room's Flows do.
    override fun state(): Flow<SpaceWaitState> = flow {
        if (failedReads > 0) {
            failedReads--
            throw IllegalStateException("The database can't be read")
        }
        emitAll(state)
    }

    override suspend fun markNotified(waitId: Long) {
        writes += "markNotified $waitId"
        if (failedMarks > 0) {
            failedMarks--
            throw IllegalStateException("The database can't be written")
        }
        state.update { if (it.waitId == waitId) it.copy(notified = true) else it }
    }

    override suspend fun endIfOver(waitId: Long) {
        writes += "endIfOver $waitId"
        if (failedEnds > 0) {
            failedEnds--
            throw IllegalStateException("The database can't be written")
        }
        state.update { if (it.waitId == waitId && it.exists && !it.holds) NO_WAIT else it }
    }
}

/**
 * Records the posts and cancels, and answers whether the notification shows from [showing]. A test
 * can make a post or a read throw, as a refused one may.
 */
private class FakeNotifications : SpaceWaitNotifications {
    val changes = mutableListOf<String>()
    var failPosts = false
    var showing = true
    var failReads = false
    var reads = 0

    override fun post(wait: SpaceWait, update: Boolean) {
        changes += (if (update) "update " else "post ") + "${wait.videos} ${wait.room}"
        check(!failPosts) { "Android refused the notification" }
    }

    override fun shows(): Boolean {
        reads++
        check(!failReads) { "Android can't list the notifications" }
        return showing
    }

    override fun cancel() {
        changes += "cancel"
    }
}

// UnconfinedTestDispatcher, advanceTimeBy and runCurrent are still marked experimental.
@OptIn(ExperimentalCoroutinesApi::class)
class SpaceWaitNoticeTest {
    private val notifications = FakeNotifications()
    private val clock = TestTimeSource()
    private val lines = mutableListOf<String>()
    // Each line's first line: the message, without the error's summary under it.
    private val logger =
        Logger(LogWriter { _, _, text -> lines += text.lineSequence().first() }, LogLevel.DEBUG)

    private fun TestScope.notice(record: FakeRecord) =
        SpaceWaitNotice(record, notifications, backgroundScope, clock, logger).also { it.start() }

    /** Lets the last post settle among the active notifications, so the next change reads. */
    private fun settle() {
        clock += 2.seconds
    }

    @Test
    fun `a wait posts its notification once and records it`() =
        runTest(UnconfinedTestDispatcher()) {
            val record = FakeRecord(NO_WAIT)
            notice(record)

            record.state.value = holding(THREE)
            runCurrent()

            assertEquals(listOf("cancel", "post 3 $AT_10"), notifications.changes)
            assertEquals(listOf("markNotified 1"), record.writes)
            assertTrue(record.state.value.notified)
        }

    @Test
    fun `a wait already notified posts nothing in a new process when its notification is gone`() =
        runTest(UnconfinedTestDispatcher()) {
            notifications.showing = false
            val record = FakeRecord(holding(THREE, notified = true))
            notice(record)
            runCurrent()

            assertEquals(emptyList(), notifications.changes)
            assertEquals(1, notifications.reads)
            assertEquals(emptyList(), record.writes)
        }

    @Test
    fun `a process start with the notification showing updates it once`() =
        runTest(UnconfinedTestDispatcher()) {
            val record = FakeRecord(holding(THREE, notified = true))
            notice(record)
            runCurrent()

            assertEquals(listOf("update 3 $AT_10"), notifications.changes)
            assertEquals(1, notifications.reads)
            assertEquals(emptyList(), record.writes)
        }

    @Test
    fun `a try that keeps the wait posts nothing again`() =
        runTest(UnconfinedTestDispatcher()) {
            val record = FakeRecord(holding(THREE))
            notice(record)
            settle()

            record.state.value = holding(THREE, notified = true)
            runCurrent()

            assertEquals(listOf("post 3 $AT_10"), notifications.changes)
            assertEquals(0, notifications.reads)
            assertEquals(listOf("markNotified 1"), record.writes)
        }

    @Test
    fun `a video that joins the wait updates the notification that shows`() =
        runTest(UnconfinedTestDispatcher()) {
            val record = FakeRecord(holding(THREE))
            notice(record)
            settle()

            record.state.value = holding(FOUR, notified = true)
            runCurrent()

            assertEquals(listOf("post 3 $AT_10", "update 4 $AT_10"), notifications.changes)
            assertEquals(listOf("markNotified 1"), record.writes)
        }

    @Test
    fun `a download now that lowers the count updates the notification that shows`() =
        runTest(UnconfinedTestDispatcher()) {
            val record = FakeRecord(holding(THREE))
            notice(record)
            settle()

            record.state.value = holding(TWO, notified = true)
            runCurrent()

            assertEquals(listOf("post 3 $AT_10", "update 2 $AT_10"), notifications.changes)
        }

    @Test
    fun `a lower limit updates the notification that shows`() =
        runTest(UnconfinedTestDispatcher()) {
            val record = FakeRecord(holding(THREE))
            notice(record)
            settle()

            val atFive = SpaceRoom.AtLimit(StorageLimit.GB_5)
            record.state.value = holding(SpaceWait(videos = 3, atFive), notified = true)
            runCurrent()

            assertEquals(listOf("post 3 $AT_10", "update 3 $atFive"), notifications.changes)
        }

    @Test
    fun `storage that can't be checked any more updates the notification that shows`() =
        runTest(UnconfinedTestDispatcher()) {
            val record = FakeRecord(holding(THREE))
            notice(record)
            settle()

            val unreadable = SpaceRoom.Unreadable
            record.state.value = holding(SpaceWait(videos = 3, unreadable), notified = true)
            runCurrent()

            assertEquals(listOf("post 3 $AT_10", "update 3 $unreadable"), notifications.changes)
        }

    @Test
    fun `a notified wait with a new ID updates the notification that shows`() =
        runTest(UnconfinedTestDispatcher()) {
            val record = FakeRecord(holding(THREE, waitId = 1))
            notice(record)
            settle()

            // Another process ended wait 1, began wait 2 with the same words and posted for it.
            record.state.value = holding(THREE, notified = true, waitId = 2)
            runCurrent()

            assertEquals(listOf("post 3 $AT_10", "update 3 $AT_10"), notifications.changes)
            assertEquals(1, notifications.reads)
        }

    @Test
    fun `room that goes below the same limit updates the notification that shows`() =
        runTest(UnconfinedTestDispatcher()) {
            val record = FakeRecord(holding(THREE))
            notice(record)
            settle()

            val near = SpaceRoom.BelowLimit(StorageLimit.GB_10)
            record.state.value = holding(SpaceWait(videos = 3, near), notified = true)
            runCurrent()

            assertEquals(listOf("post 3 $AT_10", "update 3 $near"), notifications.changes)
        }

    @Test
    fun `a notification swiped away gets no update, at this change or the next`() =
        runTest(UnconfinedTestDispatcher()) {
            val record = FakeRecord(holding(THREE))
            notice(record)
            settle()
            notifications.showing = false

            record.state.value = holding(FOUR, notified = true)
            runCurrent()
            record.state.value = holding(TWO, notified = true)
            runCurrent()

            assertEquals(listOf("post 3 $AT_10"), notifications.changes)
            assertEquals(2, notifications.reads)
        }

    @Test
    fun `a swipe right after an update is seen at the next change`() =
        runTest(UnconfinedTestDispatcher()) {
            val record = FakeRecord(holding(THREE))
            notice(record)
            settle()
            record.state.value = holding(FOUR, notified = true)
            runCurrent()

            // Swiped within a second of the update: an update starts no grace, so it reads.
            notifications.showing = false
            record.state.value = holding(TWO, notified = true)
            runCurrent()

            assertEquals(listOf("post 3 $AT_10", "update 4 $AT_10"), notifications.changes)
            assertEquals(2, notifications.reads)
        }

    @Test
    fun `a change within a second of the post updates without reading`() =
        runTest(UnconfinedTestDispatcher()) {
            notifications.showing = false
            val record = FakeRecord(holding(THREE))
            notice(record)

            record.state.value = holding(FOUR, notified = true)
            runCurrent()

            assertEquals(listOf("post 3 $AT_10", "update 4 $AT_10"), notifications.changes)
            assertEquals(0, notifications.reads)
        }

    @Test
    fun `a read that throws is logged and updates nothing`() =
        runTest(UnconfinedTestDispatcher()) {
            val record = FakeRecord(holding(THREE))
            notice(record)
            settle()
            notifications.failReads = true

            record.state.value = holding(FOUR, notified = true)
            runCurrent()

            assertEquals(listOf("post 3 $AT_10"), notifications.changes)
            assertEquals(listOf("Wait for space notification not changed"), lines)
        }

    @Test
    fun `a wait that stops holding is ended and its notification goes`() =
        runTest(UnconfinedTestDispatcher()) {
            val record = FakeRecord(holding(THREE, notified = true))
            notice(record)

            record.state.value = OVER
            runCurrent()

            // The first state of the new process updates the notification that shows.
            assertEquals(listOf("update 3 $AT_10", "cancel", "cancel"), notifications.changes)
            assertEquals(listOf("endIfOver 1"), record.writes)
            assertEquals(NO_WAIT, record.state.value)
        }

    @Test
    fun `a wait that ended elsewhere takes the notification away`() =
        runTest(UnconfinedTestDispatcher()) {
            val record = FakeRecord(holding(THREE, notified = true))
            notice(record)

            record.state.value = NO_WAIT
            runCurrent()

            // The first state of the new process updates the notification that shows.
            assertEquals(listOf("update 3 $AT_10", "cancel"), notifications.changes)
            assertEquals(emptyList(), record.writes)
        }

    @Test
    fun `a post that throws is logged and still recorded, as a dropped one is`() =
        runTest(UnconfinedTestDispatcher()) {
            notifications.failPosts = true
            val record = FakeRecord(holding(THREE))
            notice(record)
            runCurrent()

            assertEquals(listOf("post 3 $AT_10"), notifications.changes)
            assertEquals(listOf("markNotified 1"), record.writes)
            assertEquals(listOf("Wait for space notification not changed"), lines)
        }

    @Test
    fun `a read that throws is logged, and read again after 30 seconds`() =
        runTest(UnconfinedTestDispatcher()) {
            val record = FakeRecord(holding(THREE)).apply { failedReads = 1 }
            notice(record)
            runCurrent()

            assertEquals(listOf("Wait for space not followed, read again later"), lines)
            assertEquals(emptyList(), notifications.changes)

            advanceTimeBy(READ_AGAIN)
            runCurrent()

            assertEquals(listOf("post 3 $AT_10"), notifications.changes)
            assertEquals(listOf("markNotified 1"), record.writes)
        }

    @Test
    fun `a record that fails is tried again without posting again`() =
        runTest(UnconfinedTestDispatcher()) {
            val record = FakeRecord(holding(THREE)).apply { failedMarks = 1 }
            notice(record)
            runCurrent()

            assertEquals(listOf("post 3 $AT_10"), notifications.changes)
            assertEquals(listOf("Wait for space not followed, read again later"), lines)

            advanceTimeBy(READ_AGAIN)
            runCurrent()

            assertEquals(listOf("post 3 $AT_10"), notifications.changes)
            assertEquals(listOf("markNotified 1", "markNotified 1"), record.writes)
            assertTrue(record.state.value.notified)
        }

    @Test
    fun `the record names the wait it posted for`() =
        runTest(UnconfinedTestDispatcher()) {
            val record = FakeRecord(holding(THREE, waitId = 7))
            notice(record)
            runCurrent()

            assertEquals(listOf("markNotified 7"), record.writes)
            assertTrue(record.state.value.notified)
        }

    @Test
    fun `a new wait while a record failed posts its own notification`() =
        runTest(UnconfinedTestDispatcher()) {
            val record = FakeRecord(holding(THREE, waitId = 1)).apply { failedMarks = 1 }
            notice(record)
            runCurrent()

            // During the 30 seconds, the first wait ends and a new one begins.
            record.state.value = holding(FOUR, waitId = 2)
            advanceTimeBy(READ_AGAIN)
            runCurrent()

            assertEquals(listOf("post 3 $AT_10", "post 4 $AT_10"), notifications.changes)
            assertEquals(listOf("markNotified 1", "markNotified 2"), record.writes)
            assertTrue(record.state.value.notified)
        }

    @Test
    fun `an end of a wait that no longer holds that fails is tried again after 30 seconds`() =
        runTest(UnconfinedTestDispatcher()) {
            val over = OVER
            val record = FakeRecord(over).apply { failedEnds = 1 }
            notice(record)
            runCurrent()

            assertEquals(listOf("endIfOver 1"), record.writes)
            assertEquals(over, record.state.value)

            advanceTimeBy(READ_AGAIN)
            runCurrent()

            assertEquals(listOf("endIfOver 1", "endIfOver 1"), record.writes)
            assertEquals(NO_WAIT, record.state.value)
        }
}
