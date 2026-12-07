package io.github.dewfallapp.feature.settings.ui

import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.dewfallapp.core.data.cleanup.CleanupSettingsRepository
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
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

/**
 * How long the screen goes on reading after it stops collecting its state, so a configuration
 * change doesn't start the read again, as Android's state production guide does.
 */
private const val STOP_TIMEOUT_MS = 5_000L

/**
 * Reads the storage limit and the cleanup settings while the screen collects its state, and for
 * [STOP_TIMEOUT_MS] after, and dispatches each answer as [SettingsIntent.LimitRead] or
 * [SettingsIntent.CleanupRead]. The repositories' Flows never throw: they give the defaults while
 * the settings can't be read. A choice is saved through its repository, whose write logs and
 * swallows its own failure, so the row then keeps the value the phone holds. A cleanup choice or
 * toggle is saved only once the cleanup settings are read, as the card can't be tapped before.
 *
 * It takes no dispatcher, because the repositories are main-safe, and no Logger, because the
 * settings are user data and the repositories log what there is to log.
 */
@HiltViewModel
internal class SettingsViewModel
@Inject
constructor(
    private val limits: StorageLimitRepository,
    private val cleanup: CleanupSettingsRepository,
) : MviViewModel<SettingsState, SettingsIntent, Nothing>(SettingsState(), SettingsReducer) {

    init {
        readWhileShown()
    }

    override fun runSideEffects(intent: SettingsIntent) {
        val cleanupRead = state.value.cleanup != null
        when (intent) {
            is SettingsIntent.ChooseLimit -> viewModelScope.launch { limits.set(intent.limit) }
            is SettingsIntent.ChooseWatched -> {
                if (cleanupRead) viewModelScope.launch { cleanup.setWatched(intent.choice) }
            }
            is SettingsIntent.SetClearUnwatched -> {
                if (cleanupRead) viewModelScope.launch { cleanup.setClearUnwatched(intent.on) }
            }
            else -> Unit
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
                        merge(
                            limits.limit.map { SettingsIntent.LimitRead(it) },
                            cleanup.settings.map { SettingsIntent.CleanupRead(it) },
                        )
                    } else {
                        emptyFlow()
                    }
                }
                .collect(::dispatch)
        }
    }
}
