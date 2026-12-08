package io.github.dewfallapp.core.data.cleanup

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * The one lock that every write of the cleanup settings holds: each write of
 * DataStoreCleanupSettingsRepository, and an import's write of the file's settings. Its waiters get
 * it in the order they came, so a choice that the user made before an import is saved before the
 * file's settings, never over them, and cleanup after the import follows the file, as the
 * data-export spec's "Cleanup follows the file's settings" asks.
 */
@Singleton
internal class CleanupSettingsWrites @Inject constructor() {
    private val mutex = Mutex()

    /** Runs [block] after the writes that came before it. The lock isn't reentrant. */
    suspend fun <T> withLock(block: suspend () -> T): T = mutex.withLock { block() }
}
