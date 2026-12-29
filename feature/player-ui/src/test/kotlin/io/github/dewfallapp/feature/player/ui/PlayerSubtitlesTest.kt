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
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/**
 * The "CC" badge's side of the ViewModel: it follows whether the phone keeps the video's saved
 * subtitles, and a read that fails only hides the badge. See openspec/specs/player/spec.md.
 */
// setMain, resetMain and UnconfinedTestDispatcher are still marked experimental.
@OptIn(ExperimentalCoroutinesApi::class)
class PlayerSubtitlesTest {
    private val subtitles = FakeSubtitles()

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
            FakeWatchStates(),
            FakeKeptVideos(),
            FakeDownloads(),
            subtitles,
            FakeConnection(),
            SavedStateHandle(),
        )

    @Test
    fun `subtitles saved before the screen opened show at once`() = runTest {
        subtitles.saved.value = setOf(VIDEO)

        assertTrue(newViewModel().state.value.subtitlesSaved)
    }

    @Test
    fun `the badge follows subtitles saved and deleted while the screen exists`() = runTest {
        val viewModel = newViewModel()
        assertFalse(viewModel.state.value.subtitlesSaved)

        subtitles.saved.value = setOf(VIDEO)
        assertTrue(viewModel.state.value.subtitlesSaved)

        subtitles.saved.value = emptySet()
        assertFalse(viewModel.state.value.subtitlesSaved)
    }

    @Test
    fun `another video's subtitles don't count`() = runTest {
        val viewModel = newViewModel()

        subtitles.saved.value = setOf(VideoId("bbbbbbbbbbb"))

        assertFalse(viewModel.state.value.subtitlesSaved)
    }

    @Test
    fun `a read that fails at once shows no badge and leaves the chips alone`() = runTest {
        subtitles.saved.value = null

        val viewModel = newViewModel()

        assertFalse(viewModel.state.value.subtitlesSaved)
        assertChipsWork(viewModel)
    }

    @Test
    fun `a read that fails after an answer takes the badge away and leaves the chips alone`() =
        runTest {
            subtitles.saved.value = setOf(VIDEO)
            val viewModel = newViewModel()
            assertTrue(viewModel.state.value.subtitlesSaved)

            subtitles.saved.value = null

            assertFalse(viewModel.state.value.subtitlesSaved)
            assertChipsWork(viewModel)
        }

    private fun assertChipsWork(viewModel: PlayerViewModel) {
        assertEquals(SavedWatch.Known(watched = false), viewModel.state.value.saved)
        viewModel.dispatch(PlayerIntent.Keep)
        assertEquals(SavedKeep.Known(kept = true), viewModel.state.value.kept)
    }
}
