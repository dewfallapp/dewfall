package io.github.dewfallapp.feature.subtitlesearch.ui

import io.github.dewfallapp.core.data.download.DownloadsRepository
import io.github.dewfallapp.core.data.keep.KeptVideosRepository
import io.github.dewfallapp.core.data.subtitles.SubtitleSearch
import io.github.dewfallapp.core.logging.LogLevel
import io.github.dewfallapp.core.logging.LogWriter
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.Download
import io.github.dewfallapp.core.model.DownloadStatus
import io.github.dewfallapp.core.model.SpaceWait
import io.github.dewfallapp.core.model.SubtitleMoment
import io.github.dewfallapp.core.model.SubtitleSearchResults
import io.github.dewfallapp.core.model.SubtitleSearchVideo
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.core.model.VideoSummary
import io.github.dewfallapp.feature.subtitlesearch.logic.SubtitleResultsArea
import io.github.dewfallapp.feature.subtitlesearch.logic.SubtitleSearchIntent.QueryChanged
import io.github.dewfallapp.feature.subtitlesearch.logic.SubtitleSearchIntent.Submit
import java.io.IOException
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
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

private val LIGHT_VIDEO = VideoId("aqz-KE-bpKQ")
private val OTHER_VIDEO = VideoId("dQw4w9WgXcQ")

/** A made-up video with one made-up line that holds [query]. */
private fun foundFor(query: String) =
    SubtitleSearchResults(
        videos =
            listOf(
                SubtitleSearchVideo(
                    videoId = LIGHT_VIDEO,
                    title = "A title",
                    channelId = null,
                    channelName = null,
                    duration = null,
                    thumbnails = emptyList(),
                    watchedAt = Instant.parse("2026-12-10T12:00:00Z"),
                    moments =
                        listOf(
                            SubtitleMoment(1, 3.seconds, 5.seconds, "the $query", listOf(4..6)),
                        ),
                ),
            ),
        hasMore = false,
    )

/**
 * A search that records each query, and answers from [answers] when it holds one for the query, or
 * waits for [gates]' deferred for it. [covered] is the set of watched videos with saved subtitles,
 * or, when [failCovered], [covered]'s set and then a throw.
 */
internal class FakeSubtitleSearch : SubtitleSearch {
    val queries = mutableListOf<String>()
    val gates = mutableMapOf<String, CompletableDeferred<SubtitleSearchResults>>()
    var failSearch = false
    val covered = MutableStateFlow<Set<VideoId>>(emptySet())
    var failCovered = false

    override suspend fun search(query: String): SubtitleSearchResults {
        queries += query
        if (failSearch) throw IOException("disk I/O error near $query")
        return gates[query]?.await() ?: foundFor(query)
    }

    override fun savedVideoIds(): Flow<Set<VideoId>> = error("The screen shows no mark")

    override fun coveredVideoIds(): Flow<Set<VideoId>> =
        if (failCovered) {
            flow {
                emit(covered.value)
                throw IOException("The database can't be read")
            }
        } else {
            covered
        }
}

internal class FakeDownloads : DownloadsRepository {
    val statuses = MutableStateFlow<Map<VideoId, DownloadStatus>>(emptyMap())

    override fun statuses(): Flow<Map<VideoId, DownloadStatus>> = statuses

    override fun status(videoId: VideoId): Flow<DownloadStatus> = error("Not read here")

    override fun bytesInUse(): Flow<Long> = error("Not read here")

    override suspend fun download(video: VideoSummary) = error("Not written here")

    override suspend fun pause(videoId: VideoId) = error("Not written here")

    override fun savedVideo(videoId: VideoId): Flow<VideoSummary?> = error("Not read here")

    override fun downloads(): Flow<List<Download>> = error("Not read here")

    override suspend fun remove(videoId: VideoId) = error("Not written here")

    override fun spaceWait(): Flow<SpaceWait?> = error("Not read here")
}

internal class FakeKept : KeptVideosRepository {
    val ids = MutableStateFlow<Set<VideoId>>(emptySet())

    override fun isKept(videoId: VideoId): Flow<Boolean> = error("Not read here")

    override fun keptIds(): Flow<Set<VideoId>> = ids

    override suspend fun keep(videoId: VideoId) = error("Not written here")

    override suspend fun clear(videoId: VideoId) = error("Not written here")
}

@OptIn(ExperimentalCoroutinesApi::class)
class SubtitleSearchViewModelTest {
    private val search = FakeSubtitleSearch()
    private val downloads = FakeDownloads()
    private val kept = FakeKept()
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
        SubtitleSearchViewModel(
            subtitles = search,
            downloads = downloads,
            keptVideos = kept,
            connection = FakeTapConnection(),
            playableDownloads = { error("No moment is tapped here") },
            logger = Logger(LogWriter { _, _, text -> logLines += text }, LogLevel.DEBUG),
        )

    /** Collects the state, as a shown screen does, until the test ends or the job is cancelled. */
    private fun TestScope.show(viewModel: SubtitleSearchViewModel) = backgroundScope.launch {
        viewModel.state.collect {}
    }

    @Test
    fun `typing searches once the user stops for 300 ms`() = runTest {
        val viewModel = viewModel()
        show(viewModel)

        viewModel.dispatch(QueryChanged("light"))
        advanceTimeBy(TYPING_PAUSE_MS - 1)
        runCurrent()
        assertEquals(emptyList(), search.queries)

        advanceTimeBy(2)
        runCurrent()
        assertEquals(listOf("light"), search.queries)
        assertIs<SubtitleResultsArea.Results>(viewModel.state.value.results)
    }

    @Test
    fun `typing on before the pause ends searches only the latest text`() = runTest {
        val viewModel = viewModel()
        show(viewModel)

        viewModel.dispatch(QueryChanged("lig"))
        advanceTimeBy(TYPING_PAUSE_MS / 2)
        viewModel.dispatch(QueryChanged("light"))
        advanceTimeBy(TYPING_PAUSE_MS + 1)
        runCurrent()

        assertEquals(listOf("light"), search.queries)
    }

    @Test
    fun `the search key searches at once`() = runTest {
        val viewModel = viewModel()
        show(viewModel)

        viewModel.dispatch(QueryChanged("light"))
        viewModel.dispatch(Submit)
        runCurrent()

        assertEquals(listOf("light"), search.queries)
        advanceTimeBy(TYPING_PAUSE_MS * 2)
        runCurrent()
        assertEquals(listOf("light"), search.queries)
    }

    @Test
    fun `a newer search cancels an older one that still runs`() = runTest {
        val slow = CompletableDeferred<SubtitleSearchResults>()
        search.gates["lig"] = slow
        val viewModel = viewModel()
        show(viewModel)

        viewModel.dispatch(QueryChanged("lig"))
        viewModel.dispatch(Submit)
        runCurrent()
        viewModel.dispatch(QueryChanged("light"))
        viewModel.dispatch(Submit)
        runCurrent()
        slow.complete(foundFor("lig"))
        runCurrent()

        assertEquals(listOf("lig", "light"), search.queries)
        val results = assertIs<SubtitleResultsArea.Results>(viewModel.state.value.results)
        assertEquals("light", results.query)
    }

    @Test
    fun `the same text again starts no search`() = runTest {
        val viewModel = viewModel()
        show(viewModel)
        viewModel.dispatch(QueryChanged("light"))
        viewModel.dispatch(Submit)
        runCurrent()

        viewModel.dispatch(QueryChanged("light"))
        advanceTimeBy(TYPING_PAUSE_MS * 2)
        runCurrent()

        assertEquals(listOf("light"), search.queries)
    }

    @Test
    fun `an empty field cancels the running search`() = runTest {
        search.gates["light"] = CompletableDeferred()
        val viewModel = viewModel()
        show(viewModel)
        viewModel.dispatch(QueryChanged("light"))
        viewModel.dispatch(Submit)
        runCurrent()

        viewModel.dispatch(QueryChanged(""))
        search.gates.getValue("light").complete(foundFor("light"))
        runCurrent()

        assertEquals(SubtitleResultsArea.BeforeSearch, viewModel.state.value.results)
    }

    @Test
    fun `a failure shows the error and logs neither the query nor the error's message`() = runTest {
        search.failSearch = true
        val viewModel = viewModel()
        show(viewModel)

        viewModel.dispatch(QueryChanged("starlight"))
        viewModel.dispatch(Submit)
        runCurrent()

        assertEquals(SubtitleResultsArea.Failed, viewModel.state.value.results)
        assertTrue(logLines.isNotEmpty())
        assertFalse(logLines.any { "starlight" in it || "disk I/O" in it })
    }

    @Test
    fun `the count follows the covered videos`() = runTest {
        val viewModel = viewModel()
        show(viewModel)
        runCurrent()
        assertEquals(0, viewModel.state.value.coveredCount)

        search.covered.value = setOf(LIGHT_VIDEO, OTHER_VIDEO)
        runCurrent()

        assertEquals(2, viewModel.state.value.coveredCount)
    }

    @Test
    fun `a change of the covered videos searches the text again at once`() = runTest {
        search.covered.value = setOf(LIGHT_VIDEO)
        val viewModel = viewModel()
        show(viewModel)
        viewModel.dispatch(QueryChanged("light"))
        viewModel.dispatch(Submit)
        runCurrent()

        search.covered.value = setOf(LIGHT_VIDEO, OTHER_VIDEO)
        runCurrent()

        assertEquals(listOf("light", "light"), search.queries)
    }

    @Test
    fun `the first covered set searches nothing`() = runTest {
        val viewModel = viewModel()
        viewModel.dispatch(QueryChanged("light"))
        viewModel.dispatch(Submit)
        runCurrent()

        show(viewModel)
        runCurrent()

        assertEquals(listOf("light"), search.queries)
    }

    @Test
    fun `a read of the covered videos that throws hides the count, and searching still works`() =
        runTest {
            search.covered.value = setOf(LIGHT_VIDEO)
            search.failCovered = true
            val viewModel = viewModel()
            show(viewModel)

            viewModel.dispatch(QueryChanged("lighthouse"))
            viewModel.dispatch(Submit)
            runCurrent()

            assertNull(viewModel.state.value.coveredCount)
            assertEquals(listOf("lighthouse"), search.queries)
        }

    @Test
    fun `a set that changed while the reads were stopped searches again once they start`() =
        runTest {
            search.covered.value = setOf(LIGHT_VIDEO)
            val viewModel = viewModel()
            val shown = show(viewModel)
            viewModel.dispatch(QueryChanged("light"))
            viewModel.dispatch(Submit)
            runCurrent()

            // Another screen covers it for longer than the reads go on, and a video is marked
            // unwatched there.
            shown.cancel()
            advanceTimeBy(STOP_TIMEOUT_MS + 1_000)
            runCurrent()
            search.covered.value = emptySet()
            runCurrent()
            assertEquals(listOf("light"), search.queries)

            show(viewModel)
            runCurrent()

            assertEquals(listOf("light", "light"), search.queries)
            assertEquals(0, viewModel.state.value.coveredCount)
        }

    @Test
    fun `an unchanged set after the reads start again searches nothing`() = runTest {
        search.covered.value = setOf(LIGHT_VIDEO)
        val viewModel = viewModel()
        val shown = show(viewModel)
        viewModel.dispatch(QueryChanged("light"))
        viewModel.dispatch(Submit)
        runCurrent()

        shown.cancel()
        advanceTimeBy(STOP_TIMEOUT_MS + 1_000)
        runCurrent()
        show(viewModel)
        runCurrent()

        assertEquals(listOf("light"), search.queries)
    }

    @Test
    fun `a set after a read that threw is compared with the set before it`() = runTest {
        search.covered.value = setOf(LIGHT_VIDEO)
        val viewModel = viewModel()
        val shown = show(viewModel)
        viewModel.dispatch(QueryChanged("light"))
        viewModel.dispatch(Submit)
        runCurrent()

        // The reads stop, start again with a read that throws, then stop and start once more.
        shown.cancel()
        advanceTimeBy(STOP_TIMEOUT_MS + 1_000)
        search.failCovered = true
        val failing = show(viewModel)
        runCurrent()
        assertNull(viewModel.state.value.coveredCount)
        failing.cancel()
        advanceTimeBy(STOP_TIMEOUT_MS + 1_000)
        search.failCovered = false
        show(viewModel)
        runCurrent()

        assertEquals(1, viewModel.state.value.coveredCount)
        assertEquals(listOf("light"), search.queries)
    }

    @Test
    fun `the cards follow download statuses and kept videos`() = runTest {
        val viewModel = viewModel()
        show(viewModel)
        downloads.statuses.value = mapOf(LIGHT_VIDEO to DownloadStatus.Downloaded(bytes = 1))
        kept.ids.value = setOf(LIGHT_VIDEO)
        runCurrent()

        assertEquals(
            DownloadStatus.Downloaded(bytes = 1),
            viewModel.state.value.downloadOf(LIGHT_VIDEO),
        )
        assertEquals(setOf(LIGHT_VIDEO), viewModel.state.value.keptIds)
    }
}
