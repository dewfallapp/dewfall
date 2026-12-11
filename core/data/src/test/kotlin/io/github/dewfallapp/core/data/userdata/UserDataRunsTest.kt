package io.github.dewfallapp.core.data.userdata

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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
    fun `a run goes from not running to running to its end, for each result`() = runTest {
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
            assertEquals(UserDataRun(), runs.run.value)

            assertTrue(start(runs))
            runCurrent()
            assertEquals(UserDataRun(running = true), runs.run.value)

            data.gate.complete(Unit)
            runCurrent()
            assertFalse(runs.run.value.running)
            assertEquals(listOf(end), runs.run.value.ends.map { it.end })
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
            assertEquals(1, runs.run.value.ends.size)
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
        assertTrue(runs.run.value.running)
        data.gate.complete(Unit)
        runCurrent()

        assertEquals(listOf(UserDataEnd.IMPORTED), runs.run.value.ends.map { it.end })
    }

    @Test
    fun `shown forgets only the end it names, and an end it no longer holds changes nothing`() =
        runTest {
            val data = GatedUserData()
            val runs = runs(data)
            data.gate.complete(Unit)

            runs.export(FILE)
            runCurrent()
            runs.import(Pending)
            runCurrent()
            val (first, second) = runs.run.value.ends
            runs.shown(first)
            assertEquals(UserDataRun(ends = listOf(second)), runs.run.value)

            runs.shown(first)
            assertEquals(UserDataRun(ends = listOf(second)), runs.run.value)
            runs.shown(second)
            assertEquals(UserDataRun(), runs.run.value)
        }

    @Test
    fun `two ends in a row are different values`() = runTest {
        val data = GatedUserData()
        val runs = runs(data)
        data.gate.complete(Unit)

        runs.export(FILE)
        runCurrent()
        runs.export(FILE)
        runCurrent()

        val (first, second) = runs.run.value.ends
        assertEquals(first.end, second.end)
        assertNotEquals(first, second)
    }

    @Test
    fun `a run may start while an end waits to be shown, and keeps that end`() = runTest {
        val data = GatedUserData()
        val runs = runs(data)
        data.gate.complete(Unit)
        runs.export(FILE)
        runCurrent()
        val waiting = runs.run.value.ends

        data.gate = CompletableDeferred()
        assertTrue(runs.import(Pending))
        runCurrent()
        assertEquals(UserDataRun(running = true, ends = waiting), runs.run.value)

        data.gate.complete(Unit)
        runCurrent()
        assertEquals(
            listOf(UserDataEnd.EXPORTED, UserDataEnd.IMPORTED),
            runs.run.value.ends.map { it.end },
        )
    }

    @Test
    fun `a run whose scope is cancelled stops running and adds no end`() = runTest {
        val data = GatedUserData()
        // The test's scheduler with a Job of its own, which the test cancels.
        val scope = CoroutineScope(backgroundScope.coroutineContext + Job())
        val runs = runs(data, scope)

        runs.export(FILE)
        runCurrent()
        assertTrue(runs.run.value.running)
        scope.cancel()
        runCurrent()

        assertEquals(listOf("export $FILE"), data.calls)
        assertEquals(UserDataRun(), runs.run.value)
    }
}

private const val FILE = "content://picked/file"
