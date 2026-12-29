package io.github.dewfallapp.feature.subtitlesearch.ui

import io.github.dewfallapp.core.data.connection.ConnectionState
import io.github.dewfallapp.core.data.connection.PhoneConnection
import io.github.dewfallapp.core.data.subtitles.SubtitleExcerpts
import io.github.dewfallapp.core.logging.LogLevel
import io.github.dewfallapp.core.logging.LogWriter
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.SubtitleExcerpt
import io.github.dewfallapp.core.model.SubtitleExcerptLine
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.feature.subtitlesearch.logic.SubtitleTextContent
import java.io.IOException
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

private const val ID = "aqz-KE-bpKQ"
private const val LINE = "The light from a star"

private val EXCERPT =
    SubtitleExcerpt(
        "Starlight",
        "Orbit Hour",
        null,
        listOf(SubtitleExcerptLine(7, 12.minutes, LINE)),
    )

/** Answers with [excerpt], or throws while [fail]. It counts its reads, and how many run now. */
private class FakeExcerpts : SubtitleExcerpts {
    val excerpt = MutableStateFlow<SubtitleExcerpt?>(EXCERPT)
    var fail = false
    var reads = 0
    var running = 0
    val asked = mutableListOf<Pair<VideoId, Long>>()

    override fun around(videoId: VideoId, lineId: Long): Flow<SubtitleExcerpt?> = flow {
        asked += videoId to lineId
        reads++
        if (fail) throw IOException("disk I/O error near $LINE of $ID")
        running++
        try {
            excerpt.collect { emit(it) }
        } finally {
            running--
        }
    }
}

private class FakeConnection : PhoneConnection {
    val state = MutableStateFlow(ConnectionState.NONE)
    var fail = false

    override fun current(): ConnectionState = error("The screen follows the changes")

    override fun changes(): Flow<ConnectionState> = flow {
        if (fail) throw SecurityException("Too many NetworkRequests filed")
        state.collect { emit(it) }
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class SubtitleTextViewModelTest {
    private val excerpts = FakeExcerpts()
    private val connection = FakeConnection()
    private val logLines = mutableListOf<String>()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel() =
        SubtitleTextViewModel(
            SubtitleTextArgs(VideoId(ID), 7, 12.minutes, listOf(4..8)),
            excerpts,
            connection,
            Logger(LogWriter { _, _, text -> logLines += text }, LogLevel.DEBUG),
        )

    private fun TestScope.show(viewModel: SubtitleTextViewModel) =
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            viewModel.state.collect {}
        }

    @Test
    fun `it shows the lines of its match and follows them until they go`() = runTest {
        val viewModel = viewModel()
        show(viewModel)

        assertEquals(listOf(VideoId(ID) to 7L), excerpts.asked)
        assertEquals(SubtitleTextContent.Lines(EXCERPT), viewModel.state.value.content)
        assertEquals(12.minutes, viewModel.state.value.start)
        assertEquals(listOf(4..8), viewModel.state.value.matches)

        excerpts.excerpt.value = null
        assertEquals(SubtitleTextContent.Gone, viewModel.state.value.content)
    }

    @Test
    fun `any network counts, confirmed or not, and the lines stay`() = runTest {
        val viewModel = viewModel()
        show(viewModel)
        assertEquals(false, viewModel.state.value.hasNetwork)

        for (network in listOf(ConnectionState.UNCONFIRMED, ConnectionState.CONFIRMED)) {
            connection.state.value = network
            assertEquals(true, viewModel.state.value.hasNetwork, "$network")
            assertEquals(SubtitleTextContent.Lines(EXCERPT), viewModel.state.value.content)
        }

        connection.state.value = ConnectionState.NONE
        assertEquals(false, viewModel.state.value.hasNetwork)
    }

    @Test
    fun `a connection that can't be read offers to play, and the lines show`() = runTest {
        connection.fail = true
        val viewModel = viewModel()
        show(viewModel)

        assertEquals(true, viewModel.state.value.hasNetwork)
        assertEquals(SubtitleTextContent.Lines(EXCERPT), viewModel.state.value.content)
    }

    @Test
    fun `a failed read says so, logs no user data, and keeps following the network`() = runTest {
        excerpts.fail = true
        val viewModel = viewModel()
        show(viewModel)

        assertEquals(SubtitleTextContent.Failed, viewModel.state.value.content)
        assertEquals(1, logLines.size)
        for (secret in listOf(LINE, ID, "disk I/O", "Starlight", "Orbit Hour")) {
            assertFalse(secret in logLines.single(), "The log line holds user data")
        }

        connection.state.value = ConnectionState.UNCONFIRMED
        assertEquals(true, viewModel.state.value.hasNetwork)
    }

    @Test
    fun `after a failed read it reads again when it shows again, however soon`() = runTest {
        excerpts.fail = true
        val viewModel = viewModel()
        val shown = show(viewModel)
        assertEquals(1, excerpts.reads)

        excerpts.fail = false
        shown.cancel()
        runCurrent()
        assertEquals(1, excerpts.reads, "It read while it didn't show")
        advanceTimeBy(1_000)
        show(viewModel)
        runCurrent()

        assertEquals(2, excerpts.reads)
        assertEquals(SubtitleTextContent.Lines(EXCERPT), viewModel.state.value.content)
    }

    @Test
    fun `it reads only while it shows and a little after`() = runTest {
        val viewModel = viewModel()
        assertEquals(0, excerpts.reads)

        val shown = show(viewModel)
        shown.cancel()
        advanceTimeBy(STOP_TIMEOUT_MS - 1)
        runCurrent()
        assertEquals(1, excerpts.running)
        advanceTimeBy(2)
        runCurrent()
        assertEquals(0, excerpts.running)

        show(viewModel)
        runCurrent()
        assertTrue(excerpts.reads == 2 && excerpts.running == 1)
    }
}
