package io.github.dewfallapp.feature.onboarding.ui

import androidx.lifecycle.SavedStateHandle
import io.github.dewfallapp.core.data.battery.BatteryUseReader
import io.github.dewfallapp.core.data.onboarding.OnboardingRepository
import io.github.dewfallapp.core.model.BatteryUse
import io.github.dewfallapp.feature.onboarding.logic.OnboardingIntent
import io.github.dewfallapp.feature.onboarding.logic.OnboardingState
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain

/** A repository whose flag the test sets, and which counts its writes. */
private class FakeRepository(ended: Boolean) : OnboardingRepository {
    val flag = MutableStateFlow(ended)
    var ends = 0
    var reads = 0

    override val ended: Flow<Boolean> = flow {
        reads++
        flag.collect { emit(it) }
    }

    override suspend fun end() {
        ends++
        flag.value = true
    }
}

/** A repository whose first value waits until the test completes [first]. */
private class HeldRepository : OnboardingRepository {
    val first = CompletableDeferred<Boolean>()
    var ends = 0

    override val ended: Flow<Boolean> = flow { emit(first.await()) }

    override suspend fun end() {
        ends++
    }
}

/** A battery setting the test sets, which counts its reads. */
private class FakeBattery(var use: BatteryUse) : BatteryUseReader {
    var reads = 0

    override fun read(): BatteryUse {
        reads++
        return use
    }
}

/**
 * Tests the work OnboardingViewModel runs: the first read of the flag, a read of the battery
 * setting on each StepShown, the one write on End, and the saved "ended" that a restored process
 * starts from. The reducer's own tests cover the state changes.
 */
// setMain, resetMain and UnconfinedTestDispatcher are still marked experimental.
@OptIn(ExperimentalCoroutinesApi::class)
class OnboardingViewModelTest {
    private val battery = FakeBattery(BatteryUse.OPTIMIZED)

    @BeforeTest
    fun setUp() {
        // viewModelScope runs on Dispatchers.Main, which local tests don't have. An unconfined
        // dispatcher runs the first read at once, so the state is set right after construction.
        // Each test's runTest shares this dispatcher's scheduler, as docs/testing.md asks.
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(
        repository: OnboardingRepository,
        savedState: SavedStateHandle = SavedStateHandle(),
    ) = OnboardingViewModel(repository, battery, savedState)

    @Test
    fun `it reads before it knows`() = runTest {
        val viewModel = viewModel(HeldRepository())

        assertEquals(OnboardingState.Reading, viewModel.state.value)
    }

    @Test
    fun `a flag that says not ended shows the step`() = runTest {
        val viewModel = viewModel(FakeRepository(ended = false))

        assertEquals(OnboardingState.BatteryStep(canRunOvernight = null), viewModel.state.value)
    }

    @Test
    fun `a flag that says ended shows the app and saves it`() = runTest {
        val savedState = SavedStateHandle()
        val viewModel = viewModel(FakeRepository(ended = true), savedState)

        assertEquals(OnboardingState.Ended, viewModel.state.value)
        assertEquals(true, savedState.get<Boolean>(ENDED_KEY))
    }

    @Test
    fun `a restored process starts in Ended before any read`() = runTest {
        val repository = FakeRepository(ended = false)
        val viewModel = viewModel(repository, SavedStateHandle(mapOf(ENDED_KEY to true)))

        assertEquals(OnboardingState.Ended, viewModel.state.value)
        assertEquals(0, repository.reads)
    }

    @Test
    fun `each time the step shows, the setting is read again`() = runTest {
        val viewModel = viewModel(FakeRepository(ended = false))

        viewModel.dispatch(OnboardingIntent.StepShown)
        assertEquals(OnboardingState.BatteryStep(canRunOvernight = false), viewModel.state.value)

        battery.use = BatteryUse.UNRESTRICTED
        viewModel.dispatch(OnboardingIntent.StepShown)
        assertEquals(OnboardingState.BatteryStep(canRunOvernight = true), viewModel.state.value)

        battery.use = BatteryUse.RESTRICTED
        viewModel.dispatch(OnboardingIntent.StepShown)
        assertEquals(OnboardingState.BatteryStep(canRunOvernight = false), viewModel.state.value)
        assertEquals(3, battery.reads)
    }

    @Test
    fun `the setting isn't read before the step or after it`() = runTest {
        val held = viewModel(HeldRepository())
        held.dispatch(OnboardingIntent.StepShown)

        val ended = viewModel(FakeRepository(ended = true))
        ended.dispatch(OnboardingIntent.StepShown)

        assertEquals(0, battery.reads)
    }

    @Test
    fun `End writes once, saves Ended, and the write's update keeps the app`() = runTest {
        val repository = FakeRepository(ended = false)
        val savedState = SavedStateHandle()
        val viewModel = viewModel(repository, savedState)

        viewModel.dispatch(OnboardingIntent.End)
        viewModel.dispatch(OnboardingIntent.End)

        assertEquals(OnboardingState.Ended, viewModel.state.value)
        assertEquals(1, repository.ends)
        assertEquals(true, savedState.get<Boolean>(ENDED_KEY))
    }

    @Test
    fun `End before the step writes nothing`() = runTest {
        val repository = HeldRepository()
        val savedState = SavedStateHandle()
        val viewModel = viewModel(repository, savedState)

        viewModel.dispatch(OnboardingIntent.End)

        assertEquals(OnboardingState.Reading, viewModel.state.value)
        assertEquals(0, repository.ends)
        assertNull(savedState.get<Boolean>(ENDED_KEY))
    }

    @Test
    fun `a flag that arrives after the step ended keeps the app`() = runTest {
        val repository = HeldRepository()
        val viewModel = viewModel(repository)
        repository.first.complete(false)
        viewModel.dispatch(OnboardingIntent.End)

        viewModel.dispatch(OnboardingIntent.EndedRead(ended = false))

        assertEquals(OnboardingState.Ended, viewModel.state.value)
        assertEquals(1, repository.ends)
    }
}
