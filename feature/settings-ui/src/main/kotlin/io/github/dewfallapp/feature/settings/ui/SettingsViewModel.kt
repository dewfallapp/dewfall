package io.github.dewfallapp.feature.settings.ui

import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.dewfallapp.core.data.cleanup.CleanupSettingsRepository
import io.github.dewfallapp.core.data.storage.StorageLimitRepository
import io.github.dewfallapp.core.data.userdata.ExportResult
import io.github.dewfallapp.core.data.userdata.ImportRead
import io.github.dewfallapp.core.data.userdata.ImportResult
import io.github.dewfallapp.core.data.userdata.PendingImport
import io.github.dewfallapp.core.data.userdata.UserDataRepository
import io.github.dewfallapp.core.mvi.MviViewModel
import io.github.dewfallapp.feature.settings.logic.DataMessage
import io.github.dewfallapp.feature.settings.logic.ImportCounts
import io.github.dewfallapp.feature.settings.logic.SettingsEffect
import io.github.dewfallapp.feature.settings.logic.SettingsIntent
import io.github.dewfallapp.feature.settings.logic.SettingsReducer
import io.github.dewfallapp.feature.settings.logic.SettingsState
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.SharingCommand
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

/**
 * How long the screen goes on reading after it stops collecting its state, so a configuration
 * change doesn't start the read again, as Android's state production guide does.
 */
private const val STOP_TIMEOUT_MS = 5_000L

/**
 * Reads the storage limit and the cleanup settings while the screen collects its state, and for
 * [STOP_TIMEOUT_MS] after, and dispatches each answer as [SettingsIntent.LimitRead] or
 * [SettingsIntent.CleanupRead]. The repositories' Flows never throw: they give the defaults while
 * the settings can't be read. A choice is saved through its repository, whose write logs and
 * swallows its own failure, so the row then keeps the value the phone holds. A cleanup choice or
 * toggle is saved only once the cleanup settings are read, as the card can't be tapped before.
 *
 * A picked file runs its export or read through [data], one at a time: a file picked while one runs
 * is ignored. A read file's [PendingImport] waits in [pending], not in the state, since it can hold
 * many thousands of rows, until the user answers the dialog; a process death drops it and the
 * dialog with it, and nothing is imported. The repository's export and import run in the app-wide
 * scope, so leaving the screen doesn't cut them short. Every end comes back as
 * [SettingsIntent.DataEnded], whose message the screen shows once.
 *
 * It takes no dispatcher, because the repositories are main-safe, and no Logger, because the
 * settings are user data and the repositories log what there is to log.
 */
@HiltViewModel
internal class SettingsViewModel
@Inject
constructor(
    private val limits: StorageLimitRepository,
    private val cleanup: CleanupSettingsRepository,
    private val data: UserDataRepository,
) : MviViewModel<SettingsState, SettingsIntent, SettingsEffect>(SettingsState(), SettingsReducer) {

    /** The export, read or import that runs, if any. */
    private var dataJob: Job? = null

    /** The read file that the "Import data?" dialog asks about. */
    private var pending: PendingImport? = null

    init {
        readWhileShown()
    }

    override fun runSideEffects(intent: SettingsIntent) {
        val cleanupRead = state.value.cleanup != null
        when (intent) {
            is SettingsIntent.ExportTo -> runData { exportTo(intent.file) }
            is SettingsIntent.ImportFrom -> runData { read(intent.file) }
            SettingsIntent.ConfirmImport -> {
                val file = pending
                pending = null
                if (file != null) runData { import(file) }
            }
            SettingsIntent.CancelImport -> pending = null
            is SettingsIntent.ChooseLimit -> viewModelScope.launch { limits.set(intent.limit) }
            is SettingsIntent.ChooseWatched -> {
                if (cleanupRead) viewModelScope.launch { cleanup.setWatched(intent.choice) }
            }
            is SettingsIntent.SetClearUnwatched -> {
                if (cleanupRead) viewModelScope.launch { cleanup.setClearUnwatched(intent.on) }
            }
            else -> Unit
        }
    }

    /**
     * Runs [work] unless an export, read or import already runs, or the dialog still asks about a
     * read file. ConfirmImport clears that file before it calls this.
     */
    private fun runData(work: suspend () -> Unit) {
        if (dataJob?.isActive == true || pending != null) return
        dataJob = viewModelScope.launch { work() }
    }

    private suspend fun exportTo(file: String) {
        val message =
            when (data.export(file)) {
                ExportResult.EXPORTED -> DataMessage.EXPORTED
                ExportResult.FAILED -> DataMessage.EXPORT_FAILED
            }
        dispatch(SettingsIntent.DataEnded(message))
    }

    private suspend fun read(file: String) {
        when (val read = data.read(file)) {
            is ImportRead.Ready -> {
                pending = read.pending
                val counts = read.pending
                dispatch(
                    SettingsIntent.ImportAsked(
                        ImportCounts(counts.channels, counts.videos, counts.kept),
                    ),
                )
            }
            ImportRead.Newer -> dispatch(SettingsIntent.DataEnded(DataMessage.NEWER))
            ImportRead.NotReadable -> dispatch(SettingsIntent.DataEnded(DataMessage.NOT_READABLE))
        }
    }

    private suspend fun import(file: PendingImport) {
        val message =
            when (data.import(file)) {
                ImportResult.IMPORTED -> DataMessage.IMPORTED
                ImportResult.FAILED -> DataMessage.IMPORT_FAILED
            }
        dispatch(SettingsIntent.DataEnded(message))
    }

    // flatMapLatest is still marked experimental.
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun readWhileShown() {
        viewModelScope.launch {
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS)
                .command(stateSubscriptionCount)
                .distinctUntilChanged()
                .flatMapLatest { command ->
                    if (command == SharingCommand.START) {
                        merge(
                            limits.limit.map { SettingsIntent.LimitRead(it) },
                            cleanup.settings.map { SettingsIntent.CleanupRead(it) },
                        )
                    } else {
                        emptyFlow()
                    }
                }
                .collect(::dispatch)
        }
    }
}
