package io.github.dewfallapp.feature.inbox.ui

import io.github.dewfallapp.core.model.SubscribedChannel
import io.github.dewfallapp.core.model.Thumbnail
import io.github.dewfallapp.core.model.UploadsCheck
import io.github.dewfallapp.core.model.UploadsCheckFailure
import io.github.dewfallapp.feature.inbox.logic.InboxContent
import io.github.dewfallapp.feature.inbox.logic.InboxGroup
import io.github.dewfallapp.feature.inbox.logic.InboxIntent
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/**
 * Tests that the ViewModel turns the two reads into the inbox's state, and reads only while its
 * state has a collector, and for 5 seconds after. The reducer's own tests cover the grouping.
 */
// setMain, resetMain, UnconfinedTestDispatcher, runCurrent and advanceTimeBy are still marked
// experimental.
@OptIn(ExperimentalCoroutinesApi::class)
class InboxViewModelTest {
    private val subscriptions = FakeSubscriptions()
    private val storedVideos = FakeStoredVideos()
    private val checker = FakeChecker()
    private val downloads = FakeDownloads()
    private val subtitles = FakeSubtitleSearch()
    private val connection = FakeConnection()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun readers() =
        subscriptions.channels.subscriptionCount.value + storedVideos.inbox.subscriptionCount.value

    @Test
    fun `nothing is read while nothing shows the state`() = runTest {
        val viewModel =
            InboxViewModel(subscriptions, storedVideos, checker, downloads, subtitles, connection)
        runCurrent()

        assertEquals(0, readers())
        assertNull(viewModel.state.value.content)
    }

    @Test
    fun `a shown inbox turns the reads into its content`() = runTest {
        val viewModel =
            InboxViewModel(subscriptions, storedVideos, checker, downloads, subtitles, connection)
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()
        assertEquals(InboxContent.NoChannels, viewModel.state.value.content)

        subscriptions.channels.value = listOf(SubscribedChannel(KETTLE, SUBSCRIBED_AT))
        runCurrent()
        assertEquals(InboxContent.CaughtUp(1), viewModel.state.value.content)

        storedVideos.inbox.value = listOf(VIDEO)
        runCurrent()
        assertEquals(
            InboxContent.Videos(
                listOf(InboxGroup(KETTLE.id, KETTLE.name, emptyList(), listOf(VIDEO))),
            ),
            viewModel.state.value.content,
        )
    }

    @Test
    fun `a saved avatar reaches the channel's card when it changes`() = runTest {
        val viewModel =
            InboxViewModel(subscriptions, storedVideos, checker, downloads, subtitles, connection)
        backgroundScope.launch { viewModel.state.collect {} }
        subscriptions.channels.value = listOf(SubscribedChannel(KETTLE, SUBSCRIBED_AT))
        storedVideos.inbox.value = listOf(VIDEO)
        runCurrent()

        val avatars =
            listOf(Thumbnail("https://images.example.invalid/kettle.jpg", width = 88, height = 88))
        subscriptions.channels.value =
            listOf(SubscribedChannel(KETTLE.copy(avatars = avatars), SUBSCRIBED_AT))
        runCurrent()

        assertEquals(
            InboxContent.Videos(listOf(InboxGroup(KETTLE.id, KETTLE.name, avatars, listOf(VIDEO)))),
            viewModel.state.value.content,
        )
    }

    @Test
    fun `a saved picture reaches the channel's card when a check saves it`() = runTest {
        val viewModel =
            InboxViewModel(subscriptions, storedVideos, checker, downloads, subtitles, connection)
        backgroundScope.launch { viewModel.state.collect {} }
        subscriptions.channels.value = listOf(SubscribedChannel(KETTLE, SUBSCRIBED_AT))
        storedVideos.inbox.value = listOf(VIDEO)
        runCurrent()

        val path = "/data/pictures/0b4f5c1e-7d2a-4f6b-9c3d-2e1f0a9b8c7d"
        subscriptions.channels.value =
            listOf(SubscribedChannel(KETTLE, SUBSCRIBED_AT, savedPicture = path))
        runCurrent()

        val group = (viewModel.state.value.content as InboxContent.Videos).groups.single()
        assertEquals(path, group.channelSavedPicture)
        assertEquals(KETTLE.avatars, group.channelAvatars)
    }

    @Test
    fun `reading stops 5 seconds after the last collector leaves and starts again`() = runTest {
        val viewModel =
            InboxViewModel(subscriptions, storedVideos, checker, downloads, subtitles, connection)
        val shown = backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()
        assertEquals(2, readers())

        shown.cancel()
        advanceTimeBy(4_999)
        runCurrent()
        assertEquals(2, readers())
        advanceTimeBy(2)
        runCurrent()
        assertEquals(0, readers())

        storedVideos.inbox.value = listOf(VIDEO)
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()
        assertEquals(2, readers())
        assertEquals(
            InboxContent.Videos(
                listOf(InboxGroup(KETTLE.id, KETTLE.name, emptyList(), listOf(VIDEO))),
            ),
            viewModel.state.value.content,
        )
    }

    @Test
    fun `a collector that comes back within 5 seconds keeps the reads going`() = runTest {
        val viewModel =
            InboxViewModel(subscriptions, storedVideos, checker, downloads, subtitles, connection)
        val first = backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()

        first.cancel()
        advanceTimeBy(1_000)
        backgroundScope.launch { viewModel.state.collect {} }
        advanceTimeBy(10_000)
        runCurrent()

        assertEquals(2, readers())
        assertEquals(1, storedVideos.starts, "The read stopped and started again")
    }

    @Test
    fun `a read that throws shows unreadable instead of crashing`() = runTest {
        storedVideos.fails = true
        val viewModel =
            InboxViewModel(subscriptions, storedVideos, checker, downloads, subtitles, connection)
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()

        assertEquals(InboxContent.Unreadable, viewModel.state.value.content)
    }

    @Test
    fun `after a failed read, the inbox reads again when it shows again`() = runTest {
        storedVideos.fails = true
        val viewModel =
            InboxViewModel(subscriptions, storedVideos, checker, downloads, subtitles, connection)
        val shown = backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()
        shown.cancel()
        advanceTimeBy(5_001)
        runCurrent()

        storedVideos.fails = false
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()

        assertEquals(InboxContent.NoChannels, viewModel.state.value.content)
    }

    @Test
    fun `after a failed read, the inbox reads again when it shows again within 5 seconds`() =
        runTest {
            storedVideos.fails = true
            val viewModel =
                InboxViewModel(
                    subscriptions,
                    storedVideos,
                    checker,
                    downloads,
                    subtitles,
                    connection,
                )
            val shown = backgroundScope.launch { viewModel.state.collect {} }
            runCurrent()
            assertEquals(InboxContent.Unreadable, viewModel.state.value.content)

            shown.cancel()
            advanceTimeBy(1_000)
            runCurrent()
            storedVideos.fails = false
            backgroundScope.launch { viewModel.state.collect {} }
            runCurrent()

            assertEquals(InboxContent.NoChannels, viewModel.state.value.content)
        }

    @Test
    fun `check for new videos starts the app's check`() = runTest {
        val viewModel =
            InboxViewModel(subscriptions, storedVideos, checker, downloads, subtitles, connection)

        viewModel.dispatch(InboxIntent.CheckForNewVideos)

        assertEquals(1, checker.starts)
    }

    @Test
    fun `the check's state reaches the inbox only while it shows`() = runTest {
        val viewModel =
            InboxViewModel(subscriptions, storedVideos, checker, downloads, subtitles, connection)
        checker.state.value = UploadsCheck(running = true)
        runCurrent()
        assertEquals(0, checker.state.subscriptionCount.value)
        assertEquals(UploadsCheck(), viewModel.state.value.check)

        val shown = backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()
        assertEquals(UploadsCheck(running = true), viewModel.state.value.check)
        val offline = UploadsCheck(failure = UploadsCheckFailure.CANT_REACH_YOUTUBE)
        checker.state.value = offline
        runCurrent()
        assertEquals(offline, viewModel.state.value.check)

        shown.cancel()
        advanceTimeBy(5_001)
        runCurrent()
        assertEquals(0, checker.state.subscriptionCount.value)
    }

    @Test
    fun `a failed read still lets the check's state through`() = runTest {
        storedVideos.fails = true
        val viewModel =
            InboxViewModel(subscriptions, storedVideos, checker, downloads, subtitles, connection)
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()

        checker.state.value = UploadsCheck(running = true)
        runCurrent()

        assertEquals(InboxContent.Unreadable, viewModel.state.value.content)
        assertEquals(UploadsCheck(running = true), viewModel.state.value.check)
    }
}
