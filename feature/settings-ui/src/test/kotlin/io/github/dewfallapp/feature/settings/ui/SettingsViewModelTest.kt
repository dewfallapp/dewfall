package io.github.dewfallapp.feature.settings.ui

import io.github.dewfallapp.core.data.cleanup.CleanupSettingsRepository
import io.github.dewfallapp.core.data.storage.StorageLimitRepository
import io.github.dewfallapp.core.model.CleanupSettings
import io.github.dewfallapp.core.model.StorageLimit
import io.github.dewfallapp.core.model.WatchedCleanup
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

/** Cleanup settings that the test sets, which count their writes and can refuse them. */
private class FakeCleanupSettings(initial: CleanupSettings = CleanupSettings.DEFAULT) :
    CleanupSettingsRepository {
    val stored = MutableStateFlow(initial)
    val writes = mutableListOf<String>()
    var refuseWrites = false

    override val settings: Flow<CleanupSettings> = stored

    override val settingsForCleanup: Flow<CleanupSettings?> = stored

    override suspend fun setWatched(choice: WatchedCleanup) {
        writes += "watched $choice"
        if (!refuseWrites) stored.value = stored.value.copy(watched = choice)
    }

    override suspend fun setClearUnwatched(on: Boolean) {
        writes += "clear $on"
        if (!refuseWrites) stored.value = stored.value.copy(clearUnwatched = on)
    }
}

/**
 * Tests the work SettingsViewModel runs: the read of the limit and the cleanup settings while the
 * screen shows, and the one write of a choice. The reducer's own tests cover the state changes.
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
        val viewModel = SettingsViewModel(FakeLimits(StorageLimit.GB_20), FakeCleanupSettings())
        runCurrent()

        assertEquals(SettingsState(), viewModel.state.value)
    }

    @Test
    fun `the stored limit fills the row`() = runTest {
        val viewModel = SettingsViewModel(FakeLimits(StorageLimit.GB_20), FakeCleanupSettings())

        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()

        assertEquals(StorageLimit.GB_20, viewModel.state.value.limit)
    }

    @Test
    fun `a new stored limit updates the row`() = runTest {
        val limits = FakeLimits(StorageLimit.GB_10)
        val viewModel = SettingsViewModel(limits, FakeCleanupSettings())
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()

        limits.stored.value = StorageLimit.GB_50
        runCurrent()

        assertEquals(StorageLimit.GB_50, viewModel.state.value.limit)
    }

    @Test
    fun `a choice closes the dialog, is saved once, and shows once the phone holds it`() = runTest {
        val limits = FakeLimits(StorageLimit.GB_10)
        val viewModel = SettingsViewModel(limits, FakeCleanupSettings())
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()

        viewModel.dispatch(SettingsIntent.OpenLimit)
        viewModel.dispatch(SettingsIntent.ChooseLimit(StorageLimit.GB_5))
        runCurrent()

        assertEquals(listOf(StorageLimit.GB_5), limits.writes)
        assertEquals(
            SettingsState(StorageLimit.GB_5, choosing = false, CleanupSettings.DEFAULT),
            viewModel.state.value,
        )
    }

    @Test
    fun `a choice that can't be saved leaves the row as the phone holds it`() = runTest {
        val limits = FakeLimits(StorageLimit.GB_10)
        limits.refuseWrites = true
        val viewModel = SettingsViewModel(limits, FakeCleanupSettings())
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()

        viewModel.dispatch(SettingsIntent.OpenLimit)
        viewModel.dispatch(SettingsIntent.ChooseLimit(StorageLimit.GB_50))
        runCurrent()

        assertEquals(
            SettingsState(StorageLimit.GB_10, choosing = false, CleanupSettings.DEFAULT),
            viewModel.state.value,
        )
    }

    @Test
    fun `cancelling saves nothing`() = runTest {
        val limits = FakeLimits(StorageLimit.GB_10)
        val viewModel = SettingsViewModel(limits, FakeCleanupSettings())
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()

        viewModel.dispatch(SettingsIntent.OpenLimit)
        viewModel.dispatch(SettingsIntent.CloseLimit)

        assertEquals(emptyList(), limits.writes)
        assertEquals(
            SettingsState(StorageLimit.GB_10, choosing = false, CleanupSettings.DEFAULT),
            viewModel.state.value,
        )
    }

    @Test
    fun `the stored cleanup settings fill the card, and follow the phone`() = runTest {
        val cleanup = FakeCleanupSettings(CleanupSettings(WatchedCleanup.NEVER, true))
        val viewModel = SettingsViewModel(FakeLimits(StorageLimit.GB_10), cleanup)
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()
        assertEquals(CleanupSettings(WatchedCleanup.NEVER, true), viewModel.state.value.cleanup)

        cleanup.stored.value = CleanupSettings.DEFAULT
        runCurrent()

        assertEquals(CleanupSettings.DEFAULT, viewModel.state.value.cleanup)
    }

    @Test
    fun `a choice and a toggle are each saved once, and show once the phone holds them`() =
        runTest {
            val cleanup = FakeCleanupSettings()
            val viewModel = SettingsViewModel(FakeLimits(StorageLimit.GB_10), cleanup)
            backgroundScope.launch { viewModel.state.collect {} }
            runCurrent()

            viewModel.dispatch(SettingsIntent.ChooseWatched(WatchedCleanup.AFTER_A_WEEK))
            viewModel.dispatch(SettingsIntent.SetClearUnwatched(true))
            runCurrent()

            assertEquals(listOf("watched AFTER_A_WEEK", "clear true"), cleanup.writes)
            assertEquals(
                CleanupSettings(WatchedCleanup.AFTER_A_WEEK, clearUnwatched = true),
                viewModel.state.value.cleanup,
            )
        }

    @Test
    fun `a cleanup change that can't be saved leaves the card as the phone holds it`() = runTest {
        val cleanup = FakeCleanupSettings()
        cleanup.refuseWrites = true
        val viewModel = SettingsViewModel(FakeLimits(StorageLimit.GB_10), cleanup)
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()

        viewModel.dispatch(SettingsIntent.ChooseWatched(WatchedCleanup.RIGHT_AWAY))
        viewModel.dispatch(SettingsIntent.SetClearUnwatched(true))
        runCurrent()

        assertEquals(2, cleanup.writes.size)
        assertEquals(CleanupSettings.DEFAULT, viewModel.state.value.cleanup)
    }

    @Test
    fun `nothing is saved before the cleanup settings are read`() = runTest {
        val cleanup = FakeCleanupSettings()
        val viewModel = SettingsViewModel(FakeLimits(StorageLimit.GB_10), cleanup)

        // The screen isn't collecting, so nothing was read.
        viewModel.dispatch(SettingsIntent.ChooseWatched(WatchedCleanup.NEVER))
        viewModel.dispatch(SettingsIntent.SetClearUnwatched(true))
        runCurrent()

        assertEquals(emptyList(), cleanup.writes)
    }
}
