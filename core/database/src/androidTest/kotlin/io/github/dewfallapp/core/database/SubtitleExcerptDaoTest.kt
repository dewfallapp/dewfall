package io.github.dewfallapp.core.database

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.runner.RunWith

/** How long a test waits for Room's Flow to emit again after a change. */
private const val EMIT_TIMEOUT_MS = 5_000L

/**
 * The query of the saved lines around a match, as the transcript-search spec's saved subtitles
 * screen shows them, on the phone's own SQLite.
 */
@RunWith(AndroidJUnit4::class)
class SubtitleExcerptDaoTest {
    private val database = inMemoryDatabase()
    private val subtitles = database.subtitlesDao()
    private val excerpts = database.subtitleExcerptDao()
    private val watchStates = database.watchStateDao()

    @AfterTest fun closeDatabase() = database.close()

    /** Saves a line for each of [starts], in that order, whose text is its place in it. */
    private suspend fun save(videoId: String, vararg starts: Long) {
        subtitles.want(videoId)
        subtitles.save(
            VideoSubtitlesEntity(
                videoId = videoId,
                state = SubtitlesState.SAVED,
                title = "Reading the color of starlight",
                channelName = "Orbit Hour",
                savedAt = MONDAY,
            ),
            starts.mapIndexed { i, start ->
                SubtitleLineEntity(
                    videoId = videoId,
                    startMs = start,
                    endMs = start + 2_000,
                    text = "$i",
                )
            },
        )
    }

    private suspend fun idOf(videoId: String, text: String): Long =
        subtitles.lines(videoId).single { it.text == text }.id

    /** The texts around the line of [videoId] whose text is [text], with 3 on each side. */
    private suspend fun around(videoId: String, text: String): List<String> =
        excerpts.around(videoId, idOf(videoId, text), 3).first().map { it.text }

    @Test
    fun aMatchHasThreeLinesOnEachSideAndFewerAtTheEnds() = runTest {
        // Another video's lines at the same times never join in.
        save(videoId(2), *LongArray(10) { it * 5_000L })
        save(videoId(1), *LongArray(10) { it * 5_000L })
        save(videoId(3), *LongArray(10) { it * 5_000L })

        assertEquals(listOf("2", "3", "4", "5", "6", "7", "8"), around(videoId(1), "5"))
        assertEquals(listOf("0", "1", "2", "3"), around(videoId(1), "0"))
        assertEquals(listOf("0", "1", "2", "3", "4"), around(videoId(1), "1"))
        assertEquals(listOf("6", "7", "8", "9"), around(videoId(1), "9"))
    }

    @Test
    fun aVideoWithOneLineGivesThatLine() = runTest {
        save(videoId(1), 0)

        assertEquals(listOf("0"), around(videoId(1), "0"))
    }

    @Test
    fun linesThatStartTogetherKeepTheirSavedOrder() = runTest {
        save(videoId(1), 1_000, 5_000, 5_000, 5_000, 5_000, 5_000, 9_000)

        assertEquals(listOf("0", "1", "2", "3", "4", "5"), around(videoId(1), "2"))
        assertEquals(listOf("1", "2", "3", "4", "5", "6"), around(videoId(1), "4"))
    }

    @Test
    fun linesSavedOutOfOrderComeByTheirStart() = runTest {
        save(videoId(1), 9_000, 1_000, 5_000)

        assertEquals(listOf("1", "2", "0"), around(videoId(1), "2"))
    }

    @Test
    fun aLineOfAnotherVideoGivesNothing() = runTest {
        save(videoId(1), 0, 5_000)
        save(videoId(2), 0, 5_000)

        assertEquals(
            emptyList(),
            excerpts.around(videoId(1), idOf(videoId(2), "0"), 3).first(),
        )
    }

    @Test
    fun theRowsHoldTheDetailsAndTheWatchMark() = runTest {
        save(videoId(1), 0, 5_000)
        val id = idOf(videoId(1), "1")

        val unwatched = excerpts.around(videoId(1), id, 3).first().last()
        assertEquals("Reading the color of starlight", unwatched.title)
        assertEquals("Orbit Hour", unwatched.channelName)
        assertEquals(5_000, unwatched.startMs)
        assertNull(unwatched.watchedAt)

        watchStates.markWatched(videoId(1), TUESDAY)
        assertEquals(TUESDAY, excerpts.around(videoId(1), id, 3).first().last().watchedAt)
        watchStates.markUnwatched(videoId(1), WEDNESDAY)
        assertNull(excerpts.around(videoId(1), id, 3).first().last().watchedAt)
    }

    @Test
    fun aDeleteEmptiesTheAnswerAndANewSaveNeverFillsIt() = runTest {
        save(videoId(1), 0, 5_000)
        val old = idOf(videoId(1), "0")
        val answers = Channel<List<String>>(Channel.UNLIMITED)
        val collector =
            launch(Dispatchers.Default) {
                excerpts.around(videoId(1), old, 3).collect { rows ->
                    answers.send(rows.map { it.text })
                }
            }
        suspend fun next() =
            withContext(Dispatchers.Default) { withTimeout(EMIT_TIMEOUT_MS) { answers.receive() } }
        assertEquals(listOf("0", "1"), next())

        subtitles.deleteOlderThan(TUESDAY, maxTries = 6)
        assertEquals(emptyList(), next())

        save(videoId(1), 0, 5_000)
        assertEquals(emptyList(), next())
        assertNotEquals(old, idOf(videoId(1), "0"))
        collector.cancel()
    }

    @Test
    fun theQueryNeverScansTheLines() = runTest {
        val plan = database.queryPlan(EXCERPT_PLAN_QUERY)

        val bothSides = plan.filter { "index_subtitle_lines_video_id_start_ms" in it }
        assertEquals(2, bothSides.size, plan.toString())
        assertTrue(bothSides.all { "video_id=?" in it && "start_ms" in it }, plan.toString())
        assertTrue(plan.none { it.isLineScan() }, plan.toString())
    }

    /** Whether a plan's line reads all of `subtitle_lines`, under its name or an alias. */
    private fun String.isLineScan(): Boolean =
        startsWith("SCAN") &&
            listOf("subtitle_lines", " AS l", " AS a", " AS b", " l", " a", " b").any {
                endsWith(it)
            }
}

/** [EXCERPT_QUERY] with values in place of its names, which plain SQLite would bind by place. */
private val EXCERPT_PLAN_QUERY =
    EXCERPT_QUERY.replace(":lineId", "1").replace(":videoId", "'v'").replace(":each", "3")
