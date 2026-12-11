package io.github.dewfallapp.core.data.userdata

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

/** A read file, which only the fake repository imports. */
private object Pending : PendingImport {
    override val channels = 1
    override val videos = 2
    override val kept = 3
}

/**
 * A repository that records each call and answers with the results the test sets, once [gate]
 * completes.
 */
private class GatedUserData(
    var exported: ExportResult = ExportResult.EXPORTED,
    var imported: ImportResult = ImportResult.IMPORTED,
) : UserDataRepository {
    val calls = mutableListOf<String>()
    var gate = CompletableDeferred<Unit>()

    override suspend fun export(file: String): ExportResult {
        calls += "export $file"
        gate.await()
        return exported
    }

    override suspend fun read(file: String): ImportRead = error("UserDataRuns never reads")

    override suspend fun import(pending: PendingImport): ImportResult {
        calls += "import"
        gate.await()
        return imported
    }
}

// runCurrent is still marked experimental.
@OptIn(ExperimentalCoroutinesApi::class)
class UserDataRunsTest {
    /** Runs, in a scope of the test's own as the app-wide scope. */
    private fun TestScope.runs(data: UserDataRepository, scope: CoroutineScope = backgroundScope) =
        UserDataRuns(data, scope)

    @Test
    fun `a run goes from idle to running to its end, for each result`() = runTest {
        val cases =
            listOf<Triple<GatedUserData, (UserDataRuns) -> Boolean, UserDataEnd>>(
                Triple(GatedUserData(), { it.export(FILE) }, UserDataEnd.EXPORTED),
                Triple(
                    GatedUserData(exported = ExportResult.FAILED),
                    { it.export(FILE) },
                    UserDataEnd.EXPORT_FAILED,
                ),
                Triple(GatedUserData(), { it.import(Pending) }, UserDataEnd.IMPORTED),
                Triple(
                    GatedUserData(imported = ImportResult.FAILED),
                    { it.import(Pending) },
                    UserDataEnd.IMPORT_FAILED,
                ),
            )
        for ((data, start, end) in cases) {
            val runs = runs(data)
            assertEquals(UserDataRun.Idle, runs.run.value)

            assertTrue(start(runs))
            runCurrent()
            assertEquals(UserDataRun.Running, runs.run.value)

            data.gate.complete(Unit)
            runCurrent()
            assertEquals(end, assertIs<UserDataRun.Ended>(runs.run.value).end)
        }
    }

    @Test
    fun `a second export or import while one runs is refused and never reaches the repository`() =
        runTest {
            val data = GatedUserData()
            val runs = runs(data)

            assertTrue(runs.export(FILE))
            assertFalse(runs.export("content://other"))
            assertFalse(runs.import(Pending))
            runCurrent()
            data.gate.complete(Unit)
            runCurrent()

            assertEquals(listOf("export $FILE"), data.calls)
            assertIs<UserDataRun.Ended>(runs.run.value)
        }

    @Test
    fun `a run goes on in the app-wide scope after its caller's scope is cancelled`() = runTest {
        val data = GatedUserData()
        val runs = runs(data)
        val caller = CoroutineScope(backgroundScope.coroutineContext + Job())

        caller.launch { runs.import(Pending) }
        runCurrent()
        caller.cancel()
        runCurrent()
        assertEquals(UserDataRun.Running, runs.run.value)
        data.gate.complete(Unit)
        runCurrent()

        assertEquals(
            UserDataEnd.IMPORTED,
            assertIs<UserDataRun.Ended>(runs.run.value).end,
        )
    }

    @Test
    fun `shown forgets the end it names, and an older end changes nothing`() = runTest {
        val data = GatedUserData()
        val runs = runs(data)
        data.gate.complete(Unit)

        runs.export(FILE)
        runCurrent()
        val first = assertIs<UserDataRun.Ended>(runs.run.value)
        runs.shown(first)
        assertEquals(UserDataRun.Idle, runs.run.value)

        runs.export(FILE)
        runCurrent()
        val second = assertIs<UserDataRun.Ended>(runs.run.value)
        runs.shown(first)
        assertEquals(second, runs.run.value)
    }

    @Test
    fun `two ends in a row are different values`() = runTest {
        val data = GatedUserData()
        val runs = runs(data)
        data.gate.complete(Unit)

        runs.export(FILE)
        runCurrent()
        val first = runs.run.value
        runs.export(FILE)
        runCurrent()

        assertNotEquals(first, runs.run.value)
    }

    @Test
    fun `a run may start while an end waits to be shown`() = runTest {
        val data = GatedUserData()
        val runs = runs(data)
        data.gate.complete(Unit)
        runs.export(FILE)
        runCurrent()
        assertIs<UserDataRun.Ended>(runs.run.value)

        data.gate = CompletableDeferred()
        assertTrue(runs.import(Pending))
        runCurrent()

        assertEquals(UserDataRun.Running, runs.run.value)
    }

    @Test
    fun `a run whose scope is cancelled goes back to idle, not running`() = runTest {
        val data = GatedUserData()
        // The test's scheduler with a Job of its own, which the test cancels.
        val scope = CoroutineScope(backgroundScope.coroutineContext + Job())
        val runs = runs(data, scope)

        runs.export(FILE)
        runCurrent()
        assertEquals(UserDataRun.Running, runs.run.value)
        scope.cancel()
        runCurrent()

        assertEquals(listOf("export $FILE"), data.calls)
        assertEquals(UserDataRun.Idle, runs.run.value)
    }
}

private const val FILE = "content://picked/file"
