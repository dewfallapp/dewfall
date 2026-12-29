package io.github.dewfallapp.feature.player.ui

import androidx.lifecycle.SavedStateHandle
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.feature.player.logic.PlayerIntent
import io.github.dewfallapp.feature.player.logic.SavedKeep
import io.github.dewfallapp.feature.player.logic.SavedWatch
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/**
 * The Keep chip's side of the ViewModel: it follows the video's mark, and the chip's taps keep the
 * video or clear its mark, whose answers come back through the reducer. See
 * openspec/specs/player/spec.md.
 */
// setMain, resetMain and UnconfinedTestDispatcher are still marked experimental.
@OptIn(ExperimentalCoroutinesApi::class)
class PlayerKeepTest {
    private val watchStates = FakeWatchStates()
    private val keptVideos = FakeKeptVideos()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun newViewModel() =
        PlayerViewModel(
            PlayerArgs(VIDEO),
            FakeRepository(),
            watchStates,
            keptVideos,
            FakeDownloads(),
            FakeSubtitles(),
            FakeConnection(),
            SavedStateHandle(),
        )

    @Test
    fun `the chip follows the database's mark of the screen's video`() = runTest {
        val viewModel = newViewModel()
        assertEquals(SavedKeep.Known(kept = false), viewModel.state.value.kept)

        keptVideos.kept.value = setOf(VideoId("bbbbbbbbbbb"))
        assertEquals(SavedKeep.Known(kept = false), viewModel.state.value.kept)

        keptVideos.kept.value = setOf(VIDEO)
        assertEquals(SavedKeep.Known(kept = true), viewModel.state.value.kept)
    }

    @Test
    fun `the chip's taps keep the video and clear its mark, and the answer comes back`() = runTest {
        val viewModel = newViewModel()

        viewModel.dispatch(PlayerIntent.Keep)
        assertEquals(SavedKeep.Known(kept = true), viewModel.state.value.kept)

        viewModel.dispatch(PlayerIntent.ClearKeep)
        assertEquals(SavedKeep.Known(kept = false), viewModel.state.value.kept)
        assertEquals(listOf("keep ${VIDEO.value}", "clear ${VIDEO.value}"), keptVideos.writes)
    }

    @Test
    fun `keeping leaves the watched mark alone`() = runTest {
        val viewModel = newViewModel()

        viewModel.dispatch(PlayerIntent.Keep)

        assertEquals(SavedWatch.Known(watched = false), viewModel.state.value.saved)
        assertEquals(emptyList(), watchStates.marks)
    }

    @Test
    fun `a mark that can't be read leaves the Keep chip hidden and the watched chip shown`() =
        runTest {
            keptVideos.failReads = true

            val viewModel = newViewModel()

            assertEquals(SavedKeep.Unreadable, viewModel.state.value.kept)
            assertEquals(SavedWatch.Known(watched = false), viewModel.state.value.saved)
        }

    @Test
    fun `a mark the database can't write changes nothing and doesn't crash`() = runTest {
        val viewModel = newViewModel()
        keptVideos.failWrites = true

        viewModel.dispatch(PlayerIntent.Keep)

        assertEquals(listOf("keep ${VIDEO.value}"), keptVideos.writes)
        assertEquals(SavedKeep.Known(kept = false), viewModel.state.value.kept)
    }
}
