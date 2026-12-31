package io.github.dewfallapp.feature.licenses.ui

import io.github.dewfallapp.core.data.licenses.LicensesRepository
import io.github.dewfallapp.core.model.LicenseId
import io.github.dewfallapp.core.model.LicensedProject
import io.github.dewfallapp.core.model.ProjectLicense
import io.github.dewfallapp.feature.licenses.logic.LicensesEffect
import io.github.dewfallapp.feature.licenses.logic.LicensesIntent
import io.github.dewfallapp.feature.licenses.logic.LicensesState
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

private val PROJECT = LicensedProject("example", "Example", LicenseId.MIT)
private val LICENSE = ProjectLicense(PROJECT, emptyList(), emptyList(), listOf(listOf("Text")))

/** Answers with one project, or null while [fail]. A read waits for [gate]. */
private class FakeLicenses : LicensesRepository {
    var fail = false
    var gate = CompletableDeferred(Unit)
    val reads = mutableListOf<String?>()

    override suspend fun projects(): List<LicensedProject>? = read(null) { listOf(PROJECT) }

    override suspend fun project(id: String): ProjectLicense? = read(id) { LICENSE }

    private suspend fun <T> read(id: String?, answer: () -> T): T? {
        reads += id
        gate.await()
        return if (fail) null else answer()
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class LicensesViewModelTest {
    private val licenses = FakeLicenses()

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `without an ID it reads the list`() = runTest {
        licenses.gate = CompletableDeferred()
        val viewModel = LicensesViewModel(null, licenses)
        assertEquals(LicensesState.Loading, viewModel.state.value)

        licenses.gate.complete(Unit)

        assertEquals(LicensesState.Projects(listOf(PROJECT)), viewModel.state.value)
        assertEquals(listOf<String?>(null), licenses.reads)
    }

    @Test
    fun `with an ID it reads that project`() = runTest {
        val viewModel = LicensesViewModel("example", licenses)

        assertEquals(LicensesState.Project(LICENSE), viewModel.state.value)
        assertEquals(listOf<String?>("example"), licenses.reads)
    }

    @Test
    fun `a read that fails shows it, and try again reads once more`() = runTest {
        licenses.fail = true
        val viewModel = LicensesViewModel("example", licenses)
        assertEquals(LicensesState.Failed, viewModel.state.value)

        licenses.fail = false
        licenses.gate = CompletableDeferred()
        viewModel.dispatch(LicensesIntent.TryAgain)
        viewModel.dispatch(LicensesIntent.TryAgain)
        assertEquals(LicensesState.Loading, viewModel.state.value)
        licenses.gate.complete(Unit)

        assertEquals(LicensesState.Project(LICENSE), viewModel.state.value)
        assertEquals(2, licenses.reads.size)
    }

    @Test
    fun `try again after a read that worked reads nothing`() = runTest {
        val viewModel = LicensesViewModel(null, licenses)

        viewModel.dispatch(LicensesIntent.TryAgain)

        assertEquals(1, licenses.reads.size)
    }

    @Test
    fun `a link that no app opens stays pending until the screen showed the message`() = runTest {
        val viewModel = LicensesViewModel("example", licenses)

        viewModel.dispatch(LicensesIntent.LinkNotOpened)

        val effect = viewModel.pendingEffects.value.single()
        assertEquals(LicensesEffect.ShowNoApp, effect.effect)
        viewModel.effectHandled(effect.id)
        assertEquals(emptyList(), viewModel.pendingEffects.value)
    }
}
