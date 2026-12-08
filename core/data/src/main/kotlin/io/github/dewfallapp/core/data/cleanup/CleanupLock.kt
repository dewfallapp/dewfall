package io.github.dewfallapp.core.data.cleanup

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The one lock that a cleanup run holds from its read of the settings to the end of its delete, and
 * an import holds from its write of the file's settings to the end of its merge. So a run that read
 * the phone's old settings ends before the import's watched marks arrive, and cleanup of those
 * marks always follows the file's settings, as the data-export spec's "Cleanup follows the file's
 * settings" asks. Two cleanup runs never overlap either.
 */
@Singleton
internal class CleanupLock @Inject constructor() {
    private val mutex = Mutex()

    /** Runs [block] while no other holder runs. The lock isn't reentrant. */
    suspend fun <T> withLock(block: suspend () -> T): T = mutex.withLock { block() }
}
