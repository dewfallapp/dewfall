package io.github.dewfallapp.feature.downloads.ui

import io.github.dewfallapp.core.data.download.DownloadsRepository
import io.github.dewfallapp.core.data.keep.KeptVideosRepository
import io.github.dewfallapp.core.data.storage.StorageLimitRepository
import io.github.dewfallapp.core.data.subtitles.SubtitleSearch
import io.github.dewfallapp.core.model.ChannelId
import io.github.dewfallapp.core.model.Download
import io.github.dewfallapp.core.model.DownloadProgress
import io.github.dewfallapp.core.model.DownloadStatus
import io.github.dewfallapp.core.model.SpaceRoom
import io.github.dewfallapp.core.model.SpaceWait
import io.github.dewfallapp.core.model.StorageLimit
import io.github.dewfallapp.core.model.SubtitleSearchResults
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.core.model.VideoKind
import io.github.dewfallapp.core.model.VideoSummary
import io.github.dewfallapp.feature.downloads.logic.BytesInUse
import io.github.dewfallapp.feature.downloads.logic.DownloadsEffect
import io.github.dewfallapp.feature.downloads.logic.DownloadsIntent
import io.github.dewfallapp.feature.downloads.logic.DownloadsList
import io.github.dewfallapp.feature.downloads.logic.KeptMarks
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

private val MONDAY = Instant.parse("2026-11-23T09:00:00Z")

private val VIDEO =
    VideoSummary(
        id = VideoId("aaaaaaaaaaa"),
        title = "Wild yeasts and the first week of a sourdough starter",
        channelId = ChannelId("UCaaaaaaaaaaaaaaaaaaaaaa"),
        channelName = "Kettle and Crumb",
        duration = null,
        published = null,
        thumbnails = emptyList(),
        kind = VideoKind.VIDEO,
    )

private val WAITING =
    Download(VIDEO, DownloadStatus.Waiting(DownloadProgress(0, null)), MONDAY, finishedAt = null)

/** The downloads the test sets, and a record of the writes. */
private class FakeDownloads : DownloadsRepository {
    val downloads = MutableStateFlow<List<Download>>(emptyList())
    val bytesInUse = MutableStateFlow(0L)
    val spaceWait = MutableStateFlow<SpaceWait?>(null)
    val writes = mutableListOf<String>()

    /** When true, the read of the wait for space throws, as a damaged database would. */
    var failSpaceWait = false

    /** When true, the read throws, as a damaged database would. */
    var failReads = false

    /** When true, the read of the space throws, as a damaged database would. */
    var failBytesInUse = false

    /** When true, every write throws, as a full disk would. */
    var failWrites = false

    override fun downloads(): Flow<List<Download>> =
        if (failReads) flow { throw IllegalStateException("Damaged database") } else downloads

    override fun bytesInUse(): Flow<Long> =
        if (failBytesInUse) flow { throw IllegalStateException("Damaged database") } else bytesInUse

    override fun savedVideo(videoId: VideoId): Flow<VideoSummary?> =
        error("The Downloads screen lists every download")

    override suspend fun pause(videoId: VideoId) {
        writes += "pause ${videoId.value}"
        check(!failWrites) { "The disk is full" }
    }

    override suspend fun download(video: VideoSummary) {
        writes += "download ${video.id.value}"
        check(!failWrites) { "The disk is full" }
    }

    override suspend fun remove(videoId: VideoId) {
        writes += "remove ${videoId.value}"
        check(!failWrites) { "The disk is full" }
    }

    override fun spaceWait(): Flow<SpaceWait?> =
        if (failSpaceWait) flow { throw IllegalStateException("Damaged database") } else spaceWait

    override fun statuses() = error("The Downloads screen reads the downloads")

    override fun status(videoId: VideoId) = error("The Downloads screen reads the downloads")
}

/** The kept videos the test sets. The Downloads screen only reads them. */
private class FakeKeptVideos : KeptVideosRepository {
    val ids = MutableStateFlow<Set<VideoId>>(emptySet())

    /** When true, the read throws, as a damaged database would. */
    var failReads = false

    override fun keptIds(): Flow<Set<VideoId>> =
        if (failReads) flow { throw IllegalStateException("Damaged database") } else ids

    override fun isKept(videoId: VideoId): Flow<Boolean> =
        error("The Downloads screen reads every mark")

    override suspend fun keep(videoId: VideoId) = error("The Downloads screen keeps nothing")

    override suspend fun clear(videoId: VideoId) = error("The Downloads screen clears nothing")
}

/**
 * Answers which videos have saved subtitles from [saved], or, when [failReads], [saved]'s set and
 * then a throw. The Downloads screen doesn't search.
 */
private class FakeSubtitleSearch : SubtitleSearch {
    val saved = MutableStateFlow<Set<VideoId>>(emptySet())
    var failReads = false

    override suspend fun search(query: String): SubtitleSearchResults =
        error("The Downloads screen doesn't search")

    override fun savedVideoIds(): Flow<Set<VideoId>> =
        if (failReads) {
            flow {
                // The set first, so a test sees that the failure clears a set it showed.
                emit(saved.value)
                throw IllegalStateException("Damaged database")
            }
        } else {
            saved
        }

    /** This screen doesn't read it. */
    override fun coveredVideoIds(): Flow<Set<VideoId>> = emptyFlow()
}

/**
 * Tests that the ViewModel turns the read into the screen's state, reads only while its state has a
 * collector, and runs each tap's write. The reducer's own tests cover the lists.
 */
// setMain, resetMain, UnconfinedTestDispatcher, runCurrent and advanceTimeBy are still marked
// experimental.
@OptIn(ExperimentalCoroutinesApi::class)
class DownloadsViewModelTest {
    private val repository = FakeDownloads()
    private val kept = FakeKeptVideos()
    private val limits = FakeLimits()
    private val subtitles = FakeSubtitleSearch()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun readers() = repository.downloads.subscriptionCount.value

    private fun spaceReaders() = repository.bytesInUse.subscriptionCount.value

    private fun effects(viewModel: DownloadsViewModel) =
        viewModel.pendingEffects.value.map { it.effect }

    @Test
    fun `nothing is read while nothing shows the state`() = runTest {
        val viewModel = DownloadsViewModel(repository, kept, limits, subtitles)
        runCurrent()

        assertEquals(0, readers())
        assertEquals(DownloadsList.Loading, viewModel.state.value.list)
    }

    @Test
    fun `a shown screen turns each read into its list`() = runTest {
        val viewModel = DownloadsViewModel(repository, kept, limits, subtitles)
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()
        assertEquals(DownloadsList.NoDownloads, viewModel.state.value.list)

        repository.downloads.value = listOf(WAITING)
        runCurrent()
        assertEquals(DownloadsList.Shown(listOf(WAITING), emptyList()), viewModel.state.value.list)
    }

    @Test
    fun `reading stops 5 seconds after the last collector leaves`() = runTest {
        val viewModel = DownloadsViewModel(repository, kept, limits, subtitles)
        val shown = backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()
        assertEquals(1, readers())

        shown.cancel()
        advanceTimeBy(5_001)
        runCurrent()

        assertEquals(0, readers())
    }

    @Test
    fun `a read that throws shows unreadable, and the screen reads again when it shows again`() =
        runTest {
            repository.failReads = true
            val viewModel = DownloadsViewModel(repository, kept, limits, subtitles)
            val shown = backgroundScope.launch { viewModel.state.collect {} }
            runCurrent()
            assertEquals(DownloadsList.Unreadable, viewModel.state.value.list)
            shown.cancel()
            advanceTimeBy(1_000)
            runCurrent()

            repository.failReads = false
            repository.downloads.value = listOf(WAITING)
            backgroundScope.launch { viewModel.state.collect {} }
            runCurrent()

            assertEquals(
                DownloadsList.Shown(listOf(WAITING), emptyList()),
                viewModel.state.value.list,
            )
        }

    @Test
    fun `each tap runs its write`() = runTest {
        val viewModel = DownloadsViewModel(repository, kept, limits, subtitles)

        viewModel.dispatch(DownloadsIntent.Pause(VIDEO.id))
        viewModel.dispatch(DownloadsIntent.Resume(VIDEO))
        viewModel.dispatch(DownloadsIntent.Remove(VIDEO.id, finished = false))
        runCurrent()

        assertEquals(
            listOf("pause aaaaaaaaaaa", "download aaaaaaaaaaa", "remove aaaaaaaaaaa"),
            repository.writes,
        )
    }

    @Test
    fun `removing a finished download says so once it is gone, and a cancel says nothing`() =
        runTest {
            val viewModel = DownloadsViewModel(repository, kept, limits, subtitles)

            viewModel.dispatch(DownloadsIntent.Remove(VIDEO.id, finished = false))
            runCurrent()
            assertEquals(emptyList(), effects(viewModel))

            viewModel.dispatch(DownloadsIntent.Remove(VIDEO.id, finished = true))
            runCurrent()
            assertEquals(listOf(DownloadsEffect.ShowRemoved), effects(viewModel))

            viewModel.effectHandled(viewModel.pendingEffects.value.single().id)
            assertEquals(emptyList(), effects(viewModel))
        }

    @Test
    fun `a write that throws changes nothing and says nothing`() = runTest {
        repository.failWrites = true
        val viewModel = DownloadsViewModel(repository, kept, limits, subtitles)
        backgroundScope.launch { viewModel.state.collect {} }
        repository.downloads.value = listOf(WAITING)
        runCurrent()
        val before = viewModel.state.value

        viewModel.dispatch(DownloadsIntent.Pause(VIDEO.id))
        viewModel.dispatch(DownloadsIntent.Resume(VIDEO))
        viewModel.dispatch(DownloadsIntent.Remove(VIDEO.id, finished = true))
        runCurrent()

        assertEquals(before, viewModel.state.value)
        assertEquals(emptyList(), effects(viewModel))
        assertEquals(3, repository.writes.size)
    }

    @Test
    fun `a shown screen follows the space downloads take`() = runTest {
        val viewModel = DownloadsViewModel(repository, kept, limits, subtitles)
        assertEquals(BytesInUse.Reading, viewModel.state.value.bytesInUse)
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()
        assertEquals(BytesInUse.Read(0), viewModel.state.value.bytesInUse)

        repository.bytesInUse.value = 3_600
        runCurrent()
        assertEquals(BytesInUse.Read(3_600), viewModel.state.value.bytesInUse)
    }

    @Test
    fun `a shown screen follows the wait for space, and a read that throws shows none`() = runTest {
        val wait = SpaceWait(videos = 2, SpaceRoom.BelowLimit(StorageLimit.GB_10))
        val viewModel = DownloadsViewModel(repository, kept, limits, subtitles)
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()
        assertEquals(null, viewModel.state.value.spaceWait)

        repository.spaceWait.value = wait
        runCurrent()
        assertEquals(wait, viewModel.state.value.spaceWait)

        repository.failSpaceWait = true
        val failing = DownloadsViewModel(repository, kept, limits, subtitles)
        backgroundScope.launch { failing.state.collect {} }
        runCurrent()
        assertEquals(null, failing.state.value.spaceWait)
    }

    @Test
    fun `the space is read only while the state has a collector`() = runTest {
        val viewModel = DownloadsViewModel(repository, kept, limits, subtitles)
        runCurrent()
        assertEquals(0, spaceReaders())

        val shown = backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()
        assertEquals(1, spaceReaders())

        shown.cancel()
        advanceTimeBy(5_001)
        runCurrent()
        assertEquals(0, spaceReaders())

        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()
        assertEquals(1, spaceReaders())
    }

    @Test
    fun `a read of the space that throws shows no amount and leaves the list`() = runTest {
        repository.failBytesInUse = true
        repository.downloads.value = listOf(WAITING)
        val viewModel = DownloadsViewModel(repository, kept, limits, subtitles)
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()

        assertEquals(BytesInUse.Unreadable, viewModel.state.value.bytesInUse)
        assertEquals(DownloadsList.Shown(listOf(WAITING), emptyList()), viewModel.state.value.list)
        assertEquals(1, readers())
    }

    @Test
    fun `after a failed read of the wait for space, a screen that shows again reads it again`() =
        runTest {
            repository.failSpaceWait = true
            val viewModel = DownloadsViewModel(repository, kept, limits, subtitles)
            val shown = backgroundScope.launch { viewModel.state.collect {} }
            runCurrent()
            assertEquals(null, viewModel.state.value.spaceWait)
            shown.cancel()
            advanceTimeBy(1_000)
            runCurrent()

            val wait = SpaceWait(videos = 2, SpaceRoom.BelowLimit(StorageLimit.GB_10))
            repository.failSpaceWait = false
            repository.spaceWait.value = wait
            backgroundScope.launch { viewModel.state.collect {} }
            runCurrent()

            assertEquals(wait, viewModel.state.value.spaceWait)
        }

    @Test
    fun `after a failed read of the space, a screen that shows again reads it again`() = runTest {
        repository.failBytesInUse = true
        val viewModel = DownloadsViewModel(repository, kept, limits, subtitles)
        val shown = backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()
        assertEquals(BytesInUse.Unreadable, viewModel.state.value.bytesInUse)
        shown.cancel()
        advanceTimeBy(1_000)
        runCurrent()

        repository.failBytesInUse = false
        repository.bytesInUse.value = 420
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()

        assertEquals(BytesInUse.Read(420), viewModel.state.value.bytesInUse)
    }

    @Test
    fun `a shown screen follows the kept videos, only while it shows`() = runTest {
        val viewModel = DownloadsViewModel(repository, kept, limits, subtitles)
        runCurrent()
        assertEquals(KeptMarks.Reading, viewModel.state.value.kept)
        assertEquals(0, kept.ids.subscriptionCount.value)

        val shown = backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()
        assertEquals(KeptMarks.Read(emptySet()), viewModel.state.value.kept)

        kept.ids.value = setOf(VIDEO.id)
        runCurrent()
        assertEquals(KeptMarks.Read(setOf(VIDEO.id)), viewModel.state.value.kept)

        shown.cancel()
        advanceTimeBy(5_001)
        runCurrent()
        assertEquals(0, kept.ids.subscriptionCount.value)
    }

    @Test
    fun `a read of the marks that throws shows no badge and leaves the list and the space`() =
        runTest {
            kept.failReads = true
            repository.downloads.value = listOf(WAITING)
            repository.bytesInUse.value = 420
            val viewModel = DownloadsViewModel(repository, kept, limits, subtitles)
            backgroundScope.launch { viewModel.state.collect {} }
            runCurrent()

            assertEquals(KeptMarks.Unreadable, viewModel.state.value.kept)
            assertEquals(
                DownloadsList.Shown(listOf(WAITING), emptyList()),
                viewModel.state.value.list,
            )
            assertEquals(BytesInUse.Read(420), viewModel.state.value.bytesInUse)
        }

    @Test
    fun `after a failed read of the marks, a screen that shows again reads them again`() = runTest {
        kept.failReads = true
        val viewModel = DownloadsViewModel(repository, kept, limits, subtitles)
        val shown = backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()
        assertEquals(KeptMarks.Unreadable, viewModel.state.value.kept)
        shown.cancel()
        advanceTimeBy(1_000)
        runCurrent()

        kept.failReads = false
        kept.ids.value = setOf(VIDEO.id)
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()

        assertEquals(KeptMarks.Read(setOf(VIDEO.id)), viewModel.state.value.kept)
    }

    @Test
    fun `a shown screen follows the videos with saved subtitles, only while it shows`() = runTest {
        val viewModel = DownloadsViewModel(repository, kept, limits, subtitles)
        runCurrent()
        assertEquals(0, subtitles.saved.subscriptionCount.value)

        val shown = backgroundScope.launch { viewModel.state.collect {} }
        subtitles.saved.value = setOf(VIDEO.id)
        runCurrent()
        assertEquals(setOf(VIDEO.id), viewModel.state.value.savedSubtitleIds)

        subtitles.saved.value = emptySet()
        runCurrent()
        assertEquals(emptySet(), viewModel.state.value.savedSubtitleIds)

        shown.cancel()
        advanceTimeBy(5_001)
        runCurrent()
        assertEquals(0, subtitles.saved.subscriptionCount.value)
    }

    @Test
    fun `a read of the saved subtitles that throws shows no mark and leaves the list`() = runTest {
        subtitles.saved.value = setOf(WAITING.video.id)
        subtitles.failReads = true
        repository.downloads.value = listOf(WAITING)
        val viewModel = DownloadsViewModel(repository, kept, limits, subtitles)
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()

        assertEquals(emptySet(), viewModel.state.value.savedSubtitleIds)
        assertEquals(DownloadsList.Shown(listOf(WAITING), emptyList()), viewModel.state.value.list)
    }

    @Test
    fun `a shown screen reads the storage limit and follows it`() = runTest {
        val viewModel = DownloadsViewModel(repository, kept, limits, subtitles)
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()
        assertEquals(StorageLimit.GB_10, viewModel.state.value.limit)

        limits.stored.value = StorageLimit.GB_20
        runCurrent()
        assertEquals(StorageLimit.GB_20, viewModel.state.value.limit)
    }
}

/** A storage limit the test sets. */
private class FakeLimits : StorageLimitRepository {
    val stored = MutableStateFlow(StorageLimit.DEFAULT)

    override val limit: Flow<StorageLimit> = stored

    override val limitForDownloads: Flow<StorageLimit?> = stored

    override suspend fun set(limit: StorageLimit) {
        stored.value = limit
    }
}
