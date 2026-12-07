package io.github.dewfallapp.feature.settings.logic

import io.github.dewfallapp.core.mvi.Next
import io.github.dewfallapp.core.mvi.Reducer

/**
 * The Settings screen's reducer. The dialog opens only once the limit is read, so it always has a
 * choice to mark. A choice closes the dialog at once, and the row shows the new limit only when the
 * phone answers with it, so a save that fails leaves the row as the phone holds it. The cleanup
 * settings work the same way: a choice or a toggle changes no state, and the card shows the new
 * value when the phone answers with it. The ViewModel saves one only once the settings are read.
 * The screen has no effects, so its effect type is Nothing.
 */
object SettingsReducer : Reducer<SettingsState, SettingsIntent, Nothing> {
    override fun reduce(
        state: SettingsState,
        intent: SettingsIntent,
    ): Next<SettingsState, Nothing> =
        Next(
            when (intent) {
                is SettingsIntent.LimitRead -> state.copy(limit = intent.limit)
                SettingsIntent.OpenLimit -> {
                    if (state.limit == null) state else state.copy(choosing = true)
                }
                SettingsIntent.CloseLimit,
                is SettingsIntent.ChooseLimit -> state.copy(choosing = false)
                is SettingsIntent.CleanupRead -> state.copy(cleanup = intent.settings)
                is SettingsIntent.ChooseWatched,
                is SettingsIntent.SetClearUnwatched -> state
            },
        )
}
