package io.github.dewfallapp.core.data.userdata

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.mutablePreferencesOf
import io.github.dewfallapp.core.data.cleanup.CLEAR_UNWATCHED
import io.github.dewfallapp.core.data.cleanup.CleanupLock
import io.github.dewfallapp.core.data.cleanup.CleanupSettingsWrites
import io.github.dewfallapp.core.data.cleanup.DELETE_WATCHED
import io.github.dewfallapp.core.data.cleanup.DataStoreCleanupSettingsRepository
import io.github.dewfallapp.core.data.cleanup.FakeCleanupSettings
import io.github.dewfallapp.core.data.database.FixedClock
import io.github.dewfallapp.core.data.download.FakeDownloadDao
import io.github.dewfallapp.core.data.download.spaceWaitRecord
import io.github.dewfallapp.core.data.storage.DataStoreStorageLimitRepository
import io.github.dewfallapp.core.data.storage.STORAGE_LIMIT_GB
import io.github.dewfallapp.core.data.storage.StorageLimitRepository
import io.github.dewfallapp.core.data.subtitles.KEEP_SUBTITLES
import io.github.dewfallapp.core.data.subtitles.SubtitleRetentionRepository
import io.github.dewfallapp.core.data.takeout.DocumentOpener
import io.github.dewfallapp.core.database.ChannelEntity
import io.github.dewfallapp.core.database.DownloadHistoryEntity
import io.github.dewfallapp.core.database.KeptVideoEntity
import io.github.dewfallapp.core.database.SpaceWaitRow
import io.github.dewfallapp.core.database.SubscriptionRow
import io.github.dewfallapp.core.database.UserDataDao
import io.github.dewfallapp.core.database.UserDataRows
import io.github.dewfallapp.core.database.WatchStateEntity
import io.github.dewfallapp.core.exportfile.ExportFileReader
import io.github.dewfallapp.core.exportfile.ExportFileWriter
import io.github.dewfallapp.core.exportfile.ExportFormat
import io.github.dewfallapp.core.exportfile.ExportRead
import io.github.dewfallapp.core.exportfile.ExportedChannel
import io.github.dewfallapp.core.exportfile.ExportedKeep
import io.github.dewfallapp.core.exportfile.ExportedSettings
import io.github.dewfallapp.core.exportfile.ExportedWatchState
import io.github.dewfallapp.core.exportfile.UserData
import io.github.dewfallapp.core.logging.LogLevel
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.ChannelId
import io.github.dewfallapp.core.model.CleanupSettings
import io.github.dewfallapp.core.model.StorageLimit
import io.github.dewfallapp.core.model.SubtitleRetention
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.core.model.WatchedCleanup
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FilterInputStream
import java.io.FilterOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlin.coroutines.cancellation.CancellationException
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val CHANNEL_A = "UCaaaaaaaaaaaaaaaaaaaaaa"
private const val VIDEO_A = "aaaaaaaaaaa"
private const val VIDEO_B = "bbbbbbbbbbb"
private const val FILE = "content://picked/file"

private val NOW = Instant.parse("2026-12-08T20:15:00Z")

/** The rows of a phone with one of each kind, and an ID that only a damaged database holds. */
private val ROWS =
    UserDataRows(
        subscriptions =
            listOf(
                SubscriptionRow(CHANNEL_A, "Channel A", Instant.parse("2026-11-24T09:00:00Z")),
                SubscriptionRow("not a channel", "Broken", Instant.parse("2026-11-24T09:00:00Z")),
            ),
        watchStates =
            listOf(
                WatchStateEntity(
                    VIDEO_A,
                    positionMs = 61_000,
                    watchedAt = null,
                    updatedAt = Instant.parse("2026-12-01T10:00:00Z"),
                ),
            ),
        kept = listOf(KeptVideoEntity(VIDEO_B, Instant.parse("2026-12-03T08:00:00Z"))),
        hadDownload = listOf(VIDEO_A, VIDEO_B),
    )

/** The data of a file with one of each kind, and the settings [settings]. */
private fun fileData(settings: ExportedSettings) =
    UserData(
        subscriptions =
            listOf(
                ExportedChannel(
                    ChannelId(CHANNEL_A),
                    "Channel A",
                    Instant.parse("2026-11-24T09:00:00Z"),
                ),
            ),
        watchStates =
            listOf(
                ExportedWatchState(
                    VideoId(VIDEO_A),
                    positionMs = 61_000,
                    watchedAt = Instant.parse("2026-12-02T10:00:00Z"),
                    updatedAt = Instant.parse("2026-12-02T10:00:00Z"),
                ),
            ),
        kept = listOf(ExportedKeep(VideoId(VIDEO_B), Instant.parse("2026-12-03T08:00:00Z"))),
        hadDownload = listOf(VideoId(VIDEO_A)),
        settings = settings,
    )

private val FILE_SETTINGS =
    ExportedSettings(
        StorageLimit.GB_20,
        WatchedCleanup.AFTER_A_WEEK,
        clearUnwatched = true,
        keepSubtitles = SubtitleRetention.SIX_MONTHS,
    )

/** A file's bytes, as the export writes them. */
private fun fileBytes(data: UserData): ByteArray =
    ByteArrayOutputStream().also { ExportFileWriter.write(data, NOW, it) }.toByteArray()

/**
 * The database's export and import: [snapshot] is what the export reads, [merged] what imports
 * merged. [failure], when given, is what both throw, and [gate] holds both until it completes.
 */
private class FakeUserDataDao(
    private val rows: UserDataRows = ROWS,
    private val failure: Throwable? = null,
    private val gate: CompletableDeferred<Unit>? = null,
    /** Runs as the merge starts, so a test can see what was already saved. */
    private val onMerge: suspend () -> Unit = {},
) : UserDataDao() {
    val merged = mutableListOf<UserDataRows>()

    override suspend fun snapshot(): UserDataRows {
        gate?.await()
        failure?.let { throw it }
        return rows
    }

    override suspend fun merge(rows: UserDataRows) {
        onMerge()
        gate?.await()
        failure?.let { throw it }
        merged += rows
    }

    override suspend fun subscriptions(): List<SubscriptionRow> = error("Not used")

    override suspend fun watchStates(): List<WatchStateEntity> = error("Not used")

    override suspend fun kept(): List<KeptVideoEntity> = error("Not used")

    override suspend fun hadDownload(): List<String> = error("Not used")

    override suspend fun insertChannelIfMissing(channel: ChannelEntity) = error("Not used")

    override suspend fun insertWatchStateIfMissing(state: WatchStateEntity) = error("Not used")

    override suspend fun replaceWatchStateIfOlder(
        videoId: String,
        positionMs: Long,
        watchedAt: Instant?,
        updatedAt: Instant,
    ) = error("Not used")

    override suspend fun insertKeepIfMissing(keep: KeptVideoEntity) = error("Not used")

    override suspend fun keepEarlier(videoId: String, keptAt: Instant) = error("Not used")

    override suspend fun insertHistoryIfMissing(row: DownloadHistoryEntity) = error("Not used")
}

/** The storage limit for the download engine, null while the settings can't be read. */
private class FakeLimits(initial: StorageLimit? = StorageLimit.DEFAULT) : StorageLimitRepository {
    override val limit: Flow<StorageLimit> = MutableStateFlow(StorageLimit.DEFAULT)
    override val limitForDownloads: Flow<StorageLimit?> = MutableStateFlow(initial)

    override suspend fun set(limit: StorageLimit) = error("Not used")
}

/** How long subtitles are kept, null while the settings can't be read. */
private class FakeRetention(initial: SubtitleRetention? = SubtitleRetention.DEFAULT) :
    SubtitleRetentionRepository {
    override val retention: Flow<SubtitleRetention> = MutableStateFlow(SubtitleRetention.DEFAULT)
    override val retentionForDeletion: Flow<SubtitleRetention?> = MutableStateFlow(initial)

    override suspend fun setRetention(choice: SubtitleRetention) = error("Not used")
}

/** Opens the picked file with [open], which may return null or throw. */
private class FakeOpener(private val open: () -> InputStream?) : DocumentOpener {
    var closed = false

    override fun open(file: String): InputStream? =
        open()?.let {
            object : FilterInputStream(it) {
                override fun close() {
                    closed = true
                    super.close()
                }
            }
        }
}

/** Creates the picked file with [create], which may return null or throw. */
private class FakeCreator(private val create: () -> OutputStream? = { ByteArrayOutputStream() }) :
    DocumentCreator {
    val written = ByteArrayOutputStream()
    var closed = false

    override fun create(file: String): OutputStream? =
        create()?.let { out ->
            object : FilterOutputStream(out) {
                override fun write(b: Int) {
                    out.write(b)
                    written.write(b)
                }

                override fun write(b: ByteArray, off: Int, len: Int) {
                    out.write(b, off, len)
                    written.write(b, off, len)
                }

                override fun close() {
                    closed = true
                    super.close()
                }
            }
        }
}

/**
 * A store in memory, whose writes run on the test's dispatcher, unlike a real file's, and throw
 * [failure] when [failWrites] is true, which a real file can't do on demand.
 */
private class MemoryStore(
    private val failWrites: Boolean = false,
    private val failure: Exception = IOException("full disk"),
) : DataStore<Preferences> {
    private val state = MutableStateFlow(emptyPreferences())
    override val data: Flow<Preferences> = state

    override suspend fun updateData(
        transform: suspend (t: Preferences) -> Preferences,
    ): Preferences {
        if (failWrites) throw failure
        return transform(state.value).also { state.value = it }
    }
}

// runCurrent and advanceUntilIdle are still marked experimental.
@OptIn(ExperimentalCoroutinesApi::class)
class FileUserDataRepositoryTest {
    private val folder: File = createTempDirectory("settings").toFile()
    /** Each log's tag and first line, which holds its message and fields. */
    private val lines = mutableListOf<String>()

    /** Each log in full, with its error's stack trace. */
    private val logged = mutableListOf<String>()
    private val logger =
        Logger(
            { _, tag, text ->
                lines += "$tag ${text.lineSequence().first()}"
                logged += text
            },
            LogLevel.DEBUG,
        )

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

    private fun TestScope.repository(
        dao: UserDataDao = FakeUserDataDao(),
        downloadDao: FakeDownloadDao = FakeDownloadDao(),
        limits: StorageLimitRepository = FakeLimits(),
        cleanup: FakeCleanupSettings = FakeCleanupSettings(),
        retention: SubtitleRetentionRepository = FakeRetention(),
        store: DataStore<Preferences> = fileStore(backgroundScope),
        opener: DocumentOpener = FakeOpener { null },
        creator: DocumentCreator = FakeCreator(),
        cleanupLock: CleanupLock = CleanupLock(),
        settingsWrites: CleanupSettingsWrites = CleanupSettingsWrites(),
    ) =
        FileUserDataRepository(
            dao = dao,
            downloadDao = downloadDao,
            limits = limits,
            cleanup = cleanup,
            retention = retention,
            cleanupLock = cleanupLock,
            settingsWrites = settingsWrites,
            store = store,
            opener = opener,
            creator = creator,
            clock = FixedClock(NOW),
            dispatcher = StandardTestDispatcher(testScheduler),
            externalScope = this,
            logger = logger,
        )

    /** The logs must hold no ID, name or file. See ADR 0007. */
    private fun assertNoUserDataLogged() {
        for (line in logged) {
            for (text in listOf(CHANNEL_A, VIDEO_A, VIDEO_B, "Channel A", FILE)) {
                assertTrue(text !in line, line)
            }
        }
    }

    @Test
    fun `the export writes what the reader reads back`() = runTest {
        val creator = FakeCreator()
        val cleanup =
            FakeCleanupSettings(CleanupSettings(WatchedCleanup.NEVER, clearUnwatched = true))
        val repository =
            repository(
                limits = FakeLimits(StorageLimit.GB_50),
                cleanup = cleanup,
                retention = FakeRetention(SubtitleRetention.ONE_YEAR),
                creator = creator,
            )

        assertEquals(ExportResult.EXPORTED, repository.export(FILE))

        assertTrue(creator.closed)
        val read = ExportFileReader.read(ByteArrayInputStream(creator.written.toByteArray()))
        val expected =
            UserData(
                subscriptions =
                    listOf(
                        ExportedChannel(
                            ChannelId(CHANNEL_A),
                            "Channel A",
                            Instant.parse("2026-11-24T09:00:00Z"),
                        ),
                    ),
                watchStates =
                    listOf(
                        ExportedWatchState(
                            VideoId(VIDEO_A),
                            positionMs = 61_000,
                            watchedAt = null,
                            updatedAt = Instant.parse("2026-12-01T10:00:00Z"),
                        ),
                    ),
                kept =
                    listOf(ExportedKeep(VideoId(VIDEO_B), Instant.parse("2026-12-03T08:00:00Z"))),
                hadDownload = listOf(VideoId(VIDEO_A), VideoId(VIDEO_B)),
                settings =
                    ExportedSettings(
                        StorageLimit.GB_50,
                        WatchedCleanup.NEVER,
                        clearUnwatched = true,
                        keepSubtitles = SubtitleRetention.ONE_YEAR,
                    ),
            )
        assertEquals(ExportRead.Read(expected), read)
        assertTrue(creator.written.toString(Charsets.UTF_8).contains("2026-12-08T20:15:00Z"))
        assertEquals(
            listOf("Dewfall.UserData Export written channels=1 watchStates=1 kept=1 hadDownload=2"),
            lines,
        )
        assertNoUserDataLogged()
    }

    @Test
    fun `an export with no stream fails`() = runTest {
        val repository = repository(creator = FakeCreator { null })

        assertEquals(ExportResult.FAILED, repository.export(FILE))
        assertEquals(listOf("Dewfall.UserData Export couldn't write the file"), lines)
    }

    @Test
    fun `an export whose file can't be opened fails`() = runTest {
        val errors =
            listOf(
                SecurityException("no grant") to "Dewfall.UserData Export couldn't open the file",
                IllegalArgumentException("bad link") to
                    "Dewfall.UserData Export couldn't open the file",
                UnsupportedOperationException("read only") to
                    "Dewfall.UserData Export failed in the file's app",
            )
        for ((error, logged) in errors) {
            lines.clear()
            val repository = repository(creator = FakeCreator { throw error })

            assertEquals(ExportResult.FAILED, repository.export(FILE))
            assertEquals(listOf(logged), lines)
        }
    }

    @Test
    fun `an export whose write fails fails, and closes the file`() = runTest {
        val failing =
            object : OutputStream() {
                override fun write(b: Int) = throw IOException("full disk")
            }
        val creator = FakeCreator { failing }
        val repository = repository(creator = creator)

        assertEquals(ExportResult.FAILED, repository.export(FILE))
        assertTrue(creator.closed)
        assertEquals(listOf("Dewfall.UserData Export couldn't write the file"), lines)
    }

    @Test
    fun `an export fails while the settings can't be read, and creates no file`() = runTest {
        for ((limits, cleanup, retention) in
            listOf(
                Triple(FakeLimits(null), FakeCleanupSettings(), FakeRetention()),
                Triple(FakeLimits(), FakeCleanupSettings(null), FakeRetention()),
                Triple(FakeLimits(), FakeCleanupSettings(), FakeRetention(null)),
            )) {
            lines.clear()
            var created = false
            val creator = FakeCreator {
                created = true
                ByteArrayOutputStream()
            }
            val repository =
                repository(
                    limits = limits,
                    cleanup = cleanup,
                    retention = retention,
                    creator = creator,
                )

            assertEquals(ExportResult.FAILED, repository.export(FILE))
            assertFalse(created)
            assertEquals(listOf("Dewfall.UserData Export couldn't read the settings"), lines)
        }
    }

    @Test
    fun `an export with a list over the most entries fails, and opens no file`() = runTest {
        var created = false
        val creator = FakeCreator {
            created = true
            ByteArrayOutputStream()
        }
        val rows = ROWS.copy(hadDownload = List(ExportFormat.MAX_ENTRIES + 1) { VIDEO_A })
        val repository = repository(dao = FakeUserDataDao(rows), creator = creator)

        assertEquals(ExportResult.FAILED, repository.export(FILE))
        assertFalse(created)
        assertEquals(listOf("Dewfall.UserData Export has a list over the entry limit"), lines)
    }

    @Test
    fun `an export fails when the database fails`() = runTest {
        val repository =
            repository(dao = FakeUserDataDao(failure = IllegalStateException("damaged")))

        assertEquals(ExportResult.FAILED, repository.export(FILE))
        assertEquals(listOf("Dewfall.UserData Export couldn't read the data"), lines)
    }

    @Test
    fun `an export goes on when its caller is cancelled`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val creator = FakeCreator()
        val repository = repository(dao = FakeUserDataDao(gate = gate), creator = creator)

        val caller = backgroundScope.async { repository.export(FILE) }
        runCurrent()
        caller.cancel()
        gate.complete(Unit)
        advanceUntilIdle()

        assertTrue(caller.isCancelled)
        assertTrue(creator.closed)
        assertIs<ExportRead.Read>(
            ExportFileReader.read(ByteArrayInputStream(creator.written.toByteArray())),
        )
    }

    @Test
    fun `reading a file gives its counts, and closes it`() = runTest {
        val opener = FakeOpener { ByteArrayInputStream(fileBytes(fileData(FILE_SETTINGS))) }
        val repository = repository(opener = opener)

        val read = assertIs<ImportRead.Ready>(repository.read(FILE))

        assertEquals(1, read.pending.channels)
        assertEquals(1, read.pending.videos)
        assertEquals(1, read.pending.kept)
        assertTrue(opener.closed)
        assertEquals(
            listOf(
                "Dewfall.UserData Import file read channels=1 watchStates=1 kept=1 hadDownload=1",
            ),
            lines,
        )
        assertNoUserDataLogged()
    }

    @Test
    fun `a file from a newer version is newer`() = runTest {
        val newer = """{"format":"dewfall-export","version":3}""".toByteArray()
        val repository = repository(opener = FakeOpener { ByteArrayInputStream(newer) })

        assertEquals(ImportRead.Newer, repository.read(FILE))
        assertEquals(listOf("Dewfall.UserData Import file is from a newer version"), lines)
    }

    @Test
    fun `a file that isn't an export isn't readable`() = runTest {
        val other = """{"title":"a playlist"}""".toByteArray()
        val repository = repository(opener = FakeOpener { ByteArrayInputStream(other) })

        assertEquals(ImportRead.NotReadable, repository.read(FILE))
        assertEquals(listOf("Dewfall.UserData Import file isn't a readable export"), lines)
    }

    @Test
    fun `a file that can't be opened or read isn't readable`() = runTest {
        val failing =
            object : InputStream() {
                override fun read(): Int = throw IOException("gone")
            }
        val openers =
            listOf(
                FakeOpener { null } to emptyList(),
                FakeOpener { throw SecurityException("no grant") } to
                    listOf("Dewfall.UserData Import couldn't open the file"),
                FakeOpener { throw IllegalArgumentException("bad link") } to
                    listOf("Dewfall.UserData Import couldn't open the file"),
                FakeOpener { failing } to listOf("Dewfall.UserData Import couldn't read the file"),
                FakeOpener { throw IllegalStateException("provider died") } to
                    listOf("Dewfall.UserData Import failed in the file's app"),
            )
        for ((opener, logged) in openers) {
            lines.clear()
            val repository = repository(opener = opener)

            assertEquals(ImportRead.NotReadable, repository.read(FILE))
            assertEquals(logged, lines)
        }
    }

    @Test
    fun `a read whose caller is cancelled stops and logs nothing`() = runTest {
        lateinit var caller: Deferred<ImportRead>
        // Each read cancels the caller, so the next one stops the read part way.
        val endless =
            object : InputStream() {
                override fun read(): Int {
                    caller.cancel()
                    return ' '.code
                }

                override fun read(b: ByteArray, off: Int, len: Int): Int {
                    caller.cancel()
                    b[off] = ' '.code.toByte()
                    return 1
                }
            }
        val opener = FakeOpener { endless }
        val repository = repository(opener = opener)

        caller = backgroundScope.async { repository.read(FILE) }
        // advanceUntilIdle leaves the background scope's work, so run it at the current time.
        runCurrent()

        assertTrue(caller.isCancelled)
        assertFailsWith<CancellationException> { caller.await() }
        assertTrue(opener.closed)
        assertEquals(emptyList(), lines)
    }

    @Test
    fun `an import merges the file and writes its four settings`() = runTest {
        val dao = FakeUserDataDao()
        val downloadDao = FakeDownloadDao()
        val store = fileStore(backgroundScope)
        val opener = FakeOpener { ByteArrayInputStream(fileBytes(fileData(FILE_SETTINGS))) }
        val repository =
            repository(dao = dao, downloadDao = downloadDao, store = store, opener = opener)
        val read = assertIs<ImportRead.Ready>(repository.read(FILE))

        assertEquals(ImportResult.IMPORTED, repository.import(read.pending))

        val expected =
            UserDataRows(
                subscriptions =
                    listOf(
                        SubscriptionRow(
                            CHANNEL_A,
                            "Channel A",
                            Instant.parse("2026-11-24T09:00:00Z"),
                        ),
                    ),
                watchStates =
                    listOf(
                        WatchStateEntity(
                            VIDEO_A,
                            positionMs = 61_000,
                            watchedAt = Instant.parse("2026-12-02T10:00:00Z"),
                            updatedAt = Instant.parse("2026-12-02T10:00:00Z"),
                        ),
                    ),
                kept = listOf(KeptVideoEntity(VIDEO_B, Instant.parse("2026-12-03T08:00:00Z"))),
                hadDownload = listOf(VIDEO_A),
            )
        assertEquals(listOf(expected), dao.merged)
        val settings = store.data.first()
        assertEquals(20, settings[STORAGE_LIMIT_GB])
        assertEquals("after_a_week", settings[DELETE_WATCHED])
        assertEquals(true, settings[CLEAR_UNWATCHED])
        assertEquals("six_months", settings[KEEP_SUBTITLES])
        // 20 GB is higher than the default 10 GB, so the wait for space ends.
        assertEquals(listOf("endSpaceWaitUnder ${StorageLimit.GB_20.bytes}"), downloadDao.calls)
        assertEquals(
            listOf(
                "Dewfall.UserData Import file read channels=1 watchStates=1 kept=1 hadDownload=1",
                "Dewfall.UserData Import merged channels=1 watchStates=1 kept=1 hadDownload=1",
            ),
            lines,
        )
        assertNoUserDataLogged()
    }

    @Test
    fun `an import of a version 1 file leaves the phone's subtitle choice`() = runTest {
        // A version 1 file holds no subtitle choice, so the phone's own stays. See ADR 0013.
        val store = MemoryStore()
        store.updateData { mutablePreferencesOf(KEEP_SUBTITLES to "three_months") }
        val repository = repository(store = store)

        assertEquals(
            ImportResult.IMPORTED,
            repository.import(
                FilePendingImport(fileData(FILE_SETTINGS.copy(keepSubtitles = null))),
            ),
        )

        val settings = store.data.first()
        assertEquals(20, settings[STORAGE_LIMIT_GB])
        assertEquals("after_a_week", settings[DELETE_WATCHED])
        assertEquals(true, settings[CLEAR_UNWATCHED])
        assertEquals("three_months", settings[KEEP_SUBTITLES])
    }

    @Test
    fun `an import with a higher limit ends the wait for space`() = runTest {
        val downloadDao = FakeDownloadDao()
        val store = MemoryStore()
        store.updateData { mutablePreferencesOf(STORAGE_LIMIT_GB to 10) }
        val repository = repository(downloadDao = downloadDao, store = store)

        assertEquals(
            ImportResult.IMPORTED,
            repository.import(FilePendingImport(fileData(FILE_SETTINGS))),
        )

        assertEquals(20, store.data.first()[STORAGE_LIMIT_GB])
        assertEquals(listOf("endSpaceWaitUnder ${StorageLimit.GB_20.bytes}"), downloadDao.calls)
    }

    @Test
    fun `an import whose end of the wait fails ends it later, with no second import`() = runTest {
        val store = MemoryStore()
        store.updateData { mutablePreferencesOf(STORAGE_LIMIT_GB to 10) }
        val wait =
            MutableStateFlow(
                SpaceWaitRow(
                    exists = true,
                    holds = true,
                    notified = true,
                    videos = 2,
                    id = 1,
                    limitBytes = StorageLimit.GB_10.bytes,
                ),
            )
        val downloadDao = FakeDownloadDao(waitRow = wait, failedEnds = 1)
        val limits = DataStoreStorageLimitRepository(store, backgroundScope, downloadDao, logger)
        val record = spaceWaitRecord(downloadDao, limits, backgroundScope, folder)
        val repository = repository(downloadDao = downloadDao, store = store)

        assertEquals(
            ImportResult.IMPORTED,
            repository.import(FilePendingImport(fileData(FILE_SETTINGS))),
        )

        // The end failed, so the row is still there, but it no longer holds under 20 GB.
        assertTrue(lines.any { it.startsWith("Dewfall.UserData Wait for space not ended") })
        val state = record.state().first()
        assertTrue(state.exists)
        assertFalse(state.holds)

        // What SpaceWaitNotice does at such a state ends it, with no second import.
        record.endIfOver(checkNotNull(state.waitId))

        assertFalse(wait.value.exists)
        assertEquals(
            listOf(
                "endSpaceWaitUnder ${StorageLimit.GB_20.bytes}",
                "endSpaceWaitIfOver 1 ${StorageLimit.GB_20.bytes}",
            ),
            downloadDao.calls,
        )
    }

    @Test
    fun `an import with a limit no higher leaves the wait for space`() = runTest {
        // The file's limit is 20 GB: once equal to the phone's, once lower.
        for (phone in listOf(20, 50)) {
            val downloadDao = FakeDownloadDao()
            val store = MemoryStore()
            store.updateData { mutablePreferencesOf(STORAGE_LIMIT_GB to phone) }
            val repository = repository(downloadDao = downloadDao, store = store)

            assertEquals(
                ImportResult.IMPORTED,
                repository.import(FilePendingImport(fileData(FILE_SETTINGS))),
            )

            assertEquals(20, store.data.first()[STORAGE_LIMIT_GB])
            assertEquals(emptyList(), downloadDao.calls)
        }
    }

    @Test
    fun `an import saves the file's settings before its watched marks`() = runTest {
        // The phone deletes watched videos right away, and the file never does. Cleanup reacts to
        // the merged marks, so it must already read the file's choice then, or it could delete a
        // download that the file's setting keeps.
        val store = MemoryStore()
        store.updateData { mutablePreferencesOf(DELETE_WATCHED to "right_away") }
        var atMerge: String? = null
        val dao = FakeUserDataDao(onMerge = { atMerge = store.data.first()[DELETE_WATCHED] })
        val repository = repository(dao = dao, store = store)
        val never = FILE_SETTINGS.copy(deleteWatched = WatchedCleanup.NEVER)

        assertEquals(ImportResult.IMPORTED, repository.import(FilePendingImport(fileData(never))))

        assertEquals("never", atMerge)
        assertEquals(1, dao.merged.size)
    }

    @Test
    fun `a cleanup run started during an import waits until the merge ends`() = runTest {
        // A run that read the phone's settings before the import's save, and deleted after its
        // merge, could delete a download that the file's settings keep. The lock orders them.
        val lock = CleanupLock()
        val events = mutableListOf<String>()
        val mergeGate = CompletableDeferred<Unit>()
        val dao =
            FakeUserDataDao(
                onMerge = {
                    events += "merge started"
                    mergeGate.await()
                    events += "merge ended"
                },
            )
        val repository = repository(dao = dao, cleanupLock = lock)

        val import = async { repository.import(FilePendingImport(fileData(FILE_SETTINGS))) }
        runCurrent()
        val run = async { lock.withLock { events += "cleanup" } }
        runCurrent()
        assertEquals(listOf("merge started"), events)

        mergeGate.complete(Unit)
        assertEquals(ImportResult.IMPORTED, import.await())
        run.await()
        assertEquals(listOf("merge started", "merge ended", "cleanup"), events)
    }

    @Test
    fun `a cleanup choice made before an import is saved before the file's settings`() = runTest {
        // A choice still waiting to be saved when the import wrote, such as Right away, would land
        // over the file's settings and steer cleanup of the imported marks. The shared lock lets
        // it in first.
        val writes = CleanupSettingsWrites()
        val store = fileStore(backgroundScope)
        val settings = DataStoreCleanupSettingsRepository(store, this, logger, writes)
        val repository = repository(store = store, settingsWrites = writes)
        val earlier = CompletableDeferred<Unit>()
        // An earlier write, still saving, which the choice below waits for.
        val held = async { writes.withLock { earlier.await() } }
        runCurrent()

        val choice = async { settings.setWatched(WatchedCleanup.RIGHT_AWAY) }
        runCurrent()
        val import = async { repository.import(FilePendingImport(fileData(FILE_SETTINGS))) }
        runCurrent()
        earlier.complete(Unit)
        held.await()
        choice.await()

        assertEquals(ImportResult.IMPORTED, import.await())
        assertEquals("after_a_week", store.data.first()[DELETE_WATCHED])
        // The choice was saved, not dropped, and before the import.
        val saves = listOf("Cleanup setting changed", "Import merged")
        assertEquals(saves, lines.mapNotNull { line -> saves.firstOrNull { it in line } })
    }

    @Test
    fun `an import whose merge fails keeps the file's settings`() = runTest {
        val store = fileStore(backgroundScope)
        val downloadDao = FakeDownloadDao()
        val repository =
            repository(
                dao = FakeUserDataDao(failure = IllegalStateException("full disk")),
                downloadDao = downloadDao,
                store = store,
            )

        assertEquals(
            ImportResult.FAILED,
            repository.import(FilePendingImport(fileData(FILE_SETTINGS))),
        )

        val settings = store.data.first()
        assertEquals(20, settings[STORAGE_LIMIT_GB])
        assertEquals("after_a_week", settings[DELETE_WATCHED])
        assertEquals(true, settings[CLEAR_UNWATCHED])
        assertEquals("six_months", settings[KEEP_SUBTITLES])
        // 20 GB is higher than the default 10 GB, so the wait for space still ends.
        assertEquals(listOf("endSpaceWaitUnder ${StorageLimit.GB_20.bytes}"), downloadDao.calls)
        assertEquals(listOf("Dewfall.UserData Import couldn't save the data"), lines)
    }

    @Test
    fun `an import whose settings write fails changes nothing`() = runTest {
        val dao = FakeUserDataDao()
        val downloadDao = FakeDownloadDao()
        val repository =
            repository(dao = dao, downloadDao = downloadDao, store = MemoryStore(failWrites = true))

        assertEquals(
            ImportResult.FAILED,
            repository.import(FilePendingImport(fileData(FILE_SETTINGS))),
        )

        assertEquals(emptyList(), dao.merged)
        assertEquals(emptyList(), downloadDao.calls)
        assertEquals(listOf("Dewfall.UserData Import couldn't save the settings"), lines)
    }

    @Test
    fun `an import whose settings write throws another exception changes nothing`() = runTest {
        val dao = FakeUserDataDao()
        val store = MemoryStore(failWrites = true, failure = IllegalStateException("broken"))
        val repository = repository(dao = dao, store = store)

        assertEquals(
            ImportResult.FAILED,
            repository.import(FilePendingImport(fileData(FILE_SETTINGS))),
        )

        assertEquals(emptyList(), dao.merged)
        assertEquals(listOf("Dewfall.UserData Import couldn't save the settings"), lines)
    }

    @Test
    fun `an import goes on when its caller is cancelled`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val dao = FakeUserDataDao(gate = gate)
        val store = MemoryStore()
        val repository = repository(dao = dao, store = store)

        val caller = backgroundScope.async {
            repository.import(FilePendingImport(fileData(FILE_SETTINGS)))
        }
        runCurrent()
        caller.cancel()
        gate.complete(Unit)
        advanceUntilIdle()

        assertTrue(caller.isCancelled)
        assertEquals(1, dao.merged.size)
        assertEquals(20, store.data.first()[STORAGE_LIMIT_GB])
    }

    @Test
    fun `an import of a pending import the repository didn't make fails`() = runTest {
        val dao = FakeUserDataDao()
        val repository = repository(dao = dao)
        val foreign =
            object : PendingImport {
                override val channels = 1
                override val videos = 1
                override val kept = 1
            }

        assertEquals(ImportResult.FAILED, repository.import(foreign))
        assertEquals(emptyList(), dao.merged)
        assertNull(lines.firstOrNull())
    }
}
