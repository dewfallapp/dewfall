package io.github.dewfallapp.core.database

import android.os.Bundle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeSource
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.runner.RunWith

/**
 * The heavy user's data: this many videos with saved subtitles, each with this many lines, about
 * two hours of speech each, as docs/testing.md#database-tests explains.
 */
private const val VIDEOS = 500
private const val LINES_PER_VIDEO = 1_000

/** The words of a line, from the fixed word list. */
private const val WORDS_PER_LINE = 8

/** In the second case, only this many of the videos, the oldest saved, are marked watched. */
private const val FEW_WATCHED = 50

/** The search's cap plus one, as the repository asks. */
private const val LIMIT = 501

/** The runs that count for each query, after one warm-up run. */
private const val RUNS = 5

/** The bound for one search, as docs/testing.md#database-tests says. */
private const val BOUND_MS = 250L

/** The queries timed, as the query builder writes them, by the status names they report under. */
private val QUERIES =
    mapOf(
        "th" to "\"th*\"",
        "light" to "\"light*\"",
        "light_straightedge" to "\"light*\" \"straightedge*\"",
    )

/**
 * Common English words, some starting with "th", and the two words of the queries, which are rarer.
 */
private val WORDS =
    listOf(
        "the",
        "that",
        "this",
        "there",
        "then",
        "they",
        "think",
        "through",
        "and",
        "a",
        "to",
        "of",
        "in",
        "is",
        "it",
        "you",
        "we",
        "was",
        "for",
        "on",
        "with",
        "as",
        "but",
        "at",
        "be",
        "have",
        "not",
        "are",
        "so",
        "what",
        "can",
        "all",
        "one",
        "about",
        "just",
        "like",
        "out",
        "up",
        "if",
        "do",
        "time",
        "very",
        "here",
        "now",
        "how",
        "some",
        "make",
        "wood",
        "plane",
        "edge",
        "board",
        "glass",
        "star",
        "color",
        "room",
        "reading",
        "window",
        "lamp",
        "shadow",
        "light",
        "straightedge",
    )

/**
 * Times the search on a heavy user's saved subtitles, as docs/testing.md#database-tests describes.
 * It is skipped unless the instrumentation argument `searchTiming` is `true`, because it fills a
 * large database first and its time depends on the device. Run it by hand, as
 * docs/testing.md#database-tests says. For each case and query it reports the median in
 * milliseconds as the instrumentation status `search_<case>_<query>_median_ms`, and fails when a
 * median is at or over the bound. It also reports how long the saves took, as `search_fill_ms`,
 * with no bound.
 */
@RunWith(AndroidJUnit4::class)
class SubtitleSearchTimingTest {
    private val database = inMemoryDatabase()

    @AfterTest fun closeDatabase() = database.close()

    @Test
    fun theSearchStaysUnderItsBound() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("searchTiming") == "true")
        val status = Bundle()
        val filling = TimeSource.Monotonic.markNow()
        fill()
        status.putLong("search_fill_ms", filling.elapsedNow().inWholeMilliseconds)
        val over = mutableListOf<String>()
        markWatched(0 until VIDEOS)
        time("all_watched", status, over)
        for (n in FEW_WATCHED until VIDEOS) {
            database.watchStateDao().markUnwatched(videoId(n), WEDNESDAY)
        }
        time("few_watched", status, over)
        InstrumentationRegistry.getInstrumentation().sendStatus(0, status)
        assertTrue(over.isEmpty(), "At or over $BOUND_MS ms: $over")
    }

    private suspend fun time(case: String, status: Bundle, over: MutableList<String>) {
        val search = database.subtitleSearchDao()
        for ((name, match) in QUERIES) {
            search.search(match, LIMIT)
            val times =
                (1..RUNS).map {
                    val mark = TimeSource.Monotonic.markNow()
                    search.search(match, LIMIT)
                    mark.elapsedNow().inWholeMilliseconds
                }
            val median = times.sorted()[RUNS / 2]
            status.putLong("search_${case}_${name}_median_ms", median)
            status.putString("search_${case}_${name}_runs_ms", times.joinToString(","))
            if (median >= BOUND_MS) over += "$case $name: $median ms"
        }
    }

    /**
     * Saves [VIDEOS] videos' subtitles, the first saved first, each of [LINES_PER_VIDEO] lines of
     * [WORDS_PER_LINE] words picked with a fixed seed.
     */
    private suspend fun fill() {
        val subtitles = database.subtitlesDao()
        val random = Random(seed = 71)
        for (n in 0 until VIDEOS) {
            val id = videoId(n)
            subtitles.want(id)
            val lines =
                (0 until LINES_PER_VIDEO).map { i ->
                    SubtitleLineEntity(
                        videoId = id,
                        startMs = i * 7_000L,
                        endMs = i * 7_000L + 6_000,
                        text = (1..WORDS_PER_LINE).joinToString(" ") { WORDS.random(random) },
                    )
                }
            subtitles.save(
                VideoSubtitlesEntity(
                    videoId = id,
                    state = SubtitlesState.SAVED,
                    title = "Video",
                    savedAt = MONDAY + n.minutes,
                    thumbnails = THUMBNAILS,
                ),
                lines,
            )
        }
    }

    private suspend fun markWatched(range: IntRange) {
        val watch = database.watchStateDao()
        for (n in range) {
            watch.markWatched(videoId(n), TUESDAY + n.minutes)
        }
    }
}
