package io.github.dewfallapp.core.database

import androidx.room3.testing.MigrationTestHelper
import androidx.room3.useReaderConnection
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.runner.RunWith

/** "Water" and "to drink" in Hindi, as SubtitleSearchScriptsTest uses them. */
private const val WATER = "\u092A\u093E\u0928\u0940"
private const val TO_DRINK = "\u092A\u0940\u0928\u0947"

/**
 * The database files that the committed schema files describe, opened as the app opens its own,
 * with [buildDewfallDatabase]. Room's [MigrationTestHelper] makes each file from its schema file.
 * The file is dewfall.db in the storage of this module's test app, never the Dewfall app's.
 *
 * Room compares the tables with the code only after a migration, or when the file has no
 * room_master_table. Otherwise it compares only the hash in that table. So the tests that compare
 * the tables drop it first. docs/testing.md#database-migration-tests explains this, and has the
 * steps for a schema change.
 */
@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @get:Rule
    val helper =
        MigrationTestHelper(
            instrumentation = instrumentation,
            file = context.getDatabasePath(DATABASE_NAME),
            driver = AndroidSQLiteDriver(),
            databaseClass = DewfallDatabase::class,
        )

    @BeforeTest
    @AfterTest
    fun deleteDatabase() {
        context.deleteDatabase(DATABASE_NAME)
    }

    /** The versions that have a schema file, the oldest first. */
    private fun schemaVersions(): List<Int> =
        checkNotNull(instrumentation.context.assets.list(DewfallDatabase::class.qualifiedName!!))
            .map { it.removeSuffix(".json").toInt() }
            .sorted()

    /** Makes the database file of [version] from its schema file, and runs [change] on it. */
    private suspend fun createFile(version: Int, change: (SQLiteConnection) -> Unit) {
        val connection = helper.createDatabase(version)
        try {
            change(connection)
        } finally {
            connection.close()
        }
    }

    /** Opens the file as the app does, runs [check] and closes it. */
    private suspend fun <T> openAsTheApp(check: suspend (DewfallDatabase) -> T): T {
        val database = buildDewfallDatabase(context)
        try {
            return check(database)
        } finally {
            database.close()
        }
    }

    /** The version of the open file. Reading it makes Room open, migrate and check the file. */
    private suspend fun DewfallDatabase.fileVersion(): Int = useReaderConnection { connection ->
        connection.usePrepared("PRAGMA user_version") {
            it.step()
            it.getLong(0).toInt()
        }
    }

    /**
     * Every version that has a schema file reaches the version in the code and keeps its rows. From
     * version 2 on, this runs every migration, and Room compares the result with the code. The
     * INSERT has to fit `watch_state` at every version. If a later version changes that table so
     * that it no longer fits, choose the INSERT by the version.
     */
    @Test
    fun everySchemaFileOpensAsTheAppsDatabase() = runTest {
        val versions = schemaVersions()
        assertEquals((1..versions.size).toList(), versions)

        for (version in versions) {
            deleteDatabase()
            createFile(version) {
                it.execSQL(
                    "INSERT INTO watch_state (video_id, position_ms, updated_at) " +
                        "VALUES ('${videoId(version)}', 300000, 0)",
                )
            }

            openAsTheApp { database ->
                assertEquals(versions.last(), database.fileVersion(), "from version $version")
                assertEquals(
                    300_000,
                    database.watchStateDao().watchState(videoId(version)).first()?.positionMs,
                    "from version $version",
                )
            }
        }
    }

    /** Every table, column, index, foreign key and full-text option, not only the hash. */
    @Test
    fun theNewestSchemaFileHasTheTablesThatTheCodeExpects() = runTest {
        createFile(schemaVersions().last()) { it.execSQL("DROP TABLE room_master_table") }

        openAsTheApp { assertEquals(schemaVersions().last(), it.fileVersion()) }
    }

    /** Makes the newest file, damages it with [damage], and returns why Room refuses it. */
    private suspend fun refusal(vararg damage: String): String {
        createFile(schemaVersions().last()) { damage.forEach(it::execSQL) }
        val error = assertFailsWith<IllegalStateException> { openAsTheApp { it.fileVersion() } }
        return error.message.orEmpty()
    }

    private fun refusesTheTable(table: String, vararg damage: String) = runTest {
        val message = refusal("DROP TABLE room_master_table", *damage)

        assertContains(message, "invalid schema: $table")
    }

    @Test
    fun aMissingIndexIsRefused() =
        refusesTheTable("videos", "DROP INDEX index_videos_channel_id_published_at")

    @Test
    fun anUnknownColumnIsRefused() =
        refusesTheTable("kept_videos", "ALTER TABLE kept_videos ADD COLUMN extra TEXT")

    @Test
    fun aMissingTableIsRefused() =
        refusesTheTable("download_history", "DROP TABLE download_history")

    /** The same index, but its tokenizer has lost [WORD_MARKS_ARGUMENT]. */
    @Test
    fun anIndexWithAnotherTokenizerIsRefused() =
        refusesTheTable(
            "subtitle_lines_fts",
            "DROP TABLE subtitle_lines_fts",
            "CREATE VIRTUAL TABLE subtitle_lines_fts USING FTS4(`text` TEXT NOT NULL, " +
                "tokenize=unicode61 `remove_diacritics=1`, content=`subtitle_lines`)",
        )

    /** What Room says when the entities change and the version doesn't. */
    @Test
    fun anotherSchemasHashIsRefused() = runTest {
        val message = refusal("UPDATE room_master_table SET identity_hash = 'another'")

        assertContains(message, "Room cannot verify the data integrity")
    }

    /**
     * The rows go in before the app's code opens the file, so the index is filled by the schema
     * file's own triggers and tokenizer. Room doesn't compare triggers, so the other tests can't
     * see them. The INSERTs have to fit the newest version, so a later one may change them.
     */
    @Test
    fun theSearchIndexOfTheNewestSchemaFileWorks() = runTest {
        val video = videoId(1)
        createFile(schemaVersions().last()) {
            it.execSQL(
                "INSERT INTO video_subtitles (video_id, state, thumbnails, tries) " +
                    "VALUES ('$video', 'SAVED', '[]', 0)",
            )
            it.execSQL(
                "INSERT INTO watch_state (video_id, position_ms, watched_at, updated_at) " +
                    "VALUES ('$video', 0, 0, 0)",
            )
            it.execSQL(
                "INSERT INTO subtitle_lines (video_id, start_ms, end_ms, text) " +
                    "VALUES ('$video', 0, 900, '$WATER light'), " +
                    "('$video', 1000, 1900, '$TO_DRINK light')",
            )
        }

        openAsTheApp { database ->
            assertEquals(
                listOf("$WATER light"),
                database.subtitleSearchDao().search("\"$WATER*\"", limit = 10).map { it.text },
            )
        }
    }
}
