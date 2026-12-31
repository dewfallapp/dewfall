package io.github.dewfallapp.feature.settings.logic

import io.github.dewfallapp.core.mvi.Next
import io.github.dewfallapp.core.mvi.Reducer

/**
 * The Settings screen's reducer. The dialog opens only once the limit is read, so it always has a
 * choice to mark. A choice closes the dialog at once, and the row shows the new limit only when the
 * phone answers with it, so a save that fails leaves the row as the phone holds it. The cleanup
 * settings work the same way: a choice or a toggle changes no state, and the card shows the new
 * value when the phone answers with it. The ViewModel saves one only once the settings are read.
 * The "Keep subtitles for" dialog works like the storage limit's.
 *
 * A picked file makes the "Your data" rows busy until its export or import ends. A picked file
 * while they are busy changes nothing, and the ViewModel ignores it too. A read file opens the
 * "Import data?" dialog, and the rows wait for the user's answer. Every end shows its message once,
 * as an effect, and frees the rows. An export or import that runs outside the screen keeps the rows
 * busy until it no longer runs; the dialog, while it asks, keeps them busy too.
 *
 * The "Copy debug info" dialog opens once the info is read. The screen copies the text itself, in
 * the tap on "Copy", because an effect can run again after the screen stopped, and a second copy
 * would replace what the user copied since. The effect only shows the message.
 */
object SettingsReducer : Reducer<SettingsState, SettingsIntent, SettingsEffect> {
    override fun reduce(
        state: SettingsState,
        intent: SettingsIntent,
    ): Next<SettingsState, SettingsEffect> =
        when (intent) {
            is SettingsIntent.ExportTo,
            is SettingsIntent.ImportFrom -> Next(state.copy(dataBusy = true))
            is SettingsIntent.ImportAsked -> Next(state.copy(confirm = intent.counts))
            SettingsIntent.ConfirmImport -> Next(state.copy(confirm = null))
            SettingsIntent.CancelImport -> Next(state.copy(dataBusy = false, confirm = null))
            is SettingsIntent.DataRunning -> {
                Next(state.copy(dataBusy = intent.running || state.confirm != null))
            }
            is SettingsIntent.DataEnded -> {
                Next(
                    state.copy(dataBusy = false, confirm = null),
                    listOf(SettingsEffect.ShowData(intent.message)),
                )
            }
            is SettingsIntent.LimitRead,
            SettingsIntent.OpenLimit,
            SettingsIntent.CloseLimit,
            is SettingsIntent.ChooseLimit,
            is SettingsIntent.CleanupRead,
            is SettingsIntent.ChooseWatched,
            is SettingsIntent.SetClearUnwatched -> Next(settingsState(state, intent))
            is SettingsIntent.RetentionRead,
            SettingsIntent.OpenRetention,
            SettingsIntent.CloseRetention,
            is SettingsIntent.ChooseRetention,
            SettingsIntent.OpenDebugInfo,
            is SettingsIntent.DebugInfoRead,
            SettingsIntent.CloseDebugInfo -> Next(dialogState(state, intent))
            is SettingsIntent.DebugInfoCopied -> {
                Next(
                    state.copy(debugInfo = null),
                    listOfNotNull(intent.message?.let(SettingsEffect::ShowCopy)),
                )
            }
        }

    /** The subtitle choice's and the debug info's intents that have no effects. */
    private fun dialogState(state: SettingsState, intent: SettingsIntent): SettingsState =
        when (intent) {
            is SettingsIntent.RetentionRead -> state.copy(retention = intent.retention)
            SettingsIntent.OpenRetention -> {
                if (state.retention == null) state else state.copy(choosingRetention = true)
            }
            SettingsIntent.CloseRetention,
            is SettingsIntent.ChooseRetention -> state.copy(choosingRetention = false)
            is SettingsIntent.DebugInfoRead -> state.copy(debugInfo = intent.info)
            SettingsIntent.CloseDebugInfo -> state.copy(debugInfo = null)
            // OpenDebugInfo, whose read the ViewModel runs, and what reduce handles elsewhere.
            else -> state
        }

    /** The storage limit's and the cleanup settings' intents, which have no effects. */
    private fun settingsState(state: SettingsState, intent: SettingsIntent): SettingsState =
        when (intent) {
            is SettingsIntent.LimitRead -> state.copy(limit = intent.limit)
            SettingsIntent.OpenLimit -> {
                if (state.limit == null) state else state.copy(choosing = true)
            }
            SettingsIntent.CloseLimit,
            is SettingsIntent.ChooseLimit -> state.copy(choosing = false)
            is SettingsIntent.CleanupRead -> state.copy(cleanup = intent.settings)
            // The "Your data", subtitle and debug info intents, which reduce handles before it
            // comes here, and the cleanup choices, which change the state only once the setting is
            // read back.
            is SettingsIntent.ChooseWatched,
            is SettingsIntent.SetClearUnwatched,
            is SettingsIntent.ExportTo,
            is SettingsIntent.ImportFrom,
            is SettingsIntent.ImportAsked,
            SettingsIntent.ConfirmImport,
            SettingsIntent.CancelImport,
            is SettingsIntent.DataEnded,
            is SettingsIntent.DataRunning,
            is SettingsIntent.RetentionRead,
            SettingsIntent.OpenRetention,
            SettingsIntent.CloseRetention,
            is SettingsIntent.ChooseRetention,
            SettingsIntent.OpenDebugInfo,
            is SettingsIntent.DebugInfoRead,
            is SettingsIntent.DebugInfoCopied,
            SettingsIntent.CloseDebugInfo -> state
        }
}
