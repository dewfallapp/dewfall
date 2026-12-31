package io.github.dewfallapp.feature.inbox.ui

import io.github.dewfallapp.core.model.SubscribedChannel
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.feature.inbox.logic.InboxContent
import io.github.dewfallapp.feature.inbox.logic.InboxGroup
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** Tests how the inbox's ViewModel follows which videos have saved subtitles. */
// setMain, resetMain, UnconfinedTestDispatcher and runCurrent are still marked experimental.
@OptIn(ExperimentalCoroutinesApi::class)
class InboxSubtitlesViewModelTest {
    private val subscriptions = FakeSubscriptions()
    private val storedVideos = FakeStoredVideos()
    private val checker = FakeChecker()
    private val downloads = FakeDownloads()
    private val subtitles = FakeSubtitleSearch()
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
        InboxViewModel(subscriptions, storedVideos, checker, downloads, subtitles, connection)

    @Test
    fun `a shown inbox follows the videos with saved subtitles`() = runTest {
        val viewModel = viewModel()
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()
        assertEquals(emptySet(), viewModel.state.value.savedSubtitleIds)

        subtitles.saved.value = setOf(VIDEO.id, OTHER_VIDEO)
        runCurrent()
        assertEquals(setOf(VIDEO.id, OTHER_VIDEO), viewModel.state.value.savedSubtitleIds)

        subtitles.saved.value = setOf(OTHER_VIDEO)
        runCurrent()
        assertEquals(setOf(OTHER_VIDEO), viewModel.state.value.savedSubtitleIds)
    }

    @Test
    fun `a read that throws shows no mark and the inbox as it was`() = runTest {
        subtitles.saved.value = setOf(VIDEO.id)
        subtitles.fails = true
        val viewModel = viewModel()
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()

        assertEquals(emptySet(), viewModel.state.value.savedSubtitleIds)
        assertEquals(
            InboxContent.Videos(
                listOf(InboxGroup(KETTLE.id, KETTLE.name, emptyList(), listOf(VIDEO))),
            ),
            viewModel.state.value.content,
        )
    }
}

private val OTHER_VIDEO = VideoId("bbbbbbbbbb1")
