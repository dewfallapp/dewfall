package io.github.dewfallapp.feature.channelpage.ui

import io.github.dewfallapp.core.data.channel.ChannelUploadsRepository
import io.github.dewfallapp.core.data.subscriptions.SubscribeWithUploads
import io.github.dewfallapp.core.data.subscriptions.SubscriptionsRepository
import io.github.dewfallapp.core.data.subtitles.SubtitleSearch
import io.github.dewfallapp.core.data.video.StoredVideosRepository
import io.github.dewfallapp.core.model.Channel
import io.github.dewfallapp.core.model.ChannelId
import io.github.dewfallapp.core.model.ChannelOverview
import io.github.dewfallapp.core.model.ChannelUploads
import io.github.dewfallapp.core.model.SubscribedChannel
import io.github.dewfallapp.core.model.SubtitleSearchResults
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.core.model.VideoSummary
import io.github.dewfallapp.core.model.YouTubeError
import io.github.dewfallapp.core.model.YouTubeResult
import io.github.dewfallapp.feature.channelpage.logic.ChannelIntent
import io.github.dewfallapp.feature.channelpage.logic.LoadArea
import io.github.dewfallapp.feature.channelpage.logic.Subscription
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

// Made-up IDs in a channel ID's form, never real channels'.
private val OPENED = ChannelId("UC" + "0".repeat(21) + "1")
private val MOVED_TO = ChannelId("UC" + "0".repeat(21) + "2")

private fun channel(id: ChannelId = OPENED) =
    Channel(id = id, name = "Kettle and Crumb", avatars = emptyList(), description = "")

private fun uploads(id: ChannelId = OPENED) =
    YouTubeResult.Success(ChannelUploads(channel(id), videos = emptyList()))

/** One load the fake repository got. It waits until the test completes its answer. */
private class FakeLoad(val channelId: ChannelId) {
    val answer = CompletableDeferred<YouTubeResult<ChannelUploads>>()
}

/** A repository whose loads wait for the test, so a test decides when each one finishes. */
private class FakeUploads : ChannelUploadsRepository {
    val loads = mutableListOf<FakeLoad>()

    override suspend fun latestUploads(channelId: ChannelId): YouTubeResult<ChannelUploads> {
        val load = FakeLoad(channelId).also { loads += it }
        return load.answer.await()
    }
}

/**
 * A repository that keeps subscriptions in memory, and records which channels each write was for.
 * Its flows answer at once, as Room's do once the query ran, unless the test holds a read in
 * [heldReads]. A read of an ID in [failingReads] throws at its next answer, as a Room query does
 * when the database can't be read, and an unsubscribe of an ID in [failingUnsubscribes] throws and
 * removes nothing.
 */
private class FakeSubscriptions : SubscriptionsRepository {
    val kept = MutableStateFlow<Map<ChannelId, SubscribedChannel>>(emptyMap())
    val subscribed = mutableListOf<Channel>()
    val unsubscribed = mutableListOf<ChannelId>()
    val read = mutableListOf<ChannelId>()

    /** Reads held back until the test completes them, by channel ID. */
    val heldReads = mutableMapOf<ChannelId, CompletableDeferred<Unit>>()
    val failingReads = mutableSetOf<ChannelId>()
    val failingUnsubscribes = mutableSetOf<ChannelId>()

    override fun subscribedChannels(): Flow<List<SubscribedChannel>> = kept.map {
        it.values.toList()
    }

    // The channel page never reads the Channels screen's list.
    override fun channelOverviews(): Flow<List<ChannelOverview>> = kept.map { channels ->
        channels.values.map { ChannelOverview(it, lastUpload = null) }
    }

    override fun subscribedChannel(channelId: ChannelId): Flow<SubscribedChannel?> {
        read += channelId
        val held = heldReads[channelId]
        return flow {
            held?.await()
            emitAll(
                kept.map {
                    check(channelId !in failingReads) { "The database can't be read" }
                    it[channelId]
                },
            )
        }
    }

    override fun isSubscribed(channelId: ChannelId): Flow<Boolean> = kept.map { channelId in it }

    override suspend fun subscribe(channel: Channel) {
        subscribed += channel
        kept.value +=
            channel.id to SubscribedChannel(channel, Instant.parse("2026-11-22T08:00:00Z"))
    }

    override suspend fun subscribeAll(channels: List<Channel>): Int =
        error("The channel page subscribes to one channel at a time")

    override suspend fun unsubscribe(channelId: ChannelId) {
        unsubscribed += channelId
        check(channelId !in failingUnsubscribes) { "The disk is full" }
        kept.value -= channelId
    }

    override suspend fun moveSubscription(from: ChannelId, to: Channel) = error("Not used")
}

/**
 * Records each save of uploads, with how many subscriptions [subscriptions] had kept by then, so a
 * test can check that a save on Subscribe comes after the subscription.
 */
private class FakeStoredVideos(private val subscriptions: FakeSubscriptions) :
    StoredVideosRepository {
    val saves = mutableListOf<Pair<ChannelUploads, Int>>()

    /** When true, each save throws, as a full disk would. */
    var fails = false

    override suspend fun saveUploads(uploads: ChannelUploads) {
        if (fails) error("Disk full")
        saves += uploads to subscriptions.subscribed.size
    }

    override fun inboxVideos(): Flow<List<VideoSummary>> = emptyFlow()
}

/**
 * Records each call, and does what the real one does with the two fakes: subscribe, then save. The
 * real one's own test covers that both finish after the caller is cancelled.
 */
private class FakeSubscribeWithUploads(
    private val subscriptions: FakeSubscriptions,
    private val storedVideos: FakeStoredVideos,
) : SubscribeWithUploads {
    val calls = mutableListOf<Pair<Channel, ChannelUploads?>>()

    override suspend fun subscribe(channel: Channel, uploads: ChannelUploads?) {
        calls += channel to uploads
        subscriptions.subscribe(channel)
        if (uploads != null) storedVideos.saveUploads(uploads)
    }
}

/**
 * Answers which videos have saved subtitles from [saved], or, when [fails], [saved]'s set and then
 * a throw. The page doesn't search.
 */
private class FakeSubtitleSearch : SubtitleSearch {
    val saved = MutableStateFlow<Set<VideoId>>(emptySet())
    var fails = false

    override suspend fun search(query: String): SubtitleSearchResults =
        error("The channel page doesn't search")

    override fun savedVideoIds(): Flow<Set<VideoId>> =
        if (fails) {
            flow {
                // The set first, so a test sees that the failure clears a set it showed.
                emit(saved.value)
                throw IllegalStateException("The database can't be read")
            }
        } else {
            saved
        }

    /** This screen doesn't read it. */
    override fun coveredVideoIds(): Flow<Set<VideoId>> = emptyFlow()
}

/**
 * Tests which loads the ViewModel starts, that their answers come back through the reducer, and
 * when it subscribes and saves the loaded uploads, that it follows which videos have saved
 * subtitles, and that a subscription read or write that throws doesn't crash it. The reducer's own
 * tests cover the rest.
 */
// setMain, resetMain and UnconfinedTestDispatcher are still marked experimental.
@OptIn(ExperimentalCoroutinesApi::class)
class ChannelViewModelTest {
    private val uploads = FakeUploads()
    private val subscriptions = FakeSubscriptions()
    private val storedVideos = FakeStoredVideos(subscriptions)
    private val subscribeWithUploads = FakeSubscribeWithUploads(subscriptions, storedVideos)
    private val subtitles = FakeSubtitleSearch()

    private fun viewModel() =
        ChannelViewModel(
            ChannelArgs(OPENED),
            uploads,
            subscriptions,
            storedVideos,
            subscribeWithUploads,
            subtitles,
        )

    @BeforeTest
    fun setUp() {
        // viewModelScope runs on Dispatchers.Main, which local tests don't have. An unconfined
        // dispatcher starts each load at once, so the test sees it running right after dispatch.
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `the page loads its channel once when it opens, and the answer shows`() = runTest {
        val viewModel = viewModel()

        assertEquals(listOf(OPENED), uploads.loads.map { it.channelId })
        uploads.loads.single().answer.complete(uploads())

        assertEquals(LoadArea.Loaded(1, emptyList()), viewModel.state.value.load)
        assertEquals(channel(), viewModel.state.value.shownChannel)
    }

    @Test
    fun `Try again after a failure loads once more`() = runTest {
        val viewModel = viewModel()
        uploads.loads.single().answer.complete(YouTubeResult.Failure(YouTubeError.NETWORK))

        viewModel.dispatch(ChannelIntent.TryAgain)
        viewModel.dispatch(ChannelIntent.TryAgain)

        assertEquals(2, uploads.loads.size)
        assertEquals(LoadArea.Loading(2), viewModel.state.value.load)
    }

    @Test
    fun `Try again with nothing to try sends nothing`() = runTest {
        val viewModel = viewModel()

        viewModel.dispatch(ChannelIntent.TryAgain)
        uploads.loads.single().answer.complete(YouTubeResult.Failure(YouTubeError.CHANNEL_CLOSED))
        viewModel.dispatch(ChannelIntent.TryAgain)

        assertEquals(1, uploads.loads.size)
    }

    @Test
    fun `Subscribe keeps the shown channel, and the card follows the database`() = runTest {
        val viewModel = viewModel()
        uploads.loads.single().answer.complete(uploads())
        assertEquals(Subscription.NotSubscribed, viewModel.state.value.subscription)

        viewModel.dispatch(ChannelIntent.Subscribe)

        assertEquals(listOf(channel()), subscriptions.subscribed)
        assertEquals(Subscription.Subscribed(channel()), viewModel.state.value.subscription)
    }

    @Test
    fun `Subscribe does nothing before the card shows, or while subscribed`() = runTest {
        val viewModel = viewModel()
        viewModel.dispatch(ChannelIntent.Subscribe)
        uploads.loads.single().answer.complete(uploads())
        viewModel.dispatch(ChannelIntent.Subscribe)
        viewModel.dispatch(ChannelIntent.Subscribe)

        assertEquals(listOf(channel()), subscriptions.subscribed)
    }

    @Test
    fun `Unsubscribe removes the subscription only after the dialog`() = runTest {
        subscriptions.subscribe(channel())
        subscriptions.subscribed.clear()
        val viewModel = viewModel()
        uploads.loads.single().answer.complete(uploads())

        viewModel.dispatch(ChannelIntent.UnsubscribeTapped)
        assertEquals(emptyList(), subscriptions.unsubscribed)
        viewModel.dispatch(ChannelIntent.UnsubscribeCancelled)
        assertEquals(emptyList(), subscriptions.unsubscribed)

        viewModel.dispatch(ChannelIntent.UnsubscribeTapped)
        viewModel.dispatch(ChannelIntent.UnsubscribeConfirmed)

        assertEquals(listOf(OPENED), subscriptions.unsubscribed)
        assertEquals(Subscription.NotSubscribed, viewModel.state.value.subscription)
    }

    @Test
    fun `offline, a followed channel can be unsubscribed and subscribed again`() = runTest {
        subscriptions.subscribe(channel())
        subscriptions.subscribed.clear()
        val viewModel = viewModel()
        uploads.loads.single().answer.complete(YouTubeResult.Failure(YouTubeError.NETWORK))

        viewModel.dispatch(ChannelIntent.UnsubscribeTapped)
        viewModel.dispatch(ChannelIntent.UnsubscribeConfirmed)
        viewModel.dispatch(ChannelIntent.Subscribe)

        assertEquals(listOf(OPENED), subscriptions.unsubscribed)
        assertEquals(listOf(channel()), subscriptions.subscribed)
        assertIs<Subscription.Subscribed>(viewModel.state.value.subscription)
    }

    @Test
    fun `a redirect reads the new ID too, and Unsubscribe removes the old subscription`() =
        runTest {
            subscriptions.subscribe(channel(OPENED))
            subscriptions.subscribed.clear()
            val viewModel = viewModel()

            uploads.loads.single().answer.complete(uploads(MOVED_TO))

            assertEquals(setOf(OPENED, MOVED_TO), subscriptions.read.toSet())
            assertEquals(
                Subscription.Subscribed(channel(OPENED)),
                viewModel.state.value.subscription,
            )
            viewModel.dispatch(ChannelIntent.UnsubscribeTapped)
            viewModel.dispatch(ChannelIntent.UnsubscribeConfirmed)

            assertEquals(listOf(OPENED), subscriptions.unsubscribed)
            assertEquals(Subscription.NotSubscribed, viewModel.state.value.subscription)
        }

    @Test
    fun `after a redirect, Subscribe keeps the channel that YouTube answered for`() = runTest {
        val viewModel = viewModel()
        uploads.loads.single().answer.complete(uploads(MOVED_TO))

        viewModel.dispatch(ChannelIntent.Subscribe)

        assertEquals(listOf(channel(MOVED_TO)), subscriptions.subscribed)
    }

    @Test
    fun `Subscribe saves the shown uploads once, after the subscription is kept`() = runTest {
        val viewModel = viewModel()
        uploads.loads.single().answer.complete(uploads())

        viewModel.dispatch(ChannelIntent.Subscribe)

        assertEquals(listOf(uploads().value to 1), storedVideos.saves)
    }

    @Test
    fun `a subscribed channel's page saves its uploads when they load`() = runTest {
        subscriptions.subscribe(channel())
        viewModel()

        uploads.loads.single().answer.complete(uploads())

        assertEquals(listOf(uploads().value), storedVideos.saves.map { it.first })
    }

    @Test
    fun `uploads that loaded before the subscription was read are saved once it is`() = runTest {
        val viewModel = viewModel()
        uploads.loads.single().answer.complete(uploads())
        assertEquals(emptyList(), storedVideos.saves)

        subscriptions.subscribe(channel())

        assertIs<Subscription.Subscribed>(viewModel.state.value.subscription)
        assertEquals(listOf(uploads().value), storedVideos.saves.map { it.first })
    }

    @Test
    fun `each load of a subscribed channel's page is saved once`() = runTest {
        subscriptions.subscribe(channel())
        val viewModel = viewModel()
        uploads.loads.single().answer.complete(YouTubeResult.Failure(YouTubeError.NETWORK))
        assertEquals(emptyList(), storedVideos.saves)

        viewModel.dispatch(ChannelIntent.TryAgain)
        uploads.loads.last().answer.complete(uploads())
        // The database answers again for the same load, as Room does after any write.
        subscriptions.subscribe(channel(MOVED_TO))

        assertEquals(listOf(uploads().value), storedVideos.saves.map { it.first })
    }

    @Test
    fun `a channel that isn't subscribed is never saved`() = runTest {
        viewModel()
        uploads.loads.single().answer.complete(uploads())

        assertEquals(emptyList(), storedVideos.saves)
    }

    @Test
    fun `Subscribe offline saves nothing`() = runTest {
        subscriptions.subscribe(channel())
        subscriptions.subscribed.clear()
        val viewModel = viewModel()
        uploads.loads.single().answer.complete(YouTubeResult.Failure(YouTubeError.NETWORK))
        viewModel.dispatch(ChannelIntent.UnsubscribeTapped)
        viewModel.dispatch(ChannelIntent.UnsubscribeConfirmed)

        viewModel.dispatch(ChannelIntent.Subscribe)

        assertEquals(listOf(channel()), subscriptions.subscribed)
        assertEquals(emptyList(), storedVideos.saves)
    }

    @Test
    fun `Subscribe hands the shown channel and uploads to SubscribeWithUploads`() = runTest {
        val viewModel = viewModel()
        uploads.loads.single().answer.complete(uploads())

        viewModel.dispatch(ChannelIntent.Subscribe)

        assertEquals<List<Pair<Channel, ChannelUploads?>>>(
            listOf(channel() to uploads().value),
            subscribeWithUploads.calls,
        )
    }

    @Test
    fun `Subscribe with no uploads shown hands none`() = runTest {
        subscriptions.subscribe(channel())
        subscriptions.subscribed.clear()
        val viewModel = viewModel()
        uploads.loads.single().answer.complete(YouTubeResult.Failure(YouTubeError.NETWORK))
        viewModel.dispatch(ChannelIntent.UnsubscribeTapped)
        viewModel.dispatch(ChannelIntent.UnsubscribeConfirmed)

        viewModel.dispatch(ChannelIntent.Subscribe)

        assertEquals<List<Pair<Channel, ChannelUploads?>>>(
            listOf(channel() to null),
            subscribeWithUploads.calls,
        )
    }

    @Test
    fun `a subscription under a moved channel's old ID saves under the answered ID`() = runTest {
        subscriptions.subscribe(channel(OPENED))
        viewModel()

        uploads.loads.single().answer.complete(uploads(MOVED_TO))

        assertEquals(listOf(uploads(MOVED_TO).value), storedVideos.saves.map { it.first })
    }

    @Test
    fun `a save that throws changes nothing on the page`() = runTest {
        subscriptions.subscribe(channel())
        storedVideos.fails = true
        val viewModel = viewModel()

        uploads.loads.single().answer.complete(uploads())

        assertEquals(emptyList(), storedVideos.saves)
        assertIs<Subscription.Subscribed>(viewModel.state.value.subscription)
        assertIs<LoadArea.Loaded>(viewModel.state.value.load)
    }

    @Test
    fun `a subscribe with uploads that throws changes nothing on the page`() = runTest {
        val viewModel = viewModel()
        uploads.loads.single().answer.complete(uploads())
        storedVideos.fails = true

        viewModel.dispatch(ChannelIntent.Subscribe)

        assertEquals(listOf(channel()), subscriptions.subscribed)
        assertIs<Subscription.Subscribed>(viewModel.state.value.subscription)
    }

    @Test
    fun `a redirect's unknown card saves nothing, nor once it reads not subscribed`() = runTest {
        val held = CompletableDeferred<Unit>()
        subscriptions.heldReads[MOVED_TO] = held
        val viewModel = viewModel()

        uploads.loads.single().answer.complete(uploads(MOVED_TO))
        assertEquals(Subscription.Unknown, viewModel.state.value.subscription)
        assertEquals(emptyList(), storedVideos.saves)

        held.complete(Unit)

        assertEquals(Subscription.NotSubscribed, viewModel.state.value.subscription)
        assertEquals(emptyList(), storedVideos.saves)
    }

    @Test
    fun `a read of the subscription that throws shows no card, and the channel still loads`() =
        runTest {
            subscriptions.subscribe(channel())
            subscriptions.failingReads += OPENED
            val viewModel = viewModel()

            uploads.loads.single().answer.complete(uploads())

            assertEquals(Subscription.Unknown, viewModel.state.value.subscription)
            assertFalse(viewModel.state.value.showsCard)
            assertEquals(channel(), viewModel.state.value.shownChannel)
            assertEquals(LoadArea.Loaded(1, emptyList()), viewModel.state.value.load)
            assertEquals(emptyList(), storedVideos.saves)
        }

    @Test
    fun `a read that throws after an answer forgets it, closes the dialog and keeps the page`() =
        runTest {
            subscriptions.subscribe(channel())
            val viewModel = viewModel()
            uploads.loads.single().answer.complete(uploads())
            viewModel.dispatch(ChannelIntent.UnsubscribeTapped)
            val asking = viewModel.state.value
            assertTrue(asking.confirmingUnsubscribe)

            // A change of the table runs the query again, and this time it throws.
            subscriptions.failingReads += OPENED
            subscriptions.kept.value = emptyMap()

            assertEquals(
                asking.copy(reads = emptyMap(), confirmingUnsubscribe = false),
                viewModel.state.value,
            )
            assertEquals(emptyList(), subscriptions.unsubscribed)
        }

    @Test
    fun `when one of a moved channel's two reads throws, the page shows no card`() = runTest {
        subscriptions.subscribe(channel(OPENED))
        subscriptions.failingReads += MOVED_TO
        val viewModel = viewModel()

        uploads.loads.single().answer.complete(uploads(MOVED_TO))

        assertEquals(emptyMap(), viewModel.state.value.reads)
        assertFalse(viewModel.state.value.showsCard)
        assertEquals(channel(MOVED_TO), viewModel.state.value.shownChannel)
    }

    @Test
    fun `offline with a subscription that can't be read, the page shows only the failure`() =
        runTest {
            subscriptions.subscribe(channel())
            subscriptions.failingReads += OPENED
            val viewModel = viewModel()

            uploads.loads.single().answer.complete(YouTubeResult.Failure(YouTubeError.NETWORK))

            assertEquals(LoadArea.Failed(1, YouTubeError.NETWORK), viewModel.state.value.load)
            assertEquals(null, viewModel.state.value.shownChannel)
            assertFalse(viewModel.state.value.showsCard)
        }

    @Test
    fun `the next page reads the subscription again after a read that threw`() = runTest {
        subscriptions.subscribe(channel())
        subscriptions.failingReads += OPENED
        assertEquals(Subscription.Unknown, viewModel().state.value.subscription)

        subscriptions.failingReads.clear()

        assertEquals(Subscription.Subscribed(channel()), viewModel().state.value.subscription)
    }

    @Test
    fun `an unsubscribe that throws closes the dialog and changes nothing else`() = runTest {
        subscriptions.subscribe(channel())
        subscriptions.failingUnsubscribes += OPENED
        val viewModel = viewModel()
        uploads.loads.single().answer.complete(uploads())
        val before = viewModel.state.value

        viewModel.dispatch(ChannelIntent.UnsubscribeTapped)
        viewModel.dispatch(ChannelIntent.UnsubscribeConfirmed)

        assertEquals(listOf(OPENED), subscriptions.unsubscribed)
        assertEquals(before, viewModel.state.value)
        assertIs<Subscription.Subscribed>(before.subscription)
    }

    @Test
    fun `when one of a moved channel's two unsubscribes throws, a second tap finishes it`() =
        runTest {
            for (failing in listOf(OPENED, MOVED_TO)) {
                val other = if (failing == OPENED) MOVED_TO else OPENED
                subscriptions.subscribe(channel(OPENED))
                subscriptions.subscribe(channel(MOVED_TO))
                subscriptions.unsubscribed.clear()
                subscriptions.failingUnsubscribes += failing
                val viewModel = viewModel()
                uploads.loads.last().answer.complete(uploads(MOVED_TO))

                viewModel.dispatch(ChannelIntent.UnsubscribeTapped)
                viewModel.dispatch(ChannelIntent.UnsubscribeConfirmed)

                assertEquals(setOf(failing, other), subscriptions.unsubscribed.toSet())
                assertEquals(setOf(failing), subscriptions.kept.value.keys)
                assertEquals(
                    Subscription.Subscribed(channel(failing)),
                    viewModel.state.value.subscription,
                )

                subscriptions.failingUnsubscribes.clear()
                subscriptions.unsubscribed.clear()
                viewModel.dispatch(ChannelIntent.UnsubscribeTapped)
                viewModel.dispatch(ChannelIntent.UnsubscribeConfirmed)

                assertEquals(listOf(failing), subscriptions.unsubscribed)
                assertEquals(Subscription.NotSubscribed, viewModel.state.value.subscription)
            }
        }

    @Test
    fun `the page follows the videos with saved subtitles`() = runTest {
        val viewModel = viewModel()
        assertEquals(emptySet(), viewModel.state.value.savedSubtitleIds)

        subtitles.saved.value = setOf(SAVED_VIDEO)
        assertEquals(setOf(SAVED_VIDEO), viewModel.state.value.savedSubtitleIds)

        subtitles.saved.value = emptySet()
        assertEquals(emptySet(), viewModel.state.value.savedSubtitleIds)
    }

    @Test
    fun `a read of the saved subtitles that throws shows no mark and the page as it was`() =
        runTest {
            subtitles.saved.value = setOf(SAVED_VIDEO)
            subtitles.fails = true
            val viewModel = viewModel()
            uploads.loads.single().answer.complete(uploads())

            assertEquals(emptySet(), viewModel.state.value.savedSubtitleIds)
            assertEquals(LoadArea.Loaded(1, emptyList()), viewModel.state.value.load)
        }
}

private val SAVED_VIDEO = VideoId("aaaaaaaaaa1")
