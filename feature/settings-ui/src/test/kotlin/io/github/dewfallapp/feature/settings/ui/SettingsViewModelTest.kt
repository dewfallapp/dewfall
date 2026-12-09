package io.github.dewfallapp.feature.settings.ui

import io.github.dewfallapp.core.data.cleanup.CleanupSettingsRepository
import io.github.dewfallapp.core.data.storage.StorageLimitRepository
import io.github.dewfallapp.core.data.userdata.ExportResult
import io.github.dewfallapp.core.data.userdata.ImportRead
import io.github.dewfallapp.core.data.userdata.ImportResult
import io.github.dewfallapp.core.data.userdata.PendingImport
import io.github.dewfallapp.core.data.userdata.UserDataRepository
import io.github.dewfallapp.core.model.CleanupSettings
import io.github.dewfallapp.core.model.StorageLimit
import io.github.dewfallapp.core.model.WatchedCleanup
import io.github.dewfallapp.feature.settings.logic.DataMessage
import io.github.dewfallapp.feature.settings.logic.ImportCounts
import io.github.dewfallapp.feature.settings.logic.SettingsEffect
import io.github.dewfallapp.feature.settings.logic.SettingsIntent
import io.github.dewfallapp.feature.settings.logic.SettingsState
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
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

/** A read file's counts, which only the fake repository makes. */
private class FakePending(
    override val channels: Int = 42,
    override val videos: Int = 310,
    override val kept: Int = 5,
) : PendingImport

/**
 * A repository that records each call and answers with the results the test sets. [gate], when
 * given, holds every call until it completes.
 */
private class FakeUserData(
    var exported: ExportResult = ExportResult.EXPORTED,
    var read: ImportRead = ImportRead.Ready(FakePending()),
    var imported: ImportResult = ImportResult.IMPORTED,
    private val gate: CompletableDeferred<Unit>? = null,
) : UserDataRepository {
    val calls = mutableListOf<String>()
    val importedFiles = mutableListOf<PendingImport>()

    override suspend fun export(file: String): ExportResult {
        calls += "export $file"
        gate?.await()
        return exported
    }

    override suspend fun read(file: String): ImportRead {
        calls += "read $file"
        gate?.await()
        return read
    }

    override suspend fun import(pending: PendingImport): ImportResult {
        calls += "import"
        importedFiles += pending
        gate?.await()
        return imported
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
        val viewModel =
            SettingsViewModel(FakeLimits(StorageLimit.GB_20), FakeCleanupSettings(), FakeUserData())
        runCurrent()

        assertEquals(SettingsState(), viewModel.state.value)
    }

    @Test
    fun `the stored limit fills the row`() = runTest {
        val viewModel =
            SettingsViewModel(FakeLimits(StorageLimit.GB_20), FakeCleanupSettings(), FakeUserData())

        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()

        assertEquals(StorageLimit.GB_20, viewModel.state.value.limit)
    }

    @Test
    fun `a new stored limit updates the row`() = runTest {
        val limits = FakeLimits(StorageLimit.GB_10)
        val viewModel = SettingsViewModel(limits, FakeCleanupSettings(), FakeUserData())
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()

        limits.stored.value = StorageLimit.GB_50
        runCurrent()

        assertEquals(StorageLimit.GB_50, viewModel.state.value.limit)
    }

    @Test
    fun `a choice closes the dialog, is saved once, and shows once the phone holds it`() = runTest {
        val limits = FakeLimits(StorageLimit.GB_10)
        val viewModel = SettingsViewModel(limits, FakeCleanupSettings(), FakeUserData())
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
        val viewModel = SettingsViewModel(limits, FakeCleanupSettings(), FakeUserData())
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
        val viewModel = SettingsViewModel(limits, FakeCleanupSettings(), FakeUserData())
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
        val viewModel = SettingsViewModel(FakeLimits(StorageLimit.GB_10), cleanup, FakeUserData())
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
            val viewModel =
                SettingsViewModel(FakeLimits(StorageLimit.GB_10), cleanup, FakeUserData())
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
        val viewModel = SettingsViewModel(FakeLimits(StorageLimit.GB_10), cleanup, FakeUserData())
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
        val viewModel = SettingsViewModel(FakeLimits(StorageLimit.GB_10), cleanup, FakeUserData())

        // The screen isn't collecting, so nothing was read.
        viewModel.dispatch(SettingsIntent.ChooseWatched(WatchedCleanup.NEVER))
        viewModel.dispatch(SettingsIntent.SetClearUnwatched(true))
        runCurrent()

        assertEquals(emptyList(), cleanup.writes)
    }

    // The "Your data" card

    private fun dataViewModel(data: FakeUserData) =
        SettingsViewModel(FakeLimits(StorageLimit.GB_10), FakeCleanupSettings(), data)

    private fun SettingsViewModel.messages() = pendingEffects.value.map { it.effect }

    @Test
    fun `an export shows how it ended and frees the rows`() = runTest {
        for ((result, message) in
            listOf(
                ExportResult.EXPORTED to DataMessage.EXPORTED,
                ExportResult.FAILED to DataMessage.EXPORT_FAILED,
            )) {
            val data = FakeUserData(exported = result)
            val viewModel = dataViewModel(data)

            viewModel.dispatch(SettingsIntent.ExportTo(FILE))
            runCurrent()

            assertEquals(listOf("export $FILE"), data.calls)
            assertEquals(listOf(SettingsEffect.ShowData(message)), viewModel.messages())
            assertEquals(false, viewModel.state.value.dataBusy)
        }
    }

    @Test
    fun `a read file opens the dialog, and Import imports it once`() = runTest {
        val pending = FakePending()
        val data = FakeUserData(read = ImportRead.Ready(pending))
        val viewModel = dataViewModel(data)

        viewModel.dispatch(SettingsIntent.ImportFrom(FILE))
        runCurrent()

        assertEquals(ImportCounts(42, 310, 5), viewModel.state.value.confirm)
        assertEquals(true, viewModel.state.value.dataBusy)
        assertEquals(emptyList(), viewModel.messages())

        viewModel.dispatch(SettingsIntent.ConfirmImport)
        viewModel.dispatch(SettingsIntent.ConfirmImport)
        runCurrent()

        assertEquals(listOf("read $FILE", "import"), data.calls)
        assertSame(pending, data.importedFiles.single())
        assertEquals(
            listOf(SettingsEffect.ShowData(DataMessage.IMPORTED)),
            viewModel.messages(),
        )
        assertEquals(false, viewModel.state.value.dataBusy)
    }

    @Test
    fun `a failed import says to try again`() = runTest {
        val data = FakeUserData(imported = ImportResult.FAILED)
        val viewModel = dataViewModel(data)

        viewModel.dispatch(SettingsIntent.ImportFrom(FILE))
        runCurrent()
        viewModel.dispatch(SettingsIntent.ConfirmImport)
        runCurrent()

        assertEquals(
            listOf(SettingsEffect.ShowData(DataMessage.IMPORT_FAILED)),
            viewModel.messages(),
        )
    }

    @Test
    fun `a file that isn't readable or is newer shows its message and opens no dialog`() = runTest {
        for ((read, message) in
            listOf(
                ImportRead.NotReadable to DataMessage.NOT_READABLE,
                ImportRead.Newer to DataMessage.NEWER,
            )) {
            val data = FakeUserData(read = read)
            val viewModel = dataViewModel(data)

            viewModel.dispatch(SettingsIntent.ImportFrom(FILE))
            runCurrent()

            assertEquals(null, viewModel.state.value.confirm)
            assertEquals(false, viewModel.state.value.dataBusy)
            assertEquals(listOf(SettingsEffect.ShowData(message)), viewModel.messages())
        }
    }

    @Test
    fun `Cancel drops the read file, imports nothing and shows no message`() = runTest {
        val data = FakeUserData()
        val viewModel = dataViewModel(data)

        viewModel.dispatch(SettingsIntent.ImportFrom(FILE))
        runCurrent()
        viewModel.dispatch(SettingsIntent.CancelImport)
        viewModel.dispatch(SettingsIntent.ConfirmImport)
        runCurrent()

        assertEquals(listOf("read $FILE"), data.calls)
        assertEquals(emptyList(), viewModel.messages())
        assertEquals(false, viewModel.state.value.dataBusy)
    }

    @Test
    fun `a file picked while an export runs is ignored`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val data = FakeUserData(gate = gate)
        val viewModel = dataViewModel(data)

        viewModel.dispatch(SettingsIntent.ExportTo(FILE))
        runCurrent()
        viewModel.dispatch(SettingsIntent.ExportTo("content://other"))
        viewModel.dispatch(SettingsIntent.ImportFrom("content://other"))
        runCurrent()
        assertTrue(viewModel.state.value.dataBusy)
        gate.complete(Unit)
        runCurrent()

        assertEquals(listOf("export $FILE"), data.calls)
        assertEquals(
            listOf(SettingsEffect.ShowData(DataMessage.EXPORTED)),
            viewModel.messages(),
        )
    }

    @Test
    fun `a file picked while the dialog asks is ignored`() = runTest {
        val data = FakeUserData()
        val viewModel = dataViewModel(data)

        viewModel.dispatch(SettingsIntent.ImportFrom(FILE))
        runCurrent()
        viewModel.dispatch(SettingsIntent.ExportTo("content://other"))
        runCurrent()

        assertEquals(listOf("read $FILE"), data.calls)
    }

    @Test
    fun `a shown message leaves once the screen reports it`() = runTest {
        val viewModel = dataViewModel(FakeUserData())

        viewModel.dispatch(SettingsIntent.ExportTo(FILE))
        runCurrent()
        viewModel.effectHandled(viewModel.pendingEffects.value.single().id)

        assertEquals(emptyList(), viewModel.messages())
    }
}

private const val FILE = "content://picked/file"
