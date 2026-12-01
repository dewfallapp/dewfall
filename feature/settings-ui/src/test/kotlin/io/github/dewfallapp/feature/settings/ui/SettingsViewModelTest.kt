package io.github.dewfallapp.feature.settings.ui

import io.github.dewfallapp.core.data.storage.StorageLimitRepository
import io.github.dewfallapp.core.model.StorageLimit
import io.github.dewfallapp.feature.settings.logic.SettingsIntent
import io.github.dewfallapp.feature.settings.logic.SettingsState
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/**
 * A repository whose limit the test sets, which counts its writes and can refuse them, as a full
 * disk does: the repository then logs and keeps the stored limit, as its own tests show.
 */
private class FakeLimits(initial: StorageLimit) : StorageLimitRepository {
    val stored = MutableStateFlow(initial)
    val writes = mutableListOf<StorageLimit>()
    var refuseWrites = false

    override val limit: Flow<StorageLimit> = stored

    override val limitForDownloads: Flow<StorageLimit?> = stored

    override suspend fun set(limit: StorageLimit) {
        writes += limit
        if (!refuseWrites) stored.value = limit
    }
}

/**
 * Tests the work SettingsViewModel runs: the read of the limit while the screen shows, and the one
 * write of a choice. The reducer's own tests cover the state changes.
 */
// setMain, resetMain, UnconfinedTestDispatcher and runCurrent are still marked experimental.
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {
    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `nothing is read while the screen doesn't show`() = runTest {
        val viewModel = SettingsViewModel(FakeLimits(StorageLimit.GB_20))
        runCurrent()

        assertEquals(SettingsState(), viewModel.state.value)
    }

    @Test
    fun `the stored limit fills the row`() = runTest {
        val viewModel = SettingsViewModel(FakeLimits(StorageLimit.GB_20))

        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()

        assertEquals(StorageLimit.GB_20, viewModel.state.value.limit)
    }

    @Test
    fun `a new stored limit updates the row`() = runTest {
        val limits = FakeLimits(StorageLimit.GB_10)
        val viewModel = SettingsViewModel(limits)
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()

        limits.stored.value = StorageLimit.GB_50
        runCurrent()

        assertEquals(StorageLimit.GB_50, viewModel.state.value.limit)
    }

    @Test
    fun `a choice closes the dialog, is saved once, and shows once the phone holds it`() = runTest {
        val limits = FakeLimits(StorageLimit.GB_10)
        val viewModel = SettingsViewModel(limits)
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()

        viewModel.dispatch(SettingsIntent.OpenLimit)
        viewModel.dispatch(SettingsIntent.ChooseLimit(StorageLimit.GB_5))
        runCurrent()

        assertEquals(listOf(StorageLimit.GB_5), limits.writes)
        assertEquals(
            SettingsState(limit = StorageLimit.GB_5, choosing = false),
            viewModel.state.value,
        )
    }

    @Test
    fun `a choice that can't be saved leaves the row as the phone holds it`() = runTest {
        val limits = FakeLimits(StorageLimit.GB_10)
        limits.refuseWrites = true
        val viewModel = SettingsViewModel(limits)
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()

        viewModel.dispatch(SettingsIntent.OpenLimit)
        viewModel.dispatch(SettingsIntent.ChooseLimit(StorageLimit.GB_50))
        runCurrent()

        assertEquals(
            SettingsState(limit = StorageLimit.GB_10, choosing = false),
            viewModel.state.value,
        )
    }

    @Test
    fun `cancelling saves nothing`() = runTest {
        val limits = FakeLimits(StorageLimit.GB_10)
        val viewModel = SettingsViewModel(limits)
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()

        viewModel.dispatch(SettingsIntent.OpenLimit)
        viewModel.dispatch(SettingsIntent.CloseLimit)

        assertEquals(emptyList(), limits.writes)
        assertEquals(
            SettingsState(limit = StorageLimit.GB_10, choosing = false),
            viewModel.state.value,
        )
    }
}
