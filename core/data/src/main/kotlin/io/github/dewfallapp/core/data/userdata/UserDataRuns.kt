package io.github.dewfallapp.core.data.userdata

import io.github.dewfallapp.core.data.database.ApplicationScope
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * What [UserDataRuns] holds: whether an export or an import is [running], and the [ends] of runs
 * that no screen has shown yet, oldest first. A new run leaves the ends that wait, so starting it
 * never drops a message that wasn't shown.
 */
data class UserDataRun(val running: Boolean = false, val ends: List<Ended> = emptyList()) {
    /**
     * A run that ended as [end]. [number] counts the runs, so two ends that read the same are
     * different values.
     */
    data class Ended(val end: UserDataEnd, val number: Long)
}

/** How an export or an import that [UserDataRuns] ran ended. */
enum class UserDataEnd {
    EXPORTED,
    EXPORT_FAILED,
    IMPORTED,
    IMPORT_FAILED,
}

/**
 * Runs one export or import at a time in the app-wide scope, and keeps how each ended until a
 * screen has shown it, so the Settings screen shows the message also when its ViewModel was cleared
 * while the run went on, such as when Android destroyed the activity, and refuses a second run
 * meanwhile, as the data-export spec's "Export and import run one at a time" says. It follows
 * UploadsChecker's pattern: a call that starts the work and returns at once, on a singleton that
 * holds the state. The state is in memory only, so a process death drops a run and an end that
 * wasn't shown.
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
    private val mutableRun = MutableStateFlow(UserDataRun())
    private val runs = AtomicLong()

    /** Whether a run goes on, and each end until [shown] is called with it. */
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
     * end, so a late call changes nothing else.
     */
    fun shown(ended: UserDataRun.Ended) {
        mutableRun.update { it.copy(ends = it.ends - ended) }
    }

    private fun start(work: suspend () -> UserDataEnd): Boolean {
        while (true) {
            val current = mutableRun.value
            if (current.running) return false
            if (mutableRun.compareAndSet(current, current.copy(running = true))) break
        }
        scope.launch {
            var ended: UserDataRun.Ended? = null
            try {
                ended = UserDataRun.Ended(work(), runs.incrementAndGet())
            } finally {
                // A run that ends without a result, such as when its scope is cancelled, frees the
                // rows instead of leaving them busy for good, and adds no end.
                val end = ended
                mutableRun.update {
                    it.copy(running = false, ends = if (end == null) it.ends else it.ends + end)
                }
            }
        }
        return true
    }
}
