package io.github.dewfallapp.core.data.cleanup

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import io.github.dewfallapp.core.data.settings.SETTINGS_READ_RETRY
import io.github.dewfallapp.core.logging.LogLevel
import io.github.dewfallapp.core.logging.LogWriter
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.CleanupSettings
import io.github.dewfallapp.core.model.WatchedCleanup
import java.io.File
import java.io.IOException
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

/**
 * A store in memory whose reads throw while [failReads] is true, and that can hold its writes until
 * [gate] completes, hold only its first write until [firstWriteGate] completes, or fail them, for
 * the cases a real file can't give on demand.
 */
private class FakeStore(
    private val gate: CompletableDeferred<Unit>? = null,
    private val failWrites: Boolean = false,
    private val firstWriteGate: CompletableDeferred<Unit>? = null,
) : DataStore<Preferences> {
    private val state = MutableStateFlow(emptyPreferences())
    private var writes = 0
    var failReads = false

    override val data: Flow<Preferences> = flow {
        if (failReads) throw IOException("unreadable")
        emitAll(state)
    }

    override suspend fun updateData(
        transform: suspend (t: Preferences) -> Preferences,
    ): Preferences {
        gate?.await()
        if (writes++ == 0) firstWriteGate?.await()
        if (failWrites) throw IOException("full disk")
        return transform(state.value).also { state.value = it }
    }
}

// runCurrent and advanceTimeBy are still marked experimental.
@OptIn(ExperimentalCoroutinesApi::class)
class DataStoreCleanupSettingsRepositoryTest {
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
    fun `the settings are the defaults at first`() = runTest {
        val repository =
            DataStoreCleanupSettingsRepository(
                fileStore(backgroundScope),
                this,
                logger,
                CleanupSettingsWrites(),
            )

        assertEquals(CleanupSettings.DEFAULT, repository.settings.first())
        assertEquals(CleanupSettings.DEFAULT, repository.settingsForCleanup.first())
        assertEquals(WatchedCleanup.NEXT_NIGHT, CleanupSettings.DEFAULT.watched)
        assertEquals(false, CleanupSettings.DEFAULT.clearUnwatched)
    }

    @Test
    fun `each choice and the switch are the settings once set`() = runTest {
        val repository =
            DataStoreCleanupSettingsRepository(
                fileStore(backgroundScope),
                this,
                logger,
                CleanupSettingsWrites(),
            )

        for (choice in WatchedCleanup.entries) {
            for (on in listOf(true, false)) {
                repository.setWatched(choice)
                repository.setClearUnwatched(on)

                val expected = CleanupSettings(choice, on)
                assertEquals(expected, repository.settings.first())
                assertEquals(expected, repository.settingsForCleanup.first())
            }
        }
        assertEquals(List(WatchedCleanup.entries.size * 4) { "Cleanup setting changed" }, lines)
    }

    @Test
    fun `each choice is stored under its fixed name`() = runTest {
        val store = FakeStore()
        val repository =
            DataStoreCleanupSettingsRepository(store, this, logger, CleanupSettingsWrites())
        val names =
            mapOf(
                WatchedCleanup.NEXT_NIGHT to "next_night",
                WatchedCleanup.RIGHT_AWAY to "right_away",
                WatchedCleanup.AFTER_A_WEEK to "after_a_week",
                WatchedCleanup.NEVER to "never",
            )

        for ((choice, name) in names) {
            repository.setWatched(choice)
            assertEquals(name, store.data.first()[DELETE_WATCHED])
        }
        repository.setClearUnwatched(true)
        assertEquals(true, store.data.first()[CLEAR_UNWATCHED])
    }

    @Test
    fun `a name of no choice is the default for the screens and nothing for cleanup`() = runTest {
        val store = FakeStore()
        store.updateData {
            mutablePreferencesOf(DELETE_WATCHED to "tomorrow", CLEAR_UNWATCHED to true)
        }
        val repository =
            DataStoreCleanupSettingsRepository(store, this, logger, CleanupSettingsWrites())

        assertEquals(
            CleanupSettings(WatchedCleanup.DEFAULT, clearUnwatched = true),
            repository.settings.first(),
        )
        assertEquals(null, repository.settingsForCleanup.first())
    }

    @Test
    fun `a file that can't be parsed is the defaults, and is replaced`() = runTest {
        // Field 15 with wire type 7, which protobuf doesn't have, so parsing fails at once.
        File(folder, "settings.preferences_pb").writeBytes(byteArrayOf(0x7f, 0x01, 0x02, 0x03))
        val repository =
            DataStoreCleanupSettingsRepository(
                fileStore(backgroundScope),
                this,
                logger,
                CleanupSettingsWrites(),
            )

        assertEquals(CleanupSettings.DEFAULT, repository.settings.first())
        assertEquals(CleanupSettings.DEFAULT, repository.settingsForCleanup.first())
        repository.setWatched(WatchedCleanup.NEVER)
        assertEquals(WatchedCleanup.NEVER, repository.settings.first().watched)
    }

    @Test
    fun `a read that fails is the defaults for the screens and nothing for cleanup`() = runTest {
        val store = FakeStore()
        store.updateData { mutablePreferencesOf(DELETE_WATCHED to "right_away") }
        store.failReads = true
        val repository =
            DataStoreCleanupSettingsRepository(store, this, logger, CleanupSettingsWrites())

        assertEquals(CleanupSettings.DEFAULT, repository.settings.first())
        assertEquals(null, repository.settingsForCleanup.first())
        assertTrue(lines.isNotEmpty())
        assertTrue(lines.all { it.startsWith("Settings unreadable, cleanup") })
    }

    @Test
    fun `after a failed read the stored settings come back, and later changes still arrive`() =
        runTest {
            val store = FakeStore()
            store.updateData { mutablePreferencesOf(DELETE_WATCHED to "after_a_week") }
            store.failReads = true
            val repository =
                DataStoreCleanupSettingsRepository(
                    store,
                    backgroundScope,
                    logger,
                    CleanupSettingsWrites(),
                )
            val forCleanup = mutableListOf<CleanupSettings?>()
            val forScreens = mutableListOf<CleanupSettings>()
            repository.settingsForCleanup.onEach { forCleanup += it }.launchIn(backgroundScope)
            repository.settings.onEach { forScreens += it }.launchIn(backgroundScope)
            runCurrent()

            // Three failures in a row log once for each collector.
            advanceTimeBy(SETTINGS_READ_RETRY * 2)
            runCurrent()
            assertEquals(2, lines.size)

            store.failReads = false
            advanceTimeBy(SETTINGS_READ_RETRY)
            runCurrent()
            repository.setClearUnwatched(true)
            runCurrent()

            val week = CleanupSettings(WatchedCleanup.AFTER_A_WEEK, clearUnwatched = false)
            val weekAndSwitch = CleanupSettings(WatchedCleanup.AFTER_A_WEEK, clearUnwatched = true)
            assertEquals(listOf(null, week, weekAndSwitch), forCleanup)
            assertEquals(listOf(CleanupSettings.DEFAULT, week, weekAndSwitch), forScreens)
        }

    @Test
    fun `a write finishes after its caller is cancelled`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val store = FakeStore(gate = gate)
        val repository =
            DataStoreCleanupSettingsRepository(
                store,
                backgroundScope,
                logger,
                CleanupSettingsWrites(),
            )

        val caller = launch { repository.setWatched(WatchedCleanup.NEVER) }
        runCurrent()
        caller.cancel()
        gate.complete(Unit)
        runCurrent()

        assertEquals(WatchedCleanup.NEVER, repository.settings.first().watched)
    }

    @Test
    fun `a later choice is saved after an earlier one that is still being written`() = runTest {
        val firstWrite = CompletableDeferred<Unit>()
        val store = FakeStore(firstWriteGate = firstWrite)
        val repository =
            DataStoreCleanupSettingsRepository(
                store,
                backgroundScope,
                logger,
                CleanupSettingsWrites(),
            )

        launch { repository.setWatched(WatchedCleanup.NEVER) }
        runCurrent()
        launch { repository.setWatched(WatchedCleanup.AFTER_A_WEEK) }
        runCurrent()
        firstWrite.complete(Unit)
        runCurrent()

        assertEquals(WatchedCleanup.AFTER_A_WEEK, repository.settings.first().watched)
    }

    @Test
    fun `a write that fails is logged and not thrown`() = runTest {
        val repository =
            DataStoreCleanupSettingsRepository(
                FakeStore(failWrites = true),
                this,
                logger,
                CleanupSettingsWrites(),
            )

        repository.setWatched(WatchedCleanup.RIGHT_AWAY)
        repository.setClearUnwatched(true)

        assertEquals(CleanupSettings.DEFAULT, repository.settings.first())
        assertEquals(2, lines.size)
        assertTrue(lines.all { it.startsWith("Cleanup setting not saved") })
    }
}
