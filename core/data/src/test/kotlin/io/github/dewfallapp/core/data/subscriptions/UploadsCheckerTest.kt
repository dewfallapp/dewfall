package io.github.dewfallapp.core.data.subscriptions

import io.github.dewfallapp.core.data.channel.ChannelUploadsRepository
import io.github.dewfallapp.core.data.video.StoredVideosRepository
import io.github.dewfallapp.core.logging.LogLevel
import io.github.dewfallapp.core.logging.LogWriter
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.Channel
import io.github.dewfallapp.core.model.ChannelId
import io.github.dewfallapp.core.model.ChannelOverview
import io.github.dewfallapp.core.model.ChannelUploads
import io.github.dewfallapp.core.model.SubscribedChannel
import io.github.dewfallapp.core.model.UploadsCheck
import io.github.dewfallapp.core.model.UploadsCheckFailure
import io.github.dewfallapp.core.model.VideoSummary
import io.github.dewfallapp.core.model.YouTubeError
import io.github.dewfallapp.core.model.YouTubeResult
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext

private val SUBSCRIBED_AT = Instant.parse("2026-11-01T12:00:00Z")

/** A made-up channel ID that sorts with [n]. */
private fun id(n: Int) = ChannelId("UC" + n.toString().padStart(22, '0'))

private fun channel(n: Int) = Channel(id(n), "Channel $n", emptyList(), "")

private fun subscribed(vararg n: Int) = n.map { SubscribedChannel(channel(it), SUBSCRIBED_AT) }

private fun uploads(n: Int) = ChannelUploads(channel(n), videos = emptyList())

/** Records the subscriptions' writes, and returns the snapshot each test gives it. */
private class CheckedSubscriptions(
    private val channels: Flow<List<SubscribedChannel>>,
    private val writes: MutableList<String>,
    private val moveFails: Boolean = false,
) : SubscriptionsRepository {
    override fun subscribedChannels(): Flow<List<SubscribedChannel>> = channels

    override fun channelOverviews(): Flow<List<ChannelOverview>> = emptyFlow()

    override fun subscribedChannel(channelId: ChannelId): Flow<SubscribedChannel?> = emptyFlow()

    override fun isSubscribed(channelId: ChannelId): Flow<Boolean> = emptyFlow()

    override suspend fun subscribe(channel: Channel) = error("Not used")

    override suspend fun subscribeAll(channels: List<Channel>): Int = error("Not used")

    override suspend fun unsubscribe(channelId: ChannelId) = error("Not used")

    override suspend fun moveSubscription(from: ChannelId, to: Channel) {
        if (moveFails) throw IOException("disk full")
        writes += "move ${from.value} to ${to.id.value}"
    }
}

/** Records saves. */
private class CheckedStoredVideos(
    private val writes: MutableList<String>,
    private val saveFails: Boolean = false,
) : StoredVideosRepository {
    override suspend fun saveUploads(uploads: ChannelUploads) {
        if (saveFails) throw IOException("disk full")
        writes += "save ${uploads.channel.id.value}"
    }

    override fun inboxVideos(): Flow<List<VideoSummary>> = emptyFlow()
}

/**
 * Answers each channel ID from [answers], records the IDs asked for, and can hold every call, or
 * the calls for the channels in [gates].
 */
private class CheckedUploads(
    private val answers: Map<ChannelId, YouTubeResult<ChannelUploads>>,
    private val gate: CompletableDeferred<Unit>? = null,
    private val gates: Map<ChannelId, CompletableDeferred<Unit>> = emptyMap(),
    private val inFlight: CompletableDeferred<Unit>? = null,
) : ChannelUploadsRepository {
    val asked = mutableListOf<ChannelId>()

    override suspend fun latestUploads(channelId: ChannelId): YouTubeResult<ChannelUploads> {
        asked += channelId
        gate?.await()
        gates[channelId]?.await()
        // A request already on the network finishes even when its check is cancelled.
        inFlight?.let { withContext(NonCancellable) { it.await() } }
        return answers.getValue(channelId)
    }
}

/**
 * Keeps the check's progress in memory and records its writes. It can hold [clear] until
 * [clearGate] completes, and throw IOException on every call.
 */
private class FakeProgress(
    var last: CheckPlace? = null,
    private val fails: Boolean = false,
    private val clearGate: CompletableDeferred<Unit>? = null,
) : CheckProgress {
    val saves = mutableListOf<ChannelId>()
    var clears = 0

    override suspend fun lastAnswered(): CheckPlace? {
        if (fails) throw IOException("unreadable")
        return last
    }

    override suspend fun save(place: CheckPlace) {
        if (fails) throw IOException("read-only")
        saves += place.id
        last = place
    }

    override suspend fun clear() {
        if (fails) throw IOException("read-only")
        clearGate?.await()
        clears++
        last = null
    }
}

/**
 * Keeps no picture by itself: it records each channel asked for and each cleanup, in [events] with
 * the writes and progress saves that came before, and answers from [answers], UNCHANGED by default.
 * It can hold the keep of the channels in [gates] until each completes, records a keep that a
 * cancellation ended, and throws for the channels in [throwsFor], as a database that fails does.
 */
private class CheckedPictures(
    private val answers: Map<ChannelId, PictureKeep> = emptyMap(),
    private val gates: Map<ChannelId, CompletableDeferred<Unit>> = emptyMap(),
    private val throwsFor: Set<ChannelId> = emptySet(),
) : ChannelPictures {
    val kept = mutableListOf<ChannelId>()
    val cancelled = mutableListOf<ChannelId>()
    val events = mutableListOf<String>()
    var cleanUps = 0

    /** What [events] notes with each keep and cleanup: the writes and progress so far. */
    var snapshot: () -> String = { "" }

    override suspend fun keep(channelId: ChannelId): PictureKeep {
        kept += channelId
        events += "keep ${channelId.value} after ${snapshot()}"
        try {
            gates[channelId]?.await()
        } catch (e: CancellationException) {
            cancelled += channelId
            throw e
        }
        if (channelId in throwsFor) throw IOException("disk full")
        return answers[channelId] ?: PictureKeep.UNCHANGED
    }

    override suspend fun cleanUp() {
        cleanUps++
        events += "cleanUp after ${snapshot()}"
    }
}

/**
 * One checker with its fakes, the writes in the order they ran, and the log's lines. The checker
 * runs in a SupervisorJob child of [testScope], as DatabaseModule's app-wide scope has a
 * SupervisorJob, so a check that throws reaches its own exception handler.
 */
private class Setup(
    testScope: CoroutineScope,
    channels: Flow<List<SubscribedChannel>>,
    answers: Map<ChannelId, YouTubeResult<ChannelUploads>>,
    gate: CompletableDeferred<Unit>? = null,
    moveFails: Boolean = false,
    saveFails: Boolean = false,
    val progress: FakeProgress = FakeProgress(),
    gates: Map<ChannelId, CompletableDeferred<Unit>> = emptyMap(),
    inFlight: CompletableDeferred<Unit>? = null,
    val pictures: CheckedPictures = CheckedPictures(),
) {
    val writes = mutableListOf<String>()
    val lines = mutableListOf<String>()
    val uploads = CheckedUploads(answers, gate, gates, inFlight)

    init {
        pictures.snapshot = {
            "asked=${uploads.asked.size} writes=${writes.size} progress=${progress.saves.size}"
        }
    }

    val checker =
        RepositoriesUploadsChecker(
            subscriptions = CheckedSubscriptions(channels, writes, moveFails),
            uploads = uploads,
            storedVideos = CheckedStoredVideos(writes, saveFails),
            progress = progress,
            pictures = pictures,
            externalScope =
                CoroutineScope(
                    testScope.coroutineContext + SupervisorJob(testScope.coroutineContext[Job]),
                ),
            logger = Logger(LogWriter { _, _, text -> lines += text }, LogLevel.DEBUG),
        )
}

private fun TestScope.setup(
    channels: List<SubscribedChannel>,
    answers: Map<ChannelId, YouTubeResult<ChannelUploads>>,
    gate: CompletableDeferred<Unit>? = null,
    moveFails: Boolean = false,
    saveFails: Boolean = false,
    progress: FakeProgress = FakeProgress(),
    gates: Map<ChannelId, CompletableDeferred<Unit>> = emptyMap(),
    inFlight: CompletableDeferred<Unit>? = null,
    pictures: CheckedPictures = CheckedPictures(),
) =
    Setup(
        backgroundScope,
        flowOf(channels),
        answers,
        gate,
        moveFails,
        saveFails,
        progress,
        gates,
        inFlight,
        pictures,
    )

/** Every channel from 1 to [last] answers with its uploads. */
private fun allOk(last: Int): Map<ChannelId, YouTubeResult<ChannelUploads>> =
    (1..last).associate { id(it) to ok(it) }

private fun ids(vararg n: Int) = n.map(::id)

/** The place of channel [n], as a check that kept its answer saves it. */
private fun place(n: Int) = CheckPlace(id(n), "Channel $n")

private fun ok(n: Int) = YouTubeResult.Success(uploads(n))

private fun failed(error: YouTubeError) = YouTubeResult.Failure(error)

// runCurrent is still marked experimental.
@OptIn(ExperimentalCoroutinesApi::class)
class UploadsCheckerTest {
    @Test
    fun `every channel is asked for in turn and saved`() = runTest {
        val s = setup(subscribed(1, 2, 3), mapOf(id(1) to ok(1), id(2) to ok(2), id(3) to ok(3)))

        s.checker.start()
        runCurrent()

        assertEquals(listOf(id(1), id(2), id(3)), s.uploads.asked)
        assertEquals(
            listOf("save ${id(1).value}", "save ${id(2).value}", "save ${id(3).value}"),
            s.writes,
        )
        assertEquals(UploadsCheck(), s.checker.state.value)
    }

    @Test
    fun `no connection stops the check at once`() = runTest {
        val s =
            setup(subscribed(1, 2, 3), mapOf(id(1) to ok(1), id(2) to failed(YouTubeError.NETWORK)))

        s.checker.start()
        runCurrent()

        assertEquals(listOf(id(1), id(2)), s.uploads.asked)
        assertEquals(listOf("save ${id(1).value}"), s.writes)
        assertEquals(
            UploadsCheck(failure = UploadsCheckFailure.CANT_REACH_YOUTUBE),
            s.checker.state.value,
        )
    }

    @Test
    fun `a refusal stops the check at once`() = runTest {
        val s = setup(subscribed(1, 2), mapOf(id(1) to failed(YouTubeError.BLOCKED)))

        s.checker.start()
        runCurrent()

        assertEquals(listOf(id(1)), s.uploads.asked)
        assertEquals(
            UploadsCheck(failure = UploadsCheckFailure.YOUTUBE_NOT_LOADING),
            s.checker.state.value,
        )
    }

    @Test
    fun `a channel that fails on its own is skipped quietly`() = runTest {
        for (error in YouTubeError.entries - YouTubeError.NETWORK - YouTubeError.BLOCKED) {
            val s = setup(subscribed(1, 2), mapOf(id(1) to failed(error), id(2) to ok(2)))

            s.checker.start()
            runCurrent()

            assertEquals(listOf(id(1), id(2)), s.uploads.asked, error.name)
            assertEquals(listOf("save ${id(2).value}"), s.writes, error.name)
            assertEquals(UploadsCheck(), s.checker.state.value, error.name)
        }
    }

    @Test
    fun `three unreadable answers in a row stop the check`() = runTest {
        val broken = failed(YouTubeError.BROKEN)
        val s =
            setup(
                subscribed(1, 2, 3, 4, 5),
                mapOf(id(1) to ok(1), id(2) to broken, id(3) to broken, id(4) to broken),
            )

        s.checker.start()
        runCurrent()

        assertEquals(listOf(id(1), id(2), id(3), id(4)), s.uploads.asked)
        assertEquals(
            UploadsCheck(failure = UploadsCheckFailure.YOUTUBE_NOT_LOADING),
            s.checker.state.value,
        )
    }

    @Test
    fun `unreadable answers apart from each other don't stop the check`() = runTest {
        val broken = failed(YouTubeError.BROKEN)
        val closed = failed(YouTubeError.CHANNEL_CLOSED)
        val s =
            setup(
                subscribed(1, 2, 3, 4, 5, 6),
                mapOf(
                    id(1) to broken,
                    id(2) to broken,
                    id(3) to closed,
                    id(4) to broken,
                    id(5) to broken,
                    id(6) to ok(6),
                ),
            )

        s.checker.start()
        runCurrent()

        assertEquals(6, s.uploads.asked.size)
        assertEquals(UploadsCheck(), s.checker.state.value)
    }

    @Test
    fun `one unreadable answer and nothing read means YouTube isn't loading`() = runTest {
        val s = setup(subscribed(1), mapOf(id(1) to failed(YouTubeError.BROKEN)))

        s.checker.start()
        runCurrent()

        assertEquals(
            UploadsCheck(failure = UploadsCheckFailure.YOUTUBE_NOT_LOADING),
            s.checker.state.value,
        )
    }

    @Test
    fun `a closed channel counts as an answer read`() = runTest {
        val s =
            setup(
                subscribed(1, 2),
                mapOf(
                    id(1) to failed(YouTubeError.CHANNEL_CLOSED),
                    id(2) to failed(YouTubeError.BROKEN),
                ),
            )

        s.checker.start()
        runCurrent()

        assertEquals(UploadsCheck(), s.checker.state.value)
    }

    @Test
    fun `a moved channel's subscription moves before the save`() = runTest {
        val s = setup(subscribed(1), mapOf(id(1) to ok(9)))

        s.checker.start()
        runCurrent()

        assertEquals(
            listOf("move ${id(1).value} to ${id(9).value}", "save ${id(9).value}"),
            s.writes,
        )
    }

    @Test
    fun `a channel already answered under its new ID isn't asked for again`() = runTest {
        // Subscribed under the old ID 1 and the new ID 2, and 1 comes first by name.
        val s = setup(subscribed(1, 2), mapOf(id(1) to ok(2), id(2) to ok(2)))

        s.checker.start()
        runCurrent()

        assertEquals(listOf(id(1)), s.uploads.asked)
    }

    @Test
    fun `a second start while a check runs starts nothing`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val s = setup(subscribed(1), mapOf(id(1) to ok(1)), gate = gate)

        s.checker.start()
        runCurrent()
        assertEquals(UploadsCheck(running = true), s.checker.state.value)
        s.checker.start()
        s.checker.start()
        runCurrent()
        gate.complete(Unit)
        runCurrent()

        assertEquals(listOf(id(1)), s.uploads.asked)
        assertEquals(UploadsCheck(), s.checker.state.value)
    }

    @Test
    fun `a check started again after a failure runs with no failure while it runs`() = runTest {
        val answers = mutableMapOf<ChannelId, YouTubeResult<ChannelUploads>>()
        answers[id(1)] = failed(YouTubeError.NETWORK)
        val s = Setup(backgroundScope, flowOf(subscribed(1)), answers)
        s.checker.start()
        runCurrent()
        assertEquals(UploadsCheckFailure.CANT_REACH_YOUTUBE, s.checker.state.value.failure)

        answers[id(1)] = ok(1)
        val seen = mutableListOf<UploadsCheck>()
        s.checker.start()
        seen += s.checker.state.value
        runCurrent()

        assertEquals(listOf(UploadsCheck(running = true)), seen)
        assertEquals(UploadsCheck(), s.checker.state.value)
    }

    @Test
    fun `a check goes on after the caller is cancelled`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val s = setup(subscribed(1), mapOf(id(1) to ok(1)), gate = gate)
        val caller = launch {
            s.checker.start()
            awaitCancellation()
        }
        runCurrent()

        caller.cancel()
        gate.complete(Unit)
        runCurrent()

        assertEquals(listOf("save ${id(1).value}"), s.writes)
    }

    @Test
    fun `a subscriptions read that throws ends the check quietly`() = runTest {
        val throwing = flow<List<SubscribedChannel>> { throw IOException("damaged") }
        val s = Setup(backgroundScope, throwing, emptyMap())

        s.checker.start()
        runCurrent()

        assertEquals(UploadsCheck(), s.checker.state.value)
        assertTrue(s.lines.any { it.startsWith("Uploads check failed on the phone") })
    }

    @Test
    fun `a move that throws ends the check quietly with no more requests`() = runTest {
        val s = setup(subscribed(1, 2), mapOf(id(1) to ok(9), id(2) to ok(2)), moveFails = true)

        s.checker.start()
        runCurrent()

        assertEquals(listOf(id(1)), s.uploads.asked)
        assertEquals(emptyList(), s.writes)
        assertEquals(UploadsCheck(), s.checker.state.value)
    }

    @Test
    fun `a save that throws ends the check quietly with no more requests`() = runTest {
        val s = setup(subscribed(1, 2), mapOf(id(1) to ok(1), id(2) to ok(2)), saveFails = true)

        s.checker.start()
        runCurrent()

        assertEquals(listOf(id(1)), s.uploads.asked)
        assertEquals(UploadsCheck(), s.checker.state.value)
        s.checker.start()
        runCurrent()
        assertEquals(listOf(id(1), id(1)), s.uploads.asked)
    }

    @Test
    fun `the log holds counts and the failure, and no channel`() = runTest {
        val s =
            setup(
                subscribed(1, 2, 3),
                mapOf(
                    id(1) to ok(9),
                    id(2) to failed(YouTubeError.CHANNEL_CLOSED),
                    id(3) to failed(YouTubeError.NETWORK),
                ),
            )

        s.checker.start()
        runCurrent()

        assertEquals(
            listOf(
                "Uploads check started channels=3",
                "Uploads check stopped saved=1 moved=1 skipped=1 pictures=0 " +
                    "failure=CANT_REACH_YOUTUBE",
            ),
            s.lines,
        )
        for (n in listOf(1, 2, 3, 9)) {
            assertFalse(s.lines.any { id(n).value in it || "Channel $n" in it })
        }
    }

    @Test
    fun `a check that reaches every channel logs that it ended`() = runTest {
        val s = setup(subscribed(1), mapOf(id(1) to ok(1)))

        s.checker.start()
        runCurrent()

        assertEquals("Uploads check ended saved=1 moved=0 skipped=0 pictures=0", s.lines.last())
    }
}

/** The check as the overnight work runs it, alone and with the user's taps. */
@OptIn(ExperimentalCoroutinesApi::class)
class BackgroundCheckTest {
    @Test
    fun `a background run with no check running checks every channel`() = runTest {
        val s = setup(subscribed(1, 2, 3), allOk(3))

        val outcome = async { s.checker.runInBackground() }
        runCurrent()

        assertEquals(CheckOutcome.FINISHED, outcome.await())
        assertEquals(ids(1, 2, 3), s.uploads.asked)
        assertEquals(UploadsCheck(), s.checker.state.value)
    }

    @Test
    fun `a background run waits for a tapped check and starts none`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val s =
            setup(
                subscribed(1, 2),
                mapOf(id(1) to ok(1), id(2) to failed(YouTubeError.NETWORK)),
                gate,
            )

        s.checker.start()
        runCurrent()
        val outcome = async { s.checker.runInBackground() }
        runCurrent()
        gate.complete(Unit)
        runCurrent()

        assertEquals(CheckOutcome.CANT_REACH_YOUTUBE, outcome.await())
        assertEquals(ids(1, 2), s.uploads.asked)
        assertEquals(UploadsCheckFailure.CANT_REACH_YOUTUBE, s.checker.state.value.failure)
    }

    @Test
    fun `each way a check ends gives its outcome`() = runTest {
        val cases =
            listOf(
                setup(subscribed(1), mapOf(id(1) to failed(YouTubeError.NETWORK))) to
                    CheckOutcome.CANT_REACH_YOUTUBE,
                setup(subscribed(1), mapOf(id(1) to failed(YouTubeError.BLOCKED))) to
                    CheckOutcome.YOUTUBE_NOT_LOADING,
                setup(subscribed(1), allOk(1), saveFails = true) to CheckOutcome.PHONE_FAILED,
            )
        for ((s, expected) in cases) {
            val outcome = async { s.checker.runInBackground() }
            runCurrent()

            assertEquals(expected, outcome.await())
            assertEquals(UploadsCheck(), s.checker.state.value, expected.name)
        }
    }

    @Test
    fun `a check that only the background asked for shows no failure`() = runTest {
        val s = setup(subscribed(1), mapOf(id(1) to failed(YouTubeError.NETWORK)))

        launch { s.checker.runInBackground() }
        runCurrent()

        assertEquals(UploadsCheck(), s.checker.state.value)
    }

    @Test
    fun `a tap during a background check shows its failure`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val s = setup(subscribed(1), mapOf(id(1) to failed(YouTubeError.NETWORK)), gate)

        launch { s.checker.runInBackground() }
        runCurrent()
        s.checker.start()
        gate.complete(Unit)
        runCurrent()

        assertEquals(1, s.uploads.asked.size)
        assertEquals(
            UploadsCheck(failure = UploadsCheckFailure.CANT_REACH_YOUTUBE),
            s.checker.state.value,
        )
    }

    @Test
    fun `cancelling the background run stops its check`() = runTest {
        val hold = CompletableDeferred<Unit>()
        val s = setup(subscribed(1, 2, 3), allOk(3), gates = mapOf(id(2) to hold))

        val caller = launch { s.checker.runInBackground() }
        runCurrent()
        caller.cancel()
        runCurrent()
        hold.complete(Unit)
        runCurrent()

        assertEquals(ids(1, 2), s.uploads.asked)
        assertEquals(listOf("save ${id(1).value}"), s.writes)
        assertEquals(UploadsCheck(), s.checker.state.value)
        assertEquals("Uploads check cancelled saved=1 moved=0 skipped=0 pictures=0", s.lines.last())
    }

    @Test
    fun `a tap during a background check keeps it going after a cancel`() = runTest {
        val hold = CompletableDeferred<Unit>()
        val s = setup(subscribed(1, 2, 3), allOk(3), gates = mapOf(id(2) to hold))

        val caller = launch { s.checker.runInBackground() }
        runCurrent()
        s.checker.start()
        caller.cancel()
        runCurrent()
        hold.complete(Unit)
        runCurrent()

        assertEquals(ids(1, 2, 3), s.uploads.asked)
        assertEquals(3, s.writes.size)
        assertEquals(UploadsCheck(), s.checker.state.value)
    }

    @Test
    fun `cancelling a background run that joined a tapped check doesn't stop it`() = runTest {
        val hold = CompletableDeferred<Unit>()
        val s = setup(subscribed(1, 2), allOk(2), gates = mapOf(id(1) to hold))

        s.checker.start()
        runCurrent()
        val caller = launch { s.checker.runInBackground() }
        runCurrent()
        caller.cancel()
        runCurrent()
        hold.complete(Unit)
        runCurrent()

        assertEquals(ids(1, 2), s.uploads.asked)
        assertEquals(2, s.writes.size)
    }

    @Test
    fun `a tap after a cancel starts a check of its own`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val s = setup(subscribed(1, 2), allOk(2), gate)
        // Unconfined, so the cancel reaches the check before the cancelled check ends.
        val caller = launch(UnconfinedTestDispatcher(testScheduler)) { s.checker.runInBackground() }
        runCurrent()

        caller.cancel()
        s.checker.start()
        runCurrent()
        assertEquals(UploadsCheck(running = true), s.checker.state.value)
        gate.complete(Unit)
        runCurrent()

        assertEquals(ids(1, 1, 2), s.uploads.asked)
        assertEquals(UploadsCheck(), s.checker.state.value)
    }

    @Test
    fun `a background run after a cancel waits for the cancelled check to end`() = runTest {
        val inFlight = CompletableDeferred<Unit>()
        val s = setup(subscribed(1), allOk(1), inFlight = inFlight)
        val unconfined = UnconfinedTestDispatcher(testScheduler)
        val first = launch(unconfined) { s.checker.runInBackground() }
        runCurrent()

        first.cancel()
        val second = async(unconfined) { s.checker.runInBackground() }
        runCurrent()
        assertEquals(ids(1), s.uploads.asked)

        inFlight.complete(Unit)
        runCurrent()

        assertEquals(CheckOutcome.FINISHED, second.await())
        assertEquals(ids(1, 1), s.uploads.asked)
        assertEquals(UploadsCheck(), s.checker.state.value)
    }

    @Test
    fun `a tap while a background check runs starts no second check`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val s = setup(subscribed(1, 2), allOk(2), gate)

        launch { s.checker.runInBackground() }
        runCurrent()
        s.checker.start()
        s.checker.start()
        gate.complete(Unit)
        runCurrent()

        assertEquals(ids(1, 2), s.uploads.asked)
    }

    @Test
    fun `a stopped background check goes on where it stopped, then starts again`() = runTest {
        val hold = CompletableDeferred<Unit>()
        val s = setup(subscribed(1, 2, 3, 4, 5), allOk(5), gates = mapOf(id(3) to hold))

        val first = launch { s.checker.runInBackground() }
        runCurrent()
        first.cancel()
        runCurrent()
        assertEquals(place(2), s.progress.last)
        hold.complete(Unit)

        s.uploads.asked.clear()
        val second = async { s.checker.runInBackground() }
        runCurrent()
        assertEquals(CheckOutcome.FINISHED, second.await())
        assertEquals(ids(3, 4, 5), s.uploads.asked)
        assertEquals(null, s.progress.last)
        assertEquals("Uploads check goes on from=2", s.lines.first { "goes on" in it })

        s.uploads.asked.clear()
        launch { s.checker.runInBackground() }
        runCurrent()
        assertEquals(ids(1, 2, 3, 4, 5), s.uploads.asked)
    }

    @Test
    fun `a background check that fails goes on next time at the failed channel`() = runTest {
        val answers = allOk(5).toMutableMap()
        answers[id(4)] = failed(YouTubeError.NETWORK)
        val s = Setup(backgroundScope, flowOf(subscribed(1, 2, 3, 4, 5)), answers)

        launch { s.checker.runInBackground() }
        runCurrent()
        assertEquals(place(3), s.progress.last)

        answers[id(4)] = ok(4)
        s.uploads.asked.clear()
        launch { s.checker.runInBackground() }
        runCurrent()
        assertEquals(ids(4, 5), s.uploads.asked)
    }

    @Test
    fun `a check starts after the saved channel, or with the first`() {
        val channels = subscribed(1, 2, 3)

        assertEquals(0, startAfter(null, channels))
        assertEquals(0, startAfter(place(3), channels))
        assertEquals(2, startAfter(place(2), channels))
        // Not subscribed any more: its place in the name order counts.
        assertEquals(2, startAfter(CheckPlace(id(9), "Channel 2b"), channels))
        assertEquals(0, startAfter(CheckPlace(id(9), "Channel 4"), channels))
        assertEquals(0, startAfter(CheckPlace(id(9), "Channel 0"), channels))
    }

    @Test
    fun `the name order folds only ASCII case, then compares bytes, as SQLite's NOCASE`() {
        // SQLite's order: "apple", "Banana", "zebra", "\u00C9lan", whose first UTF-8 byte, 0xC3,
        // comes after every ASCII byte.
        val channels =
            listOf("apple", "Banana", "zebra", "\u00C9lan").mapIndexed { i, name ->
                SubscribedChannel(Channel(id(i + 1), name, emptyList(), ""), SUBSCRIBED_AT)
            }

        assertEquals(1, startAfter(CheckPlace(id(9), "APPLE pie"), channels))
        assertEquals(3, startAfter(CheckPlace(id(9), "zz"), channels))
        assertEquals(3, startAfter(CheckPlace(id(9), "\u00C9cu"), channels))
    }

    @Test
    fun `a background check after an unsubscribe goes on from its place`() = runTest {
        val gone = CheckPlace(id(9), "Channel 2b")
        val s = setup(subscribed(1, 2, 3, 4), allOk(4), progress = FakeProgress(last = gone))

        launch { s.checker.runInBackground() }
        runCurrent()

        assertEquals(ids(3, 4), s.uploads.asked)
    }

    @Test
    fun `a tap during a check that went on also asks for the channels before it`() = runTest {
        val hold = CompletableDeferred<Unit>()
        val s =
            setup(
                subscribed(1, 2, 3, 4, 5),
                allOk(5),
                progress = FakeProgress(last = place(2)),
                gates = mapOf(id(4) to hold),
            )

        launch { s.checker.runInBackground() }
        runCurrent()
        s.checker.start()
        hold.complete(Unit)
        runCurrent()

        assertEquals(ids(3, 4, 5, 1, 2), s.uploads.asked)
        assertEquals(ids(3, 4, 5), s.progress.saves)
        assertEquals(1, s.progress.clears)
        assertEquals(UploadsCheck(), s.checker.state.value)
    }

    @Test
    fun `a tap after a check that went on chose its end starts a check of its own`() = runTest {
        val clearGate = CompletableDeferred<Unit>()
        val s =
            setup(
                subscribed(1, 2, 3),
                allOk(3),
                progress = FakeProgress(last = place(1), clearGate = clearGate),
            )

        val background = async { s.checker.runInBackground() }
        runCurrent()
        assertEquals(ids(2, 3), s.uploads.asked)
        s.checker.start()
        runCurrent()
        clearGate.complete(Unit)
        runCurrent()

        assertEquals(CheckOutcome.FINISHED, background.await())
        assertEquals(ids(2, 3, 1, 2, 3), s.uploads.asked)
        assertEquals(UploadsCheck(), s.checker.state.value)
    }

    @Test
    fun `a tapped check asks for every channel and saves no progress`() = runTest {
        val s = setup(subscribed(1, 2, 3), allOk(3), progress = FakeProgress(last = place(1)))

        s.checker.start()
        runCurrent()

        assertEquals(ids(1, 2, 3), s.uploads.asked)
        assertEquals(emptyList(), s.progress.saves)
        assertEquals(1, s.progress.clears)
    }

    @Test
    fun `a tapped check that stops early leaves the progress`() = runTest {
        val s =
            setup(
                subscribed(1, 2, 3),
                mapOf(id(1) to ok(1), id(2) to failed(YouTubeError.NETWORK)),
                progress = FakeProgress(last = place(1)),
            )

        s.checker.start()
        runCurrent()

        assertEquals(place(1), s.progress.last)
        assertEquals(0, s.progress.clears)
    }

    @Test
    fun `a moved channel's progress is its new ID`() = runTest {
        val s =
            setup(subscribed(1, 2), mapOf(id(1) to ok(9), id(2) to failed(YouTubeError.NETWORK)))

        launch { s.checker.runInBackground() }
        runCurrent()

        assertEquals(ids(9), s.progress.saves)
        assertEquals(place(9), s.progress.last)
    }

    @Test
    fun `a progress file that fails counts as none and logs once`() = runTest {
        val s = setup(subscribed(1, 2, 3), allOk(3), progress = FakeProgress(fails = true))

        val outcome = async { s.checker.runInBackground() }
        runCurrent()

        assertEquals(CheckOutcome.FINISHED, outcome.await())
        assertEquals(ids(1, 2, 3), s.uploads.asked)
        assertEquals(1, s.lines.count { it.startsWith("Check progress not kept") })
    }
}

/** The check keeps each saved channel's picture, as the subscriptions spec says. */
@OptIn(ExperimentalCoroutinesApi::class)
class CheckPicturesTest {
    @Test
    fun `the check cleans up before its first request, and keeps each saved channel's picture`() =
        runTest {
            val pictures = CheckedPictures()
            val s = setup(subscribed(1, 2), allOk(2), pictures = pictures)

            s.checker.runInBackground()

            assertEquals(1, pictures.cleanUps)
            assertEquals(ids(1, 2), pictures.kept)
            assertEquals(
                listOf(
                    "cleanUp after asked=0 writes=0 progress=0",
                    // Each keep comes after its channel's save and its progress.
                    "keep ${id(1).value} after asked=1 writes=1 progress=1",
                    "keep ${id(2).value} after asked=2 writes=2 progress=2",
                ),
                pictures.events,
            )
        }

    @Test
    fun `a skipped channel, and channels after a stop, have no picture asked for`() = runTest {
        val pictures = CheckedPictures()
        val s =
            setup(
                subscribed(1, 2, 3, 4),
                mapOf(
                    id(1) to ok(1),
                    id(2) to failed(YouTubeError.CHANNEL_CLOSED),
                    id(3) to failed(YouTubeError.NETWORK),
                ),
                pictures = pictures,
            )

        s.checker.start()
        runCurrent()

        assertEquals(ids(1), pictures.kept)
    }

    @Test
    fun `a moved channel's picture is kept under the ID YouTube answered for`() = runTest {
        val pictures = CheckedPictures()
        val s = setup(subscribed(1), mapOf(id(1) to ok(9)), pictures = pictures)

        s.checker.start()
        runCurrent()

        assertEquals(ids(9), pictures.kept)
    }

    @Test
    fun `an unreachable image host stops the check's later picture requests only`() = runTest {
        val pictures = CheckedPictures(mapOf(id(1) to PictureKeep.UNREACHABLE))
        val s = setup(subscribed(1, 2, 3), allOk(3), pictures = pictures)

        val outcome = s.checker.runInBackground()

        assertEquals(CheckOutcome.FINISHED, outcome)
        assertEquals(ids(1), pictures.kept)
        assertEquals(ids(1, 2, 3), s.uploads.asked)
        assertEquals(3, s.writes.size)
    }

    @Test
    fun `a refused picture doesn't stop the others`() = runTest {
        val pictures = CheckedPictures(mapOf(id(1) to PictureKeep.REFUSED))
        val s = setup(subscribed(1, 2, 3), allOk(3), pictures = pictures)

        assertEquals(CheckOutcome.FINISHED, s.checker.runInBackground())

        assertEquals(ids(1, 2, 3), pictures.kept)
    }

    @Test
    fun `the next check asks for pictures again after one couldn't reach the host`() = runTest {
        val pictures = CheckedPictures(mapOf(id(1) to PictureKeep.UNREACHABLE))
        val s = setup(subscribed(1, 2), allOk(2), pictures = pictures)

        s.checker.runInBackground()
        s.checker.runInBackground()

        assertEquals(ids(1, 1), pictures.kept)
    }

    @Test
    fun `saved pictures are counted in the log`() = runTest {
        val pictures =
            CheckedPictures(mapOf(id(1) to PictureKeep.SAVED, id(3) to PictureKeep.SAVED))
        val s = setup(subscribed(1, 2, 3), allOk(3), pictures = pictures)

        s.checker.start()
        runCurrent()

        assertEquals("Uploads check ended saved=3 moved=0 skipped=0 pictures=2", s.lines.last())
    }

    @Test
    fun `a run stopped during a picture request goes on after that channel`() = runTest {
        val hold = CompletableDeferred<Unit>()
        val pictures = CheckedPictures(gates = mapOf(id(2) to hold))
        val s = setup(subscribed(1, 2, 3), allOk(3), pictures = pictures)

        val caller = launch { s.checker.runInBackground() }
        runCurrent()
        caller.cancel()
        runCurrent()

        // The picture's request was cancelled, and nothing was asked for after it.
        assertEquals(ids(2), pictures.cancelled)
        assertEquals(ids(1, 2), pictures.kept)
        assertEquals(ids(1, 2), s.uploads.asked)
        assertEquals(place(2), s.progress.last)

        s.checker.runInBackground()

        assertEquals(ids(1, 2, 3), s.uploads.asked)
        assertEquals(ids(1, 2, 3), pictures.kept)
    }

    @Test
    fun `a picture keep that throws ends the check quietly, and the next run goes on after it`() =
        runTest {
            val pictures = CheckedPictures(throwsFor = setOf(id(1)))
            val s = setup(subscribed(1, 2, 3), allOk(3), pictures = pictures)

            // A database failure in the keep ends the check through its handler, as a failed
            // save does, after the channel's uploads and progress were kept.
            assertEquals(CheckOutcome.PHONE_FAILED, s.checker.runInBackground())
            assertEquals(ids(1), s.uploads.asked)
            assertEquals(place(1), s.progress.last)
            assertEquals(UploadsCheck(), s.checker.state.value)
            assertTrue(s.lines.any { it.startsWith("Uploads check failed on the phone") })

            assertEquals(CheckOutcome.FINISHED, s.checker.runInBackground())
            assertEquals(ids(1, 2, 3), s.uploads.asked)
        }
}
