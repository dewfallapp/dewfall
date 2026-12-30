package io.github.dewfallapp.feature.settings.ui

import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.dewfallapp.core.data.cleanup.CleanupSettingsRepository
import io.github.dewfallapp.core.data.debuginfo.DebugInfoRepository
import io.github.dewfallapp.core.data.storage.StorageLimitRepository
import io.github.dewfallapp.core.data.subtitles.SubtitleRetentionRepository
import io.github.dewfallapp.core.data.userdata.ImportRead
import io.github.dewfallapp.core.data.userdata.PendingImport
import io.github.dewfallapp.core.data.userdata.UserDataEnd
import io.github.dewfallapp.core.data.userdata.UserDataRepository
import io.github.dewfallapp.core.data.userdata.UserDataRun
import io.github.dewfallapp.core.data.userdata.UserDataRuns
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
 * Reads the storage limit, the cleanup settings and how long subtitles are kept while the screen
 * collects its state, and for [STOP_TIMEOUT_MS] after, and dispatches each answer as
 * [SettingsIntent.LimitRead], [SettingsIntent.CleanupRead] or [SettingsIntent.RetentionRead]. The
 * repositories' Flows never throw: they give the defaults while the settings can't be read. A
 * choice is saved through its repository, whose write logs and swallows its own failure, so the row
 * then keeps the value the phone holds. A cleanup choice or toggle is saved only once the cleanup
 * settings are read, as the card can't be tapped before, and a subtitle choice only once the
 * subtitle choice is read.
 *
 * A picked file runs its read through [data], and its export, like a confirmed import, through
 * [runs], one at a time: a file picked while one runs is ignored, also when an earlier ViewModel of
 * the screen started the run. A read file's [PendingImport] waits in [pending], not in the state,
 * since it can hold many thousands of rows, until the user answers the dialog; a process death, or
 * the ViewModel being cleared, drops it and the dialog with it, and nothing is imported.
 *
 * [runs] runs the export and the import in the app-wide scope and keeps how each ended, so a
 * ViewModel cleared mid-run, such as when Android destroyed the activity, leaves the end to the
 * next one. This ViewModel follows [runs] for its whole life: a run keeps the rows busy, and an end
 * comes back as [SettingsIntent.DataEnded], whose message the screen shows once. Only once the
 * screen reports that message handled does it tell [runs] the end was shown. A read's end comes
 * back as DataEnded straight from the read.
 *
 * A tap on "Copy debug info" reads the info through [debugInfo] each time, so its ages are from the
 * tap. A tap while a read runs starts no other.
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
    private val retention: SubtitleRetentionRepository,
    private val data: UserDataRepository,
    private val runs: UserDataRuns,
    private val debugInfo: DebugInfoRepository,
) : MviViewModel<SettingsState, SettingsIntent, SettingsEffect>(SettingsState(), SettingsReducer) {

    /** The read that runs, if any. */
    private var dataJob: Job? = null

    /** The read of the debug info that runs, if any. */
    private var debugInfoJob: Job? = null

    /** The read file that the "Import data?" dialog asks about. */
    private var pending: PendingImport? = null

    /** The ends of [runs] whose messages wait in pendingEffects, by the effect's id. */
    private val shownEnds = mutableMapOf<Long, UserDataRun.Ended>()

    /** Whether the last state of [runs] that this ViewModel saw was a run going on. */
    private var sawRunning = false

    // After every property, because the collectors can dispatch before the constructor returns.
    init {
        followRuns()
        readWhileShown()
    }

    override fun runSideEffects(intent: SettingsIntent) {
        val cleanupRead = state.value.cleanup != null
        when (intent) {
            is SettingsIntent.ExportTo,
            is SettingsIntent.ImportFrom,
            SettingsIntent.ConfirmImport,
            SettingsIntent.CancelImport -> runData(intent)
            is SettingsIntent.ChooseLimit -> viewModelScope.launch { limits.set(intent.limit) }
            is SettingsIntent.ChooseWatched -> {
                if (cleanupRead) viewModelScope.launch { cleanup.setWatched(intent.choice) }
            }
            is SettingsIntent.SetClearUnwatched -> {
                if (cleanupRead) viewModelScope.launch { cleanup.setClearUnwatched(intent.on) }
            }
            is SettingsIntent.ChooseRetention -> {
                if (state.value.retention != null) {
                    viewModelScope.launch { retention.setRetention(intent.retention) }
                }
            }
            SettingsIntent.OpenDebugInfo -> readDebugInfo()
            else -> Unit
        }
    }

    private fun readDebugInfo() {
        if (debugInfoJob?.isActive == true) return
        debugInfoJob = viewModelScope.launch {
            dispatch(SettingsIntent.DebugInfoRead(debugInfo.read()))
        }
    }

    /** Starts the work of the "Your data" card's [intent], or drops the read file. */
    private fun runData(intent: SettingsIntent) {
        when (intent) {
            is SettingsIntent.ExportTo -> if (canStart()) runs.export(intent.file)
            is SettingsIntent.ImportFrom -> {
                if (canStart()) dataJob = viewModelScope.launch { read(intent.file) }
            }
            SettingsIntent.ConfirmImport -> {
                val file = pending
                pending = null
                if (file != null && canStart()) runs.import(file)
            }
            SettingsIntent.CancelImport -> pending = null
            else -> Unit
        }
    }

    /**
     * Whether a picked file may start its work: no read runs here, the dialog doesn't ask about a
     * read file, and no export or import runs in [runs]. ConfirmImport clears that file before it
     * calls this. A refused file leaves the rows busy, and the work that goes on frees them.
     */
    private fun canStart(): Boolean =
        dataJob?.isActive != true && pending == null && !runs.run.value.running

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

    /**
     * Follows [runs] and the screen's pending effects. Each end that this ViewModel hasn't shown
     * yet shows its message, oldest first, and is reported shown to [runs] once its effect has left
     * pendingEffects, so a ViewModel cleared before the screen showed it leaves it to the next one.
     * The ends come before the run, because DataEnded frees the rows: a run keeps them busy, and a
     * run that this ViewModel saw frees them when it ends, also when another ViewModel showed its
     * end.
     */
    private fun followRuns() {
        viewModelScope.launch {
            runs.run.collect { run ->
                for (ended in run.ends) {
                    if (ended !in shownEnds.values) showEnd(ended)
                }
                if (run.running) {
                    sawRunning = true
                    dispatch(SettingsIntent.DataRunning(true))
                } else {
                    if (sawRunning && dataJob?.isActive != true) {
                        dispatch(SettingsIntent.DataRunning(false))
                    }
                    sawRunning = false
                }
            }
        }
        viewModelScope.launch {
            pendingEffects.collect { effects ->
                val ids = effects.mapTo(HashSet()) { it.id }
                val gone = shownEnds.keys.filter { it !in ids }
                for (id in gone) {
                    shownEnds.remove(id)?.let(runs::shown)
                }
            }
        }
    }

    /** Shows [ended]'s message, and remembers which pending effect shows it. */
    private fun showEnd(ended: UserDataRun.Ended) {
        val effect = SettingsEffect.ShowData(ended.end.message())
        dispatch(SettingsIntent.DataEnded(effect.message))
        // dispatch added the effect last, on this thread.
        pendingEffects.value.lastOrNull { it.effect == effect }?.let { shownEnds[it.id] = ended }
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
                            retention.retention.map { SettingsIntent.RetentionRead(it) },
                        )
                    } else {
                        emptyFlow()
                    }
                }
                .collect(::dispatch)
        }
    }
}

/** The message of an export's or an import's [UserDataEnd]. */
private fun UserDataEnd.message(): DataMessage =
    when (this) {
        UserDataEnd.EXPORTED -> DataMessage.EXPORTED
        UserDataEnd.EXPORT_FAILED -> DataMessage.EXPORT_FAILED
        UserDataEnd.IMPORTED -> DataMessage.IMPORTED
        UserDataEnd.IMPORT_FAILED -> DataMessage.IMPORT_FAILED
    }
