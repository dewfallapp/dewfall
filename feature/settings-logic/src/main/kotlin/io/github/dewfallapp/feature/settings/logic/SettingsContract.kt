package io.github.dewfallapp.feature.settings.logic

import io.github.dewfallapp.core.model.CleanupSettings
import io.github.dewfallapp.core.model.StorageLimit
import io.github.dewfallapp.core.model.WatchedCleanup
import io.github.dewfallapp.core.mvi.MviIntent
import io.github.dewfallapp.core.mvi.MviState

/**
 * The Settings screen's state: the storage [limit], null until it is read, whether the storage
 * limit's dialog shows, [choosing], and the [cleanup] settings, null until they are read. See the
 * settings spec in openspec/.
 */
data class SettingsState(
    val limit: StorageLimit? = null,
    val choosing: Boolean = false,
    val cleanup: CleanupSettings? = null,
) : MviState

/** What happens on the Settings screen. */
sealed interface SettingsIntent : MviIntent {
    /** The phone answered that the storage limit is [limit]. */
    data class LimitRead(val limit: StorageLimit) : SettingsIntent

    /** The user tapped the "Storage limit" row. */
    data object OpenLimit : SettingsIntent

    /** The user tapped "Cancel", made the back gesture or tapped outside the dialog. */
    data object CloseLimit : SettingsIntent

    /** The user chose [limit] in the dialog. The ViewModel saves it. */
    data class ChooseLimit(val limit: StorageLimit) : SettingsIntent

    /** The phone answered that the cleanup settings are [settings]. */
    data class CleanupRead(val settings: CleanupSettings) : SettingsIntent

    /** The user chose when watched downloads are deleted. The ViewModel saves it. */
    data class ChooseWatched(val choice: WatchedCleanup) : SettingsIntent

    /** The user turned clearing unwatched downloads [on] or off. The ViewModel saves it. */
    data class SetClearUnwatched(val on: Boolean) : SettingsIntent
}
