package io.github.dewfallapp.feature.licenses.ui

import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.dewfallapp.core.data.licenses.LicensesRepository
import io.github.dewfallapp.core.mvi.MviViewModel
import io.github.dewfallapp.feature.licenses.logic.LicensesEffect
import io.github.dewfallapp.feature.licenses.logic.LicensesIntent
import io.github.dewfallapp.feature.licenses.logic.LicensesReducer
import io.github.dewfallapp.feature.licenses.logic.LicensesState
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Reads the list of projects when [id] is null, or the project with [id], once and again after "Try
 * again". The files are part of the app, so they never change while it runs. It takes no
 * dispatcher, because the repository is main-safe, and no Logger, because the repository logs a
 * read that fails.
 */
@HiltViewModel(assistedFactory = LicensesViewModel.Factory::class)
internal class LicensesViewModel
@AssistedInject
constructor(@Assisted private val id: String?, private val repository: LicensesRepository) :
    MviViewModel<LicensesState, LicensesIntent, LicensesEffect>(
        LicensesState.Loading,
        LicensesReducer,
    ) {

    /** The read that runs, if any. */
    private var readJob: Job? = null

    init {
        read()
    }

    override fun runSideEffects(intent: LicensesIntent) {
        if (intent == LicensesIntent.TryAgain && state.value == LicensesState.Loading) read()
    }

    private fun read() {
        if (readJob?.isActive == true) return
        readJob = viewModelScope.launch { dispatch(result()) }
    }

    private suspend fun result(): LicensesIntent =
        if (id == null) {
            repository.projects()?.let(LicensesIntent::ProjectsRead)
        } else {
            repository.project(id)?.let(LicensesIntent::ProjectRead)
        } ?: LicensesIntent.ReadFailed

    @AssistedFactory
    interface Factory {
        fun create(id: String?): LicensesViewModel
    }
}
