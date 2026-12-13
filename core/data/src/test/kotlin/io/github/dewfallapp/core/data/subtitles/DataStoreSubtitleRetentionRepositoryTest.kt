package io.github.dewfallapp.core.data.subtitles

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import io.github.dewfallapp.core.data.cleanup.CleanupSettingsWrites
import io.github.dewfallapp.core.data.settings.SETTINGS_READ_RETRY
import io.github.dewfallapp.core.logging.LogLevel
import io.github.dewfallapp.core.logging.LogWriter
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.SubtitleRetention
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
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
 * A settings store in memory whose reads throw while [failReads] is true, and that can hold its
 * writes until [gate] completes, or fail them, for the cases a real file can't give on demand.
 */
private class RetentionStore(
    private val gate: CompletableDeferred<Unit>? = null,
    private val failWrites: Boolean = false,
) : DataStore<Preferences> {
    private val state = MutableStateFlow(emptyPreferences())
    var failReads = false

    override val data: Flow<Preferences> = flow {
        if (failReads) throw IOException("unreadable")
        emitAll(state)
    }

    override suspend fun updateData(
        transform: suspend (t: Preferences) -> Preferences,
    ): Preferences {
        gate?.await()
        if (failWrites) throw IOException("full disk")
        return transform(state.value).also { state.value = it }
    }
}

// runCurrent and advanceTimeBy are still marked experimental.
@OptIn(ExperimentalCoroutinesApi::class)
class DataStoreSubtitleRetentionRepositoryTest {
    private val lines = mutableListOf<String>()
    private val logger = Logger(LogWriter { _, _, text -> lines += text }, LogLevel.DEBUG)

    @Test
    fun `the choice is forever at first`() = runTest {
        val repository =
            DataStoreSubtitleRetentionRepository(
                RetentionStore(),
                this,
                logger,
                CleanupSettingsWrites(),
            )

        assertEquals(SubtitleRetention.FOREVER, repository.retention.first())
        assertEquals(SubtitleRetention.FOREVER, repository.retentionForDeletion.first())
    }

    @Test
    fun `each choice is stored under its fixed name and read back`() = runTest {
        val store = RetentionStore()
        val repository =
            DataStoreSubtitleRetentionRepository(store, this, logger, CleanupSettingsWrites())
        val names =
            mapOf(
                SubtitleRetention.THREE_MONTHS to "three_months",
                SubtitleRetention.SIX_MONTHS to "six_months",
                SubtitleRetention.ONE_YEAR to "one_year",
                SubtitleRetention.FOREVER to "forever",
            )

        for ((choice, name) in names) {
            repository.setRetention(choice)

            assertEquals(name, store.data.first()[KEEP_SUBTITLES])
            assertEquals(choice, repository.retention.first())
            assertEquals(choice, repository.retentionForDeletion.first())
        }
        // The log names no choice.
        assertEquals(List(names.size) { "Subtitle setting changed" }, lines)
    }

    @Test
    fun `a name of no choice is forever for the screens and nothing for the deletion`() = runTest {
        val store = RetentionStore()
        store.updateData { mutablePreferencesOf(KEEP_SUBTITLES to "two_weeks") }
        val repository =
            DataStoreSubtitleRetentionRepository(store, this, logger, CleanupSettingsWrites())

        assertEquals(SubtitleRetention.FOREVER, repository.retention.first())
        assertNull(repository.retentionForDeletion.first())
    }

    @Test
    fun `a read that fails is forever for the screens and nothing for the deletion`() = runTest {
        val store = RetentionStore()
        store.updateData { mutablePreferencesOf(KEEP_SUBTITLES to "three_months") }
        store.failReads = true
        val repository =
            DataStoreSubtitleRetentionRepository(store, this, logger, CleanupSettingsWrites())

        assertEquals(SubtitleRetention.FOREVER, repository.retention.first())
        assertNull(repository.retentionForDeletion.first())
        assertTrue(lines.isNotEmpty())
        assertTrue(lines.all { it.startsWith("Settings unreadable, subtitle") })
    }

    @Test
    fun `after a failed read the stored choice comes back, and later changes still arrive`() =
        runTest {
            val store = RetentionStore()
            store.updateData { mutablePreferencesOf(KEEP_SUBTITLES to "one_year") }
            store.failReads = true
            val repository =
                DataStoreSubtitleRetentionRepository(
                    store,
                    backgroundScope,
                    logger,
                    CleanupSettingsWrites(),
                )
            val forDeletion = mutableListOf<SubtitleRetention?>()
            val forScreens = mutableListOf<SubtitleRetention>()
            repository.retentionForDeletion.onEach { forDeletion += it }.launchIn(backgroundScope)
            repository.retention.onEach { forScreens += it }.launchIn(backgroundScope)
            runCurrent()

            // Three failures in a row log once for each collector.
            advanceTimeBy(SETTINGS_READ_RETRY * 2)
            runCurrent()
            assertEquals(2, lines.size)

            store.failReads = false
            advanceTimeBy(SETTINGS_READ_RETRY)
            runCurrent()
            repository.setRetention(SubtitleRetention.THREE_MONTHS)
            runCurrent()

            assertEquals(
                listOf(null, SubtitleRetention.ONE_YEAR, SubtitleRetention.THREE_MONTHS),
                forDeletion,
            )
            assertEquals(
                listOf(
                    SubtitleRetention.FOREVER,
                    SubtitleRetention.ONE_YEAR,
                    SubtitleRetention.THREE_MONTHS,
                ),
                forScreens,
            )
        }

    @Test
    fun `a write finishes after its caller is cancelled`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repository =
            DataStoreSubtitleRetentionRepository(
                RetentionStore(gate = gate),
                backgroundScope,
                logger,
                CleanupSettingsWrites(),
            )

        val caller = launch { repository.setRetention(SubtitleRetention.SIX_MONTHS) }
        runCurrent()
        caller.cancel()
        gate.complete(Unit)
        runCurrent()

        assertEquals(SubtitleRetention.SIX_MONTHS, repository.retention.first())
    }

    @Test
    fun `a write waits for the lock that the import's write holds`() = runTest {
        val writes = CleanupSettingsWrites()
        val store = RetentionStore()
        val repository =
            DataStoreSubtitleRetentionRepository(store, backgroundScope, logger, writes)
        val importDone = CompletableDeferred<Unit>()

        launch { writes.withLock { importDone.await() } }
        runCurrent()
        launch { repository.setRetention(SubtitleRetention.ONE_YEAR) }
        runCurrent()
        assertNull(store.data.first()[KEEP_SUBTITLES])

        importDone.complete(Unit)
        runCurrent()
        assertEquals("one_year", store.data.first()[KEEP_SUBTITLES])
    }

    @Test
    fun `a write that fails is logged and not thrown`() = runTest {
        val repository =
            DataStoreSubtitleRetentionRepository(
                RetentionStore(failWrites = true),
                this,
                logger,
                CleanupSettingsWrites(),
            )

        repository.setRetention(SubtitleRetention.THREE_MONTHS)

        assertEquals(SubtitleRetention.FOREVER, repository.retention.first())
        assertEquals(1, lines.size)
        assertTrue(lines.single().startsWith("Subtitle setting not saved"))
    }
}
