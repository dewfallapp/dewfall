package io.github.dewfallapp.core.data.cleanup

import io.github.dewfallapp.core.data.database.ApplicationScope
import io.github.dewfallapp.core.database.DownloadDao
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.WatchedCleanup
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch

/** How long "Right away" cleanup waits after its first failure in a row. */
internal val RIGHT_AWAY_FIRST_WAIT: Duration = 30.seconds

/** The longest it waits, however many failures came in a row. */
internal val RIGHT_AWAY_LONGEST_WAIT: Duration = 30.minutes

/**
 * Runs "Right away" cleanup whenever a watched download is due: while "Right away" is chosen, a
 * finished download marked watched since its request, not kept, and not the video the player holds.
 * It reads the downloads only while "Right away" is chosen. A failure is logged once, and the watch
 * starts again after 30 seconds, then after each next wait doubled up to 30 minutes, until a read
 * or a run succeeds. DewfallApplication starts it once, in the app-wide scope. See the cleanup spec
 * and ADR 0005's note.
 */
@Singleton
class RightAwayCleanup
@Inject
internal constructor(
    private val settings: CleanupSettingsRepository,
    private val held: HeldVideo,
    private val downloadDao: DownloadDao,
    private val cleanup: Cleanup,
    @ApplicationScope private val scope: CoroutineScope,
    logger: Logger,
) {
    private val log = logger.withTag("Cleanup")
    private val started = AtomicBoolean(false)

    /** Starts watching, once for the process. */
    fun start() {
        if (started.compareAndSet(false, true)) scope.launch { watch() }
    }

    /** Watches until its scope ends. */
    @OptIn(ExperimentalCoroutinesApi::class)
    internal suspend fun watch() {
        var wait = RIGHT_AWAY_FIRST_WAIT
        var failing = false
        val succeeded = {
            wait = RIGHT_AWAY_FIRST_WAIT
            failing = false
        }
        settings.settingsForCleanup
            .map { it?.watched == WatchedCleanup.RIGHT_AWAY }
            .distinctUntilChanged()
            .flatMapLatest { rightAway -> if (rightAway) watched() else emptyFlow() }
            .transformLatest<Watched, Unit> { (held, ids) ->
                if (ids.any { it != held }) cleanup.runRightAway()
                succeeded()
            }
            .retryWhen { error, _ ->
                if (error is CancellationException) return@retryWhen false
                if (!failing) {
                    failing = true
                    log.warn("Right away cleanup failed, tried again later", error = error)
                }
                delay(wait)
                wait = minOf(wait * 2, RIGHT_AWAY_LONGEST_WAIT)
                true
            }
            .collect()
    }

    /** The held video's ID and the watched finished downloads' IDs, each time either changes. */
    private fun watched(): Flow<Watched> =
        combine(held.video, downloadDao.watchedFinishedIds()) { video, ids ->
                Watched(video?.value, ids)
            }
            .distinctUntilChanged()

    private data class Watched(val held: String?, val ids: List<String>)
}
