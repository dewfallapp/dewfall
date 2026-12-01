package io.github.dewfallapp.feature.settings.ui

import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.dewfallapp.core.data.storage.StorageLimitRepository
import io.github.dewfallapp.core.mvi.MviViewModel
import io.github.dewfallapp.feature.settings.logic.SettingsIntent
import io.github.dewfallapp.feature.settings.logic.SettingsReducer
import io.github.dewfallapp.feature.settings.logic.SettingsState
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingCommand
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * How long the screen goes on reading after it stops collecting its state, so a configuration
 * change doesn't start the read again, as Android's state production guide does.
 */
private const val STOP_TIMEOUT_MS = 5_000L

/**
 * Reads the storage limit while the screen collects its state, and for [STOP_TIMEOUT_MS] after, and
 * dispatches each answer as [SettingsIntent.LimitRead]. The repository's Flow never throws: it
 * gives the default while the settings can't be read. A choice is saved through the repository,
 * whose write logs and swallows its own failure, so the row then keeps the limit the phone holds.
 *
 * It takes no dispatcher, because the repository is main-safe, and no Logger, because the limit is
 * user data and the repository logs what there is to log.
 */
@HiltViewModel
internal class SettingsViewModel @Inject constructor(private val limits: StorageLimitRepository) :
    MviViewModel<SettingsState, SettingsIntent, Nothing>(SettingsState(), SettingsReducer) {

    init {
        readWhileShown()
    }

    override fun runSideEffects(intent: SettingsIntent) {
        if (intent is SettingsIntent.ChooseLimit) {
            viewModelScope.launch { limits.set(intent.limit) }
        }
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
                        limits.limit.map<_, SettingsIntent> { SettingsIntent.LimitRead(it) }
                    } else {
                        emptyFlow()
                    }
                }
                .collect(::dispatch)
        }
    }
}
