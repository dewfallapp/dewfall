package io.github.dewfallapp.core.data.cleanup

import io.github.dewfallapp.core.model.CleanupSettings
import io.github.dewfallapp.core.model.WatchedCleanup
import kotlinx.coroutines.flow.Flow

/**
 * The cleanup settings, kept on the phone in the settings store: when watched downloads are
 * deleted, and whether unwatched ones are cleared after two weeks. See the cleanup and settings
 * specs in openspec/ and ADR 0013. The settings are user data under ADR 0007, so never log them.
 */
interface CleanupSettingsRepository {
    /**
     * The settings, for the screens: the defaults for a missing key, for a stored value that
     * matches no choice, and while the settings can't be read, so a screen always has settings to
     * show. It emits again when the user changes one, and when the settings can be read again. Only
     * an IOException, which is how the settings store reports a read it can't do, counts as
     * unreadable: any other exception is thrown to the collector.
     */
    val settings: Flow<CleanupSettings>

    /**
     * The settings, for cleanup: as [settings], but null while the settings can't be read and while
     * the stored choice matches no choice, so cleanup deletes nothing instead of guessing. It goes
     * on after a failed read, so a later read or change still reaches it. Only an IOException,
     * which is how the settings store reports a read it can't do, counts as unreadable: any other
     * exception is thrown to the collector.
     */
    val settingsForCleanup: Flow<CleanupSettings?>

    /**
     * Saves when watched downloads are deleted. The write runs in the app-wide scope, so it
     * finishes after its caller is cancelled. A write that fails is logged and not thrown.
     */
    suspend fun setWatched(choice: WatchedCleanup)

    /** Saves whether unwatched downloads are cleared after two weeks, as [setWatched] saves. */
    suspend fun setClearUnwatched(on: Boolean)
}
