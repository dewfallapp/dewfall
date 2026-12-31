package io.github.dewfallapp.feature.licenses.logic

import io.github.dewfallapp.core.mvi.Next
import io.github.dewfallapp.core.mvi.Reducer

/** The reducer of the licenses screens. "Try again" counts only after a read that failed. */
object LicensesReducer : Reducer<LicensesState, LicensesIntent, LicensesEffect> {
    override fun reduce(
        state: LicensesState,
        intent: LicensesIntent,
    ): Next<LicensesState, LicensesEffect> =
        when (intent) {
            is LicensesIntent.ProjectsRead -> Next(LicensesState.Projects(intent.projects))
            is LicensesIntent.ProjectRead -> Next(LicensesState.Project(intent.license))
            LicensesIntent.ReadFailed -> Next(LicensesState.Failed)
            LicensesIntent.TryAgain -> {
                Next(if (state == LicensesState.Failed) LicensesState.Loading else state)
            }
            LicensesIntent.LinkNotOpened -> Next(state, listOf(LicensesEffect.ShowNoApp))
        }
}
