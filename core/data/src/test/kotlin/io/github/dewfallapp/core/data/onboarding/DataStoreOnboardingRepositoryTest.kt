package io.github.dewfallapp.core.data.onboarding

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import io.github.dewfallapp.core.logging.LogLevel
import io.github.dewfallapp.core.logging.LogWriter
import io.github.dewfallapp.core.logging.Logger
import java.io.File
import java.io.IOException
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

/**
 * A store in memory that can hold its writes until [gate] completes, fail its writes, or fail its
 * reads, for the cases a real file can't give on demand.
 */
private class FakeStore(
    private val gate: CompletableDeferred<Unit>? = null,
    private val failWrites: Boolean = false,
    private val failReads: Boolean = false,
) : DataStore<Preferences> {
    private val state = MutableStateFlow(emptyPreferences())

    override val data: Flow<Preferences> =
        if (failReads) flow { throw IOException("unreadable") } else state

    override suspend fun updateData(
        transform: suspend (t: Preferences) -> Preferences,
    ): Preferences {
        gate?.await()
        if (failWrites) throw IOException("full disk")
        return transform(state.value).also { state.value = it }
    }
}

// runCurrent is still marked experimental.
@OptIn(ExperimentalCoroutinesApi::class)
class DataStoreOnboardingRepositoryTest {
    private val folder: File = createTempDirectory("settings").toFile()
    private val lines = mutableListOf<String>()
    private val logger = Logger(LogWriter { _, _, text -> lines += text }, LogLevel.DEBUG)

    @AfterTest
    fun tearDown() {
        folder.deleteRecursively()
    }

    /** A real store on a file in [folder], as SettingsModule builds it, in [scope]. */
    private fun fileStore(scope: CoroutineScope): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
            scope = scope,
            produceFile = { File(folder, "settings.preferences_pb") },
        )

    @Test
    fun `onboarding hasn't ended at first`() = runTest {
        val repository = DataStoreOnboardingRepository(fileStore(backgroundScope), this, logger)

        assertFalse(repository.ended.first())
    }

    @Test
    fun `onboarding has ended after end`() = runTest {
        val repository = DataStoreOnboardingRepository(fileStore(backgroundScope), this, logger)

        repository.end()

        assertTrue(repository.ended.first())
        assertEquals(listOf("Onboarding ended"), lines)
    }

    @Test
    fun `a file that can't be parsed counts as not ended, and is replaced`() = runTest {
        // Field 15 with wire type 7, which protobuf doesn't have, so parsing fails at once.
        File(folder, "settings.preferences_pb").writeBytes(byteArrayOf(0x7f, 0x01, 0x02, 0x03))
        val repository = DataStoreOnboardingRepository(fileStore(backgroundScope), this, logger)

        assertFalse(repository.ended.first())
        repository.end()
        assertTrue(repository.ended.first())
    }

    @Test
    fun `a read that fails counts as not ended and is logged`() = runTest {
        val repository = DataStoreOnboardingRepository(FakeStore(failReads = true), this, logger)

        assertFalse(repository.ended.first())
        assertEquals(1, lines.size)
        assertTrue(lines.single().startsWith("Settings unreadable, onboarding counts as not ended"))
    }

    @Test
    fun `a write finishes after its caller is cancelled`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val store = FakeStore(gate = gate)
        val repository = DataStoreOnboardingRepository(store, backgroundScope, logger)

        val caller = launch { repository.end() }
        runCurrent()
        caller.cancel()
        gate.complete(Unit)
        runCurrent()

        assertTrue(repository.ended.first())
    }

    @Test
    fun `a write that fails is logged and not thrown`() = runTest {
        val repository = DataStoreOnboardingRepository(FakeStore(failWrites = true), this, logger)

        repository.end()

        assertFalse(repository.ended.first())
        assertEquals(1, lines.size)
        assertTrue(lines.single().startsWith("Onboarding end not saved"))
    }

    @Test
    fun `the key is the one the store already holds`() = runTest {
        val store = FakeStore()
        store.updateData { mutablePreferencesOf(ONBOARDING_ENDED to true) }
        val repository = DataStoreOnboardingRepository(store, this, logger)

        assertTrue(repository.ended.first())
    }
}
