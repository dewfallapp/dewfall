package io.github.dewfallapp.core.data.storage

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import io.github.dewfallapp.core.data.download.FakeDownloadDao
import io.github.dewfallapp.core.data.download.spaceWaitRecord
import io.github.dewfallapp.core.database.SpaceWaitRow
import io.github.dewfallapp.core.logging.LogLevel
import io.github.dewfallapp.core.logging.LogWriter
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.StorageLimit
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
 * [gate] completes or fail them, for the cases a real file can't give on demand.
 */
private class FakeStore(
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

/** A wait for space that holds, whose downloads met [limit]. */
private fun heldAt(limit: StorageLimit) =
    SpaceWaitRow(
        exists = true,
        holds = true,
        notified = true,
        videos = 2,
        id = 1,
        limitBytes = limit.bytes,
    )

// runCurrent and advanceTimeBy are still marked experimental.
@OptIn(ExperimentalCoroutinesApi::class)
class DataStoreStorageLimitRepositoryTest {
    private val folder: File = createTempDirectory("settings").toFile()
    private val lines = mutableListOf<String>()
    private val logger = Logger(LogWriter { _, _, text -> lines += text }, LogLevel.DEBUG)
    private val dao = FakeDownloadDao()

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
    fun `the limit is 10 GB at first`() = runTest {
        val repository =
            DataStoreStorageLimitRepository(fileStore(backgroundScope), this, dao, logger)

        assertEquals(StorageLimit.GB_10, repository.limit.first())
        assertEquals(StorageLimit.GB_10, repository.limitForDownloads.first())
    }

    @Test
    fun `each choice is the limit once set`() = runTest {
        val repository =
            DataStoreStorageLimitRepository(fileStore(backgroundScope), this, dao, logger)

        for (choice in StorageLimit.entries) {
            repository.set(choice)

            assertEquals(choice, repository.limit.first())
            assertEquals(choice, repository.limitForDownloads.first())
        }
        assertEquals(List(StorageLimit.entries.size) { "Storage limit changed" }, lines)
    }

    @Test
    fun `a number that is no choice is the default`() = runTest {
        val store = FakeStore()
        store.updateData { mutablePreferencesOf(STORAGE_LIMIT_GB to 15) }
        val repository = DataStoreStorageLimitRepository(store, this, dao, logger)

        assertEquals(StorageLimit.DEFAULT, repository.limit.first())
        assertEquals(StorageLimit.DEFAULT, repository.limitForDownloads.first())
    }

    @Test
    fun `a file that can't be parsed is the default, and is replaced`() = runTest {
        // Field 15 with wire type 7, which protobuf doesn't have, so parsing fails at once.
        File(folder, "settings.preferences_pb").writeBytes(byteArrayOf(0x7f, 0x01, 0x02, 0x03))
        val repository =
            DataStoreStorageLimitRepository(fileStore(backgroundScope), this, dao, logger)

        assertEquals(StorageLimit.DEFAULT, repository.limit.first())
        repository.set(StorageLimit.GB_20)
        assertEquals(StorageLimit.GB_20, repository.limit.first())
    }

    @Test
    fun `a read that fails is the default for the screens and nothing for downloads`() = runTest {
        val store = FakeStore()
        store.updateData { mutablePreferencesOf(STORAGE_LIMIT_GB to 5) }
        store.failReads = true
        val repository = DataStoreStorageLimitRepository(store, this, dao, logger)

        assertEquals(StorageLimit.DEFAULT, repository.limit.first())
        assertEquals(null, repository.limitForDownloads.first())
        assertTrue(lines.isNotEmpty())
        assertTrue(lines.all { it.startsWith("Settings unreadable, storage limit read again") })
    }

    @Test
    fun `after a failed read the stored limit comes back, and later changes still arrive`() =
        runTest {
            val store = FakeStore()
            store.updateData { mutablePreferencesOf(STORAGE_LIMIT_GB to 5) }
            store.failReads = true
            val repository = DataStoreStorageLimitRepository(store, backgroundScope, dao, logger)
            val forDownloads = mutableListOf<StorageLimit?>()
            val forScreens = mutableListOf<StorageLimit>()
            repository.limitForDownloads.onEach { forDownloads += it }.launchIn(backgroundScope)
            repository.limit.onEach { forScreens += it }.launchIn(backgroundScope)
            runCurrent()

            // Three failures in a row log once for each collector.
            advanceTimeBy(READ_RETRY * 2)
            runCurrent()
            assertEquals(2, lines.size)

            store.failReads = false
            advanceTimeBy(READ_RETRY)
            runCurrent()
            repository.set(StorageLimit.GB_50)
            runCurrent()

            assertEquals(listOf(null, StorageLimit.GB_5, StorageLimit.GB_50), forDownloads)
            assertEquals(
                listOf(StorageLimit.DEFAULT, StorageLimit.GB_5, StorageLimit.GB_50),
                forScreens,
            )
        }

    @Test
    fun `a write finishes after its caller is cancelled`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val store = FakeStore(gate = gate)
        val repository = DataStoreStorageLimitRepository(store, backgroundScope, dao, logger)

        val caller = launch { repository.set(StorageLimit.GB_20) }
        runCurrent()
        caller.cancel()
        gate.complete(Unit)
        runCurrent()

        assertEquals(StorageLimit.GB_20, repository.limit.first())
    }

    @Test
    fun `a write that fails is logged and not thrown`() = runTest {
        val repository =
            DataStoreStorageLimitRepository(FakeStore(failWrites = true), this, dao, logger)

        repository.set(StorageLimit.GB_5)

        assertEquals(StorageLimit.DEFAULT, repository.limit.first())
        assertEquals(1, lines.size)
        assertTrue(lines.single().startsWith("Storage limit not saved"))
    }

    @Test
    fun `a higher limit ends the wait for space, from the default when none is stored`() = runTest {
        val repository = DataStoreStorageLimitRepository(FakeStore(), this, dao, logger)

        repository.set(StorageLimit.GB_20)

        assertEquals(listOf("endSpaceWaitUnder ${StorageLimit.GB_20.bytes}"), dao.calls)
    }

    @Test
    fun `a lower or equal limit ends nothing, and a higher one after it does`() = runTest {
        val repository = DataStoreStorageLimitRepository(FakeStore(), this, dao, logger)

        repository.set(StorageLimit.GB_10)
        repository.set(StorageLimit.GB_5)
        assertEquals(emptyList(), dao.calls)

        repository.set(StorageLimit.GB_10)
        assertEquals(listOf("endSpaceWaitUnder ${StorageLimit.GB_10.bytes}"), dao.calls)
    }

    @Test
    fun `a write that fails ends nothing`() = runTest {
        val repository =
            DataStoreStorageLimitRepository(FakeStore(failWrites = true), this, dao, logger)

        repository.set(StorageLimit.GB_50)

        assertEquals(emptyList(), dao.calls)
    }

    @Test
    fun `an end of the wait that fails is logged and not thrown`() = runTest {
        val failing = FakeDownloadDao(endError = IllegalStateException("Database closed"))
        val repository = DataStoreStorageLimitRepository(FakeStore(), this, failing, logger)

        repository.set(StorageLimit.GB_20)

        assertEquals(StorageLimit.GB_20, repository.limit.first())
        assertTrue(lines.any { it.startsWith("Wait for space not ended") })
    }

    @Test
    fun `a raise whose end of the wait fails ends it later, with no second raise`() = runTest {
        val wait = MutableStateFlow(heldAt(StorageLimit.GB_10))
        val failing = FakeDownloadDao(waitRow = wait, failedEnds = 1)
        val repository = DataStoreStorageLimitRepository(FakeStore(), this, failing, logger)
        val record = spaceWaitRecord(failing, repository, backgroundScope, folder)

        repository.set(StorageLimit.GB_20)

        // The end failed, so the row is still there, but it no longer holds under 20 GB.
        assertTrue(lines.any { it.startsWith("Wait for space not ended") })
        val state = record.state().first()
        assertTrue(state.exists)
        assertFalse(state.holds)

        // What SpaceWaitNotice does at such a state ends it, with no second raise.
        record.endIfOver(checkNotNull(state.waitId))

        assertFalse(wait.value.exists)
        assertEquals(
            listOf(
                "endSpaceWaitUnder ${StorageLimit.GB_20.bytes}",
                "endSpaceWaitIfOver 1 ${StorageLimit.GB_20.bytes}",
            ),
            failing.calls,
        )
    }

    @Test
    fun `a raise not above the limit the wait's downloads met leaves the wait`() = runTest {
        val wait = MutableStateFlow(heldAt(StorageLimit.GB_10))
        val dao = FakeDownloadDao(waitRow = wait)
        val store = FakeStore()
        val repository = DataStoreStorageLimitRepository(store, this, dao, logger)
        val record = spaceWaitRecord(dao, repository, backgroundScope, folder)
        // The user lowered the limit to 5 GB during the wait.
        repository.set(StorageLimit.GB_5)

        repository.set(StorageLimit.GB_10)

        assertTrue(wait.value.exists)
        assertTrue(record.state().first().holds)
        record.endIfOver(1)
        assertTrue(wait.value.exists)
    }

    @Test
    fun `the limit is stored as its gigabytes`() = runTest {
        val store = FakeStore()
        val repository = DataStoreStorageLimitRepository(store, this, dao, logger)

        repository.set(StorageLimit.GB_20)

        assertEquals(20, store.data.first()[STORAGE_LIMIT_GB])
    }
}
