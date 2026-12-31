package io.github.dewfallapp.feature.settings.ui

import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.dewfallapp.core.data.cleanup.CleanupSettingsRepository
import io.github.dewfallapp.core.data.debuginfo.DebugInfoRepository
import io.github.dewfallapp.core.data.storage.StorageLimitRepository
import io.github.dewfallapp.core.data.subtitles.SubtitleRetentionRepository
import io.github.dewfallapp.core.data.userdata.ExportResult
import io.github.dewfallapp.core.data.userdata.ImportRead
import io.github.dewfallapp.core.data.userdata.ImportResult
import io.github.dewfallapp.core.data.userdata.PendingImport
import io.github.dewfallapp.core.data.userdata.UserDataRepository
import io.github.dewfallapp.core.data.userdata.UserDataRun
import io.github.dewfallapp.core.data.userdata.UserDataRuns
import io.github.dewfallapp.core.model.CleanupSettings
import io.github.dewfallapp.core.model.DebugInfo
import io.github.dewfallapp.core.model.StorageLimit
import io.github.dewfallapp.core.model.SubtitleRetention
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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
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
 * How long subtitles are kept, which the test sets, and which counts its writes and can refuse
 * them.
 */
private class FakeRetention(initial: SubtitleRetention = SubtitleRetention.DEFAULT) :
    SubtitleRetentionRepository {
    val stored = MutableStateFlow(initial)
    val writes = mutableListOf<SubtitleRetention>()
    var refuseWrites = false

    override val retention: Flow<SubtitleRetention> = stored

    override val retentionForDeletion: Flow<SubtitleRetention?> = stored

    override suspend fun setRetention(choice: SubtitleRetention) {
        writes += choice
        if (!refuseWrites) stored.value = choice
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
    var gate: CompletableDeferred<Unit>? = null,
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

/** Debug info whose API level counts the reads, each held until [gate], when given, completes. */
private class FakeDebugInfo(private val gate: CompletableDeferred<Unit>? = null) :
    DebugInfoRepository {
    var reads = 0

    override suspend fun read(): DebugInfo {
        reads++
        gate?.await()
        return DebugInfo(
            appVersion = null,
            androidVersion = "16",
            apiLevel = reads,
            phoneModel = "Google Pixel 9",
            crash = null,
            errors = emptyList(),
        )
    }
}

/**
 * A SettingsViewModel whose exports and imports run through a real UserDataRuns over [data], in the
 * test's background scope as the app-wide scope.
 */
private fun TestScope.settingsViewModel(
    limits: StorageLimitRepository,
    cleanup: CleanupSettingsRepository,
    data: UserDataRepository,
    retention: SubtitleRetentionRepository = FakeRetention(),
    debugInfo: DebugInfoRepository = FakeDebugInfo(),
) =
    SettingsViewModel(
        limits,
        cleanup,
        retention,
        data,
        UserDataRuns(data, backgroundScope),
        debugInfo,
    )

/**
 * A ViewModel that [store] holds, so the test can clear it as Android does when its activity is
 * finished or destroyed for good.
 */
private fun storedViewModel(store: ViewModelStore, runs: UserDataRuns, data: FakeUserData) =
    ViewModelProvider.create(
            store,
            viewModelFactory {
                initializer {
                    SettingsViewModel(
                        FakeLimits(StorageLimit.GB_10),
                        FakeCleanupSettings(),
                        FakeRetention(),
                        data,
                        runs,
                        FakeDebugInfo(),
                    )
                }
            },
        )[SettingsViewModel::class]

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
            settingsViewModel(FakeLimits(StorageLimit.GB_20), FakeCleanupSettings(), FakeUserData())
        runCurrent()

        assertEquals(SettingsState(), viewModel.state.value)
    }

    @Test
    fun `the stored limit fills the row`() = runTest {
        val viewModel =
            settingsViewModel(FakeLimits(StorageLimit.GB_20), FakeCleanupSettings(), FakeUserData())

        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()

        assertEquals(StorageLimit.GB_20, viewModel.state.value.limit)
    }

    @Test
    fun `a new stored limit updates the row`() = runTest {
        val limits = FakeLimits(StorageLimit.GB_10)
        val viewModel = settingsViewModel(limits, FakeCleanupSettings(), FakeUserData())
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()

        limits.stored.value = StorageLimit.GB_50
        runCurrent()

        assertEquals(StorageLimit.GB_50, viewModel.state.value.limit)
    }

    @Test
    fun `a choice closes the dialog, is saved once, and shows once the phone holds it`() = runTest {
        val limits = FakeLimits(StorageLimit.GB_10)
        val viewModel = settingsViewModel(limits, FakeCleanupSettings(), FakeUserData())
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()

        viewModel.dispatch(SettingsIntent.OpenLimit)
        viewModel.dispatch(SettingsIntent.ChooseLimit(StorageLimit.GB_5))
        runCurrent()

        assertEquals(listOf(StorageLimit.GB_5), limits.writes)
        assertEquals(
            SettingsState(
                StorageLimit.GB_5,
                cleanup = CleanupSettings.DEFAULT,
                retention = SubtitleRetention.DEFAULT,
            ),
            viewModel.state.value,
        )
    }

    @Test
    fun `a choice that can't be saved leaves the row as the phone holds it`() = runTest {
        val limits = FakeLimits(StorageLimit.GB_10)
        limits.refuseWrites = true
        val viewModel = settingsViewModel(limits, FakeCleanupSettings(), FakeUserData())
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()

        viewModel.dispatch(SettingsIntent.OpenLimit)
        viewModel.dispatch(SettingsIntent.ChooseLimit(StorageLimit.GB_50))
        runCurrent()

        assertEquals(
            SettingsState(
                StorageLimit.GB_10,
                cleanup = CleanupSettings.DEFAULT,
                retention = SubtitleRetention.DEFAULT,
            ),
            viewModel.state.value,
        )
    }

    @Test
    fun `cancelling saves nothing`() = runTest {
        val limits = FakeLimits(StorageLimit.GB_10)
        val viewModel = settingsViewModel(limits, FakeCleanupSettings(), FakeUserData())
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()

        viewModel.dispatch(SettingsIntent.OpenLimit)
        viewModel.dispatch(SettingsIntent.CloseLimit)

        assertEquals(emptyList(), limits.writes)
        assertEquals(
            SettingsState(
                StorageLimit.GB_10,
                cleanup = CleanupSettings.DEFAULT,
                retention = SubtitleRetention.DEFAULT,
            ),
            viewModel.state.value,
        )
    }

    @Test
    fun `the stored cleanup settings fill the card, and follow the phone`() = runTest {
        val cleanup = FakeCleanupSettings(CleanupSettings(WatchedCleanup.NEVER, true))
        val viewModel = settingsViewModel(FakeLimits(StorageLimit.GB_10), cleanup, FakeUserData())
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
                settingsViewModel(FakeLimits(StorageLimit.GB_10), cleanup, FakeUserData())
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
        val viewModel = settingsViewModel(FakeLimits(StorageLimit.GB_10), cleanup, FakeUserData())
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
        val viewModel = settingsViewModel(FakeLimits(StorageLimit.GB_10), cleanup, FakeUserData())

        // The screen isn't collecting, so nothing was read.
        viewModel.dispatch(SettingsIntent.ChooseWatched(WatchedCleanup.NEVER))
        viewModel.dispatch(SettingsIntent.SetClearUnwatched(true))
        runCurrent()

        assertEquals(emptyList(), cleanup.writes)
    }

    // The "Subtitles" card

    @Test
    fun `the stored subtitle choice fills the row, and follows the phone`() = runTest {
        val retention = FakeRetention(SubtitleRetention.ONE_YEAR)
        val viewModel = retentionViewModel(retention)
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()
        assertEquals(SubtitleRetention.ONE_YEAR, viewModel.state.value.retention)

        retention.stored.value = SubtitleRetention.THREE_MONTHS
        runCurrent()

        assertEquals(SubtitleRetention.THREE_MONTHS, viewModel.state.value.retention)
    }

    @Test
    fun `a subtitle choice closes the dialog, is saved once, and shows once the phone holds it`() =
        runTest {
            val retention = FakeRetention()
            val viewModel = retentionViewModel(retention)
            backgroundScope.launch { viewModel.state.collect {} }
            runCurrent()

            viewModel.dispatch(SettingsIntent.OpenRetention)
            viewModel.dispatch(SettingsIntent.ChooseRetention(SubtitleRetention.SIX_MONTHS))
            runCurrent()

            assertEquals(listOf(SubtitleRetention.SIX_MONTHS), retention.writes)
            assertEquals(SubtitleRetention.SIX_MONTHS, viewModel.state.value.retention)
            assertEquals(false, viewModel.state.value.choosingRetention)
        }

    @Test
    fun `a subtitle choice that can't be saved leaves the row as the phone holds it`() = runTest {
        val retention = FakeRetention()
        retention.refuseWrites = true
        val viewModel = retentionViewModel(retention)
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()

        viewModel.dispatch(SettingsIntent.OpenRetention)
        viewModel.dispatch(SettingsIntent.ChooseRetention(SubtitleRetention.THREE_MONTHS))
        runCurrent()

        assertEquals(listOf(SubtitleRetention.THREE_MONTHS), retention.writes)
        assertEquals(SubtitleRetention.FOREVER, viewModel.state.value.retention)
    }

    @Test
    fun `cancelling the subtitle dialog saves nothing`() = runTest {
        val retention = FakeRetention()
        val viewModel = retentionViewModel(retention)
        backgroundScope.launch { viewModel.state.collect {} }
        runCurrent()

        viewModel.dispatch(SettingsIntent.OpenRetention)
        viewModel.dispatch(SettingsIntent.CloseRetention)
        runCurrent()

        assertEquals(emptyList(), retention.writes)
        assertEquals(false, viewModel.state.value.choosingRetention)
    }

    @Test
    fun `no subtitle choice is saved before the choice is read`() = runTest {
        val retention = FakeRetention()
        val viewModel = retentionViewModel(retention)

        // The screen isn't collecting, so nothing was read.
        viewModel.dispatch(SettingsIntent.ChooseRetention(SubtitleRetention.THREE_MONTHS))
        runCurrent()

        assertEquals(emptyList(), retention.writes)
    }

    private fun TestScope.retentionViewModel(retention: FakeRetention) =
        settingsViewModel(
            FakeLimits(StorageLimit.GB_10),
            FakeCleanupSettings(),
            FakeUserData(),
            retention,
        )

    // The "Your data" card

    private fun TestScope.dataViewModel(
        data: FakeUserData,
        runs: UserDataRuns = UserDataRuns(data, backgroundScope),
    ) =
        SettingsViewModel(
            FakeLimits(StorageLimit.GB_10),
            FakeCleanupSettings(),
            FakeRetention(),
            data,
            runs,
            FakeDebugInfo(),
        )

    private fun SettingsViewModel.messages() = pendingEffects.value.map { it.effect }

    @Test
    fun `each tap reads the debug info anew, and two quick taps read it once`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val debugInfo = FakeDebugInfo(gate)
        val viewModel =
            settingsViewModel(
                FakeLimits(StorageLimit.GB_10),
                FakeCleanupSettings(),
                FakeUserData(),
                debugInfo = debugInfo,
            )
        assertEquals(0, debugInfo.reads)

        viewModel.dispatch(SettingsIntent.OpenDebugInfo)
        viewModel.dispatch(SettingsIntent.OpenDebugInfo)
        assertEquals(null, viewModel.state.value.debugInfo)
        gate.complete(Unit)
        runCurrent()

        assertEquals(1, debugInfo.reads)
        assertEquals(1, viewModel.state.value.debugInfo?.apiLevel)

        viewModel.dispatch(SettingsIntent.CloseDebugInfo)
        viewModel.dispatch(SettingsIntent.OpenDebugInfo)
        runCurrent()

        assertEquals(2, viewModel.state.value.debugInfo?.apiLevel)
    }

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

    @Test
    fun `a ViewModel cleared mid-export leaves its message to the next one`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val data = FakeUserData(gate = gate)
        val runs = UserDataRuns(data, backgroundScope)
        val first = ViewModelStore()
        storedViewModel(first, runs, data).dispatch(SettingsIntent.ExportTo(FILE))
        runCurrent()

        first.clear()
        gate.complete(Unit)
        runCurrent()
        val next = dataViewModel(data, runs)
        runCurrent()

        assertEquals(listOf("export $FILE"), data.calls)
        assertEquals(listOf(SettingsEffect.ShowData(DataMessage.EXPORTED)), next.messages())
        assertEquals(false, next.state.value.dataBusy)
        assertEquals(1, runs.run.value.ends.size)

        next.effectHandled(next.pendingEffects.value.single().id)
        runCurrent()

        assertEquals(UserDataRun(), runs.run.value)
    }

    @Test
    fun `a message that waits while a new run starts still reaches the next ViewModel`() = runTest {
        val data = FakeUserData(exported = ExportResult.FAILED)
        val runs = UserDataRuns(data, backgroundScope)
        val first = ViewModelStore()
        val earlier = storedViewModel(first, runs, data)
        earlier.dispatch(SettingsIntent.ExportTo(FILE))
        runCurrent()
        // The screen hasn't shown the failure yet, and the rows are free again.
        assertEquals(
            listOf(SettingsEffect.ShowData(DataMessage.EXPORT_FAILED)),
            earlier.messages(),
        )
        val gate = CompletableDeferred<Unit>()
        data.gate = gate
        data.exported = ExportResult.EXPORTED
        earlier.dispatch(SettingsIntent.ExportTo("content://other"))
        runCurrent()

        first.clear()
        val next = dataViewModel(data, runs)
        runCurrent()
        assertEquals(
            listOf(SettingsEffect.ShowData(DataMessage.EXPORT_FAILED)),
            next.messages(),
        )
        assertTrue(next.state.value.dataBusy)
        gate.complete(Unit)
        runCurrent()

        assertEquals(
            listOf(
                SettingsEffect.ShowData(DataMessage.EXPORT_FAILED),
                SettingsEffect.ShowData(DataMessage.EXPORTED),
            ),
            next.messages(),
        )
        assertEquals(false, next.state.value.dataBusy)
    }

    @Test
    fun `a new ViewModel while an earlier import runs keeps the rows busy and refuses a file`() =
        runTest {
            val data = FakeUserData()
            val runs = UserDataRuns(data, backgroundScope)
            val first = ViewModelStore()
            val earlier = storedViewModel(first, runs, data)
            earlier.dispatch(SettingsIntent.ImportFrom(FILE))
            runCurrent()
            // The read is done; the import waits on a gate.
            val gate = CompletableDeferred<Unit>()
            data.gate = gate
            earlier.dispatch(SettingsIntent.ConfirmImport)
            runCurrent()

            first.clear()
            val next = dataViewModel(data, runs)
            runCurrent()
            assertTrue(next.state.value.dataBusy)
            next.dispatch(SettingsIntent.ExportTo("content://other"))
            next.dispatch(SettingsIntent.ImportFrom("content://other"))
            runCurrent()
            assertEquals(listOf("read $FILE", "import"), data.calls)
            assertTrue(next.state.value.dataBusy)

            gate.complete(Unit)
            runCurrent()

            assertEquals(listOf(SettingsEffect.ShowData(DataMessage.IMPORTED)), next.messages())
            assertEquals(false, next.state.value.dataBusy)
        }

    @Test
    fun `a message the screen didn't report handled shows again in the next ViewModel`() = runTest {
        val data = FakeUserData(imported = ImportResult.FAILED)
        val runs = UserDataRuns(data, backgroundScope)
        val first = ViewModelStore()
        val earlier = storedViewModel(first, runs, data)
        earlier.dispatch(SettingsIntent.ImportFrom(FILE))
        runCurrent()
        earlier.dispatch(SettingsIntent.ConfirmImport)
        runCurrent()
        assertEquals(
            listOf(SettingsEffect.ShowData(DataMessage.IMPORT_FAILED)),
            earlier.messages(),
        )

        first.clear()
        val next = dataViewModel(data, runs)
        runCurrent()

        assertEquals(
            listOf(SettingsEffect.ShowData(DataMessage.IMPORT_FAILED)),
            next.messages(),
        )
    }

    @Test
    fun `a read's message never reaches the runs`() = runTest {
        val data = FakeUserData(read = ImportRead.Newer)
        val runs = UserDataRuns(data, backgroundScope)
        val viewModel = dataViewModel(data, runs)

        viewModel.dispatch(SettingsIntent.ImportFrom(FILE))
        runCurrent()
        viewModel.effectHandled(viewModel.pendingEffects.value.single().id)
        runCurrent()

        assertEquals(UserDataRun(), runs.run.value)
    }

    @Test
    fun `a run that ends with no result frees the rows with no message`() = runTest {
        val data = FakeUserData(gate = CompletableDeferred())
        // The test's scheduler with a Job of its own, which the test cancels.
        val scope = CoroutineScope(backgroundScope.coroutineContext + Job())
        val viewModel = dataViewModel(data, UserDataRuns(data, scope))

        viewModel.dispatch(SettingsIntent.ExportTo(FILE))
        runCurrent()
        assertTrue(viewModel.state.value.dataBusy)
        scope.cancel()
        runCurrent()

        assertEquals(false, viewModel.state.value.dataBusy)
        assertEquals(emptyList(), viewModel.messages())
    }
}

private const val FILE = "content://picked/file"
