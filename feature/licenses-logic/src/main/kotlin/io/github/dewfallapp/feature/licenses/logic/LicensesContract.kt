package io.github.dewfallapp.feature.licenses.logic

import io.github.dewfallapp.core.model.LicensedProject
import io.github.dewfallapp.core.model.ProjectLicense
import io.github.dewfallapp.core.mvi.MviEffect
import io.github.dewfallapp.core.mvi.MviIntent
import io.github.dewfallapp.core.mvi.MviState

/** The state of a licenses screen, which shows either the list or one project. */
sealed interface LicensesState : MviState {
    /** The app's files are being read. */
    data object Loading : LicensesState

    /** The list of everything the app ships. */
    data class Projects(val projects: List<LicensedProject>) : LicensesState

    /** One project's copyright lines, links, notices and license. */
    data class Project(val license: ProjectLicense) : LicensesState

    /** The app's files couldn't be read. */
    data object Failed : LicensesState
}

/**
 * What happens on a licenses screen. Opening a project, a link that opens and back change no state,
 * so they go to the app's navigation and have no intent.
 */
sealed interface LicensesIntent : MviIntent {
    /** The list was read. */
    data class ProjectsRead(val projects: List<LicensedProject>) : LicensesIntent

    /** One project was read. */
    data class ProjectRead(val license: ProjectLicense) : LicensesIntent

    /** The read failed. */
    data object ReadFailed : LicensesIntent

    /** The user tapped "Try again". */
    data object TryAgain : LicensesIntent

    /** The user tapped a link, and no app could open it. */
    data object LinkNotOpened : LicensesIntent
}

/** What a licenses screen shows once. */
sealed interface LicensesEffect : MviEffect {
    /** "No app can open this link." */
    data object ShowNoApp : LicensesEffect
}
