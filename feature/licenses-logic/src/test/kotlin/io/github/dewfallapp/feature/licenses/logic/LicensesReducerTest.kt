package io.github.dewfallapp.feature.licenses.logic

import io.github.dewfallapp.core.model.LicenseId
import io.github.dewfallapp.core.model.LicensedProject
import io.github.dewfallapp.core.model.ProjectLicense
import io.github.dewfallapp.core.mvi.Next
import kotlin.test.Test
import kotlin.test.assertEquals

private val PROJECT = LicensedProject("example", "Example", LicenseId.MIT)
private val LICENSE = ProjectLicense(PROJECT, emptyList(), emptyList(), listOf(listOf("Text")))
private val STATES =
    listOf(
        LicensesState.Loading,
        LicensesState.Projects(listOf(PROJECT)),
        LicensesState.Project(LICENSE),
        LicensesState.Failed,
    )

class LicensesReducerTest {
    private fun reduce(state: LicensesState, intent: LicensesIntent) =
        LicensesReducer.reduce(state, intent)

    @Test
    fun `a read shows its result in every state`() {
        for (state in STATES) {
            assertEquals(
                Next(LicensesState.Projects(listOf(PROJECT))),
                reduce(state, LicensesIntent.ProjectsRead(listOf(PROJECT))),
            )
            assertEquals(
                Next(LicensesState.Project(LICENSE)),
                reduce(state, LicensesIntent.ProjectRead(LICENSE)),
            )
            assertEquals(Next(LicensesState.Failed), reduce(state, LicensesIntent.ReadFailed))
        }
    }

    @Test
    fun `try again reads again only after a failure`() {
        for (state in STATES) {
            val expected = if (state == LicensesState.Failed) LicensesState.Loading else state
            assertEquals(Next(expected), reduce(state, LicensesIntent.TryAgain))
        }
    }

    @Test
    fun `a link that no app opens shows the message and keeps the state`() {
        for (state in STATES) {
            assertEquals(
                Next(state, listOf(LicensesEffect.ShowNoApp)),
                reduce(state, LicensesIntent.LinkNotOpened),
            )
        }
    }
}
