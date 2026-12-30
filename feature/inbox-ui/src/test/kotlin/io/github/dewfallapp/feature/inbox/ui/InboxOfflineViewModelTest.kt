package io.github.dewfallapp.feature.inbox.ui

import io.github.dewfallapp.core.data.connection.ConnectionState
import io.github.dewfallapp.core.model.SubscribedChannel
import io.github.dewfallapp.feature.inbox.logic.InboxContent
import io.github.dewfallapp.feature.inbox.logic.InboxGroup
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** Tests when the inbox's ViewModel says that the phone is offline. */
// setMain, resetMain, UnconfinedTestDispatcher, runCurrent and advanceTimeBy are still marked
// experimental.
@OptIn(ExperimentalCoroutinesApi::class)
class InboxOfflineViewModelTest {
    private val subscriptions = FakeSubscriptions()
    private val storedVideos = FakeStoredVideos()
    private val connection = FakeConnection()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        subscriptions.channels.value = listOf(SubscribedChannel(KETTLE, SUBSCRIBED_AT))
        storedVideos.inbox.value = listOf(VIDEO)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel() =
        InboxViewModel(
            subscriptions,
            storedVideos,
            FakeChecker(),
            FakeDownloads(),
            FakeSubtitleSearch(),
            connection,
        )

    @Test
    fun `an inbox opened offline says so at once`() = runTest {
        connection.state.value = ConnectionState.NONE
        val viewModel = viewModel()
        assertFalse(viewModel.state.value.offline)

        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()

        assertTrue(viewModel.state.value.offline)
    }

    @Test
    fun `a lost network counts once it has lasted a second, and one that returns at once`() =
        runTest {
            val viewModel = viewModel()
            backgroundScope.launch { viewModel.state.collect {} }
            runCurrent()

            connection.state.value = ConnectionState.NONE
            advanceTimeBy(OFFLINE_AFTER_MS)
            assertFalse(viewModel.state.value.offline)
            runCurrent()
            assertTrue(viewModel.state.value.offline)

            connection.state.value = ConnectionState.UNCONFIRMED
            runCurrent()
            assertFalse(viewModel.state.value.offline)
        }

    @Test
    fun `a gap of less than a second between two networks never shows`() = runTest {
        val viewModel = viewModel()
        val seen = mutableListOf<Boolean>()
        backgroundScope.launch { viewModel.state.collect { seen += it.offline } }
        runCurrent()

        connection.state.value = ConnectionState.NONE
        advanceTimeBy(OFFLINE_AFTER_MS - 1)
        connection.state.value = ConnectionState.UNCONFIRMED
        advanceTimeBy(2 * OFFLINE_AFTER_MS)

        assertEquals(setOf(false), seen.toSet())
    }

    @Test
    fun `a network that Android hasn't confirmed counts as online`() = runTest {
        connection.state.value = ConnectionState.UNCONFIRMED
        val viewModel = viewModel()
        backgroundScope.launch { viewModel.state.collect {} }
        advanceTimeBy(2 * OFFLINE_AFTER_MS)

        assertFalse(viewModel.state.value.offline)
    }

    @Test
    fun `a read that throws counts as online and leaves the inbox as it was`() = runTest {
        connection.state.value = ConnectionState.NONE
        connection.fails = true
        val viewModel = viewModel()
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()

        assertFalse(viewModel.state.value.offline)
        assertEquals(
            InboxContent.Videos(
                listOf(InboxGroup(KETTLE.id, KETTLE.name, emptyList(), listOf(VIDEO))),
            ),
            viewModel.state.value.content,
        )
    }

    @Test
    fun `the connection is read only while the inbox shows, and its first answer counts at once`() =
        runTest {
            val viewModel = viewModel()
            val shown = backgroundScope.launch { viewModel.state.collect {} }
            runCurrent()
            assertEquals(1, connection.state.subscriptionCount.value)

            shown.cancel()
            advanceTimeBy(5_001)
            runCurrent()
            assertEquals(0, connection.state.subscriptionCount.value)
            connection.state.value = ConnectionState.NONE
            advanceTimeBy(2 * OFFLINE_AFTER_MS)
            assertFalse(viewModel.state.value.offline)

            backgroundScope.launch { viewModel.state.collect {} }
            runCurrent()
            assertTrue(viewModel.state.value.offline)
        }
}
