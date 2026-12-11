package io.github.dewfallapp.core.data.userdata

import io.github.dewfallapp.core.data.database.ApplicationScope
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The export or import that [UserDataRuns] holds. */
sealed interface UserDataRun {
    /** Nothing runs, and no end waits to be shown. */
    data object Idle : UserDataRun

    /** An export or an import runs. */
    data object Running : UserDataRun

    /**
     * The last run ended as [end], and no screen has shown it yet. [number] counts the runs, so two
     * ends in a row are different values.
     */
    data class Ended(val end: UserDataEnd, val number: Long) : UserDataRun
}

/** How an export or an import that [UserDataRuns] ran ended. */
enum class UserDataEnd {
    EXPORTED,
    EXPORT_FAILED,
    IMPORTED,
    IMPORT_FAILED,
}

/**
 * Runs one export or import at a time in the app-wide scope, and keeps how it ended until a screen
 * has shown it, so the Settings screen shows the message also when its ViewModel was cleared while
 * the run went on, such as when Android destroyed the activity, and refuses a second run meanwhile,
 * as the data-export spec's "Export and import run one at a time" says. It follows UploadsChecker's
 * pattern: a call that starts the work and returns at once, on a singleton that holds the state.
 * The state is in memory only, so a process death drops a run and an end that wasn't shown.
 *
 * It logs nothing. The picked file's URI, which is user data, stays inside the running coroutine
 * and never goes into [run]. See docs/architecture.md#the-export-and-import and ADR 0007.
 */
@Singleton
class UserDataRuns
@Inject
constructor(
    private val repository: UserDataRepository,
    @ApplicationScope private val scope: CoroutineScope,
) {
    private val mutableRun = MutableStateFlow<UserDataRun>(UserDataRun.Idle)
    private val runs = AtomicLong()

    /** The run, or how the last one ended until [shown] is called with that end. */
    val run: StateFlow<UserDataRun> = mutableRun.asStateFlow()

    /** Starts exporting to [file], unless a run goes on. Whether it started. */
    fun export(file: String): Boolean = start {
        when (repository.export(file)) {
            ExportResult.EXPORTED -> UserDataEnd.EXPORTED
            ExportResult.FAILED -> UserDataEnd.EXPORT_FAILED
        }
    }

    /** Starts importing [pending], unless a run goes on. Whether it started. */
    fun import(pending: PendingImport): Boolean = start {
        when (repository.import(pending)) {
            ImportResult.IMPORTED -> UserDataEnd.IMPORTED
            ImportResult.FAILED -> UserDataEnd.IMPORT_FAILED
        }
    }

    /**
     * Forgets [ended] once a screen has shown it. It does nothing when [run] no longer holds that
     * end, so a late call never clears a newer run.
     */
    fun shown(ended: UserDataRun.Ended) {
        mutableRun.compareAndSet(ended, UserDataRun.Idle)
    }

    private fun start(work: suspend () -> UserDataEnd): Boolean {
        while (true) {
            val current = mutableRun.value
            if (current == UserDataRun.Running) return false
            if (mutableRun.compareAndSet(current, UserDataRun.Running)) break
        }
        scope.launch {
            var ended: UserDataRun = UserDataRun.Idle
            try {
                ended = UserDataRun.Ended(work(), runs.incrementAndGet())
            } finally {
                // A run that ends without a result, such as when its scope is cancelled, frees the
                // rows instead of leaving them busy for good.
                mutableRun.value = ended
            }
        }
        return true
    }
}
