package io.github.dewfallapp.core.database

import android.database.sqlite.SQLiteDatabase
import androidx.room3.useReaderConnection

/**
 * The detail lines of SQLite's plan for [query], with [args] bound in order. AndroidSQLiteDriver
 * runs only SELECT-like statements as queries, so EXPLAIN QUERY PLAN goes through a plain framework
 * database instead. It gets the same tables and indexes, copied from the Room database's
 * sqlite_master, and the phone's same SQLite library plans the query. The tables that SQLite makes
 * for a full-text table itself, such as `subtitle_lines_fts_segments`, aren't copied, because
 * creating the full-text table makes them again.
 */
internal suspend fun DewfallDatabase.queryPlan(query: String, vararg args: String): List<String> {
    val schema = useReaderConnection { connection ->
        connection.usePrepared(SCHEMA_QUERY) { statement ->
            buildList {
                while (statement.step()) {
                    add(statement.getText(0))
                }
            }
        }
    }
    val plain = SQLiteDatabase.create(null)
    try {
        for (sql in schema) {
            plain.execSQL(sql)
        }
        return plain.rawQuery("EXPLAIN QUERY PLAN $query", args).use { cursor ->
            buildList {
                while (cursor.moveToNext()) {
                    add(cursor.getString(cursor.getColumnIndexOrThrow("detail")))
                }
            }
        }
    } finally {
        plain.close()
    }
}

/** The statements that made the tables and indexes, without a full-text table's own tables. */
private const val SCHEMA_QUERY =
    "SELECT sql FROM sqlite_master AS m WHERE sql IS NOT NULL AND " +
        "type IN ('table', 'index') AND name NOT LIKE 'sqlite_%' AND " +
        "name != 'android_metadata' AND name != 'room_master_table' AND " +
        "NOT EXISTS (SELECT 1 FROM sqlite_master AS v WHERE " +
        "v.sql LIKE 'CREATE VIRTUAL TABLE%' AND " +
        "substr(m.name, 1, length(v.name) + 1) = v.name || '_')"
