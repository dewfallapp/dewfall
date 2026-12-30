package io.github.dewfallapp

import androidx.test.ext.junit.runners.AndroidJUnit4
import dagger.hilt.android.testing.HiltAndroidRule
import dagger.hilt.android.testing.HiltAndroidTest
import io.github.dewfallapp.core.data.subtitles.SubtitleSearch
import io.github.dewfallapp.core.database.SubtitleLineEntity
import io.github.dewfallapp.core.database.SubtitlesDao
import io.github.dewfallapp.core.database.SubtitlesState
import io.github.dewfallapp.core.database.VideoSubtitlesEntity
import io.github.dewfallapp.core.database.WatchStateDao
import io.github.dewfallapp.core.model.VideoId
import javax.inject.Inject
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.runner.RunWith

private val MONDAY = Instant.parse("2026-12-28T09:00:00Z")

/** Made-up videos, the first saved a month before the second. */
private val OLDER = VideoId("queryTest01")
private val NEWER = VideoId("queryTest02")

/**
 * What the user types, searched as the app does it: SubtitleSearch builds the match expression and
 * runs it on the phone's own SQLite. SubtitleMatchTest checks only the expression's text, and
 * SubtitleSearchDaoTest writes its expressions by hand, so only this test shows that the words the
 * query builder makes are the words the index holds. It shows no screen, and saves its lines
 * through the DAOs. SubtitleSearchScriptsTest in `:core:database` covers more scripts whose words
 * hold vowel signs.
 */
@HiltAndroidTest
@RunWith(AndroidJUnit4::class)
class SubtitleQueryTest {
    @get:Rule val hilt = HiltAndroidRule(this)

    @Inject lateinit var search: SubtitleSearch
    @Inject lateinit var subtitles: SubtitlesDao
    @Inject lateinit var watchStates: WatchStateDao

    @BeforeTest
    fun inject() {
        hilt.inject()
    }

    /** Saves [lines] for [videoId], one every 10 seconds, and marks it watched. */
    private suspend fun saveWatched(
        vararg lines: String,
        videoId: VideoId = NEWER,
        savedAt: Instant = MONDAY,
    ) {
        subtitles.want(videoId.value)
        subtitles.save(
            VideoSubtitlesEntity(
                videoId = videoId.value,
                state = SubtitlesState.SAVED,
                title = "A made-up video",
                savedAt = savedAt,
            ),
            lines.mapIndexed { index, text ->
                SubtitleLineEntity(
                    videoId = videoId.value,
                    startMs = index * 10_000L,
                    endMs = index * 10_000L + 5_000,
                    text = text,
                )
            },
        )
        watchStates.markWatched(videoId.value, MONDAY + 1.days)
    }

    /** The lines that [query] finds, in the order of the results. */
    private suspend fun found(query: String): List<String> =
        search.search(query).videos.flatMap { it.moments }.map { it.text }

    /** Checks that [query] finds only [line], and highlights exactly [words] in it. */
    private suspend fun assertHighlights(query: String, line: String, vararg words: String) {
        val moment = search.search(query).videos.single().moments.single()
        assertEquals(line, moment.text)
        assertEquals(words.toList(), moment.matches.map { line.substring(it) })
    }

    @Test
    fun everyWordOfTheQueryIsInTheLineInAnyOrder() = runTest {
        val line = "Hold the straightedge against the light"
        saveWatched(line, "a light from above")

        assertHighlights("light straightedge", line, "straightedge", "light")
        assertEquals(emptyList(), found("light lamp"))
    }

    @Test
    fun aWordMatchesTheStartOfAWordAndOneLetterOnlyItself() = runTest {
        saveWatched("two lights", "the lighthouse keeper", "a bright route", "avoid the river")

        assertEquals(listOf("two lights", "the lighthouse keeper"), found("light"))
        assertEquals(emptyList(), found("right"))
        assertEquals(listOf("a bright route"), found("a"))
    }

    @Test
    fun wordsThatLookLikeOperatorsAreWords() = runTest {
        saveWatched("now or never", "now and then", "near 2 lamps")

        assertEquals(listOf("now or never"), found("now OR never"))
        assertEquals(emptyList(), found("now NOT never"))
        assertEquals(listOf("near 2 lamps"), found("NEAR/2"))
        assertEquals(listOf("now and then"), found("then AND now"))
    }

    @Test
    fun punctuationHasNoMeaning() = runTest {
        val lines = arrayOf("the lamp and the light", "a text light came on")
        saveWatched(*lines)

        assertEquals(listOf(lines[0]), found("\"lamp\" -light"))
        for (query in listOf("light*", "^light", "(light", "light\"", "-light", "li\"ght light")) {
            val expected = if (query == "li\"ght light") emptyList() else lines.toList()
            assertEquals(expected, found(query), "for $query")
        }
        // As a column's name, "text:" would find both lines.
        assertEquals(listOf(lines[1]), found("text:light"))
        assertEquals(emptyList(), found("?! --"))
    }

    @Test
    fun theWordsPartsMatchInARow() = runTest {
        saveWatched("don't touch the glass", "don touched a t-square")

        assertEquals(listOf("don't touch the glass"), found("don't"))
    }

    @Test
    fun onlyTheFirstTwentyWordsCount() = runTest {
        val words = ('a'..'y').map { "word$it" }
        val line = words.take(20).joinToString(" ")
        saveWatched(line, words.take(19).joinToString(" "))

        assertEquals(listOf(line), found(words.joinToString(" ")))
    }

    @Test
    fun accentsDoNotMatterOnEitherSide() = runTest {
        // One line has its accent built in, the other as a combining acute accent.
        val builtIn = "The Caf\u00E9 opened"
        val combining = "The Cafe\u0301 closed"
        saveWatched(builtIn, combining)

        assertEquals(listOf(builtIn, combining), found("cafe"))
        assertEquals(listOf(builtIn, combining), found("caf\u00E9"))
        assertEquals(listOf(builtIn, combining), found("cafe\u0301"))
        assertHighlights("cafe closed", combining, "Cafe\u0301", "closed")
        assertHighlights("cafe\u0301 opened", builtIn, "Caf\u00E9", "opened")
    }

    @Test
    fun otherScriptsAreFoundAndHighlightedByWholeWords() = runTest {
        val cyrillic = "Яркий СВЕТ сверху"
        val arabic = "جاء النور من الأعلى"
        val hangul = "안녕하세요 여러분"
        // Written without spaces, so the whole line is one word to the index.
        val japanese = "光が上から来た"
        // A light bulb, one character that takes two indices and four bytes.
        val emoji = "\uD83D\uDCA1 light here"
        saveWatched(cyrillic, arabic, hangul, japanese, emoji)

        assertHighlights("свет", cyrillic, "СВЕТ")
        assertHighlights("النو", arabic, "النور")
        assertHighlights("안녕", hangul, "안녕하세요")
        assertHighlights("光が", japanese, japanese)
        assertHighlights("light", emoji, "light")
    }

    @Test
    fun aWordWithVowelSignsFindsOnlyItselfWhole() = runTest {
        // Hindi for "water" and "to drink", which have the same letters with other vowel signs.
        val water = "\u092A\u093E\u0928\u0940"
        val toDrink = "\u092A\u0940\u0928\u0947"
        saveWatched("$water light", "$toDrink light")

        assertHighlights(water, "$water light", water)
    }

    @Test
    fun theCapKeepsTheNewestSavedVideosAndTheOthersLatestLines() = runTest {
        saveWatched(
            *Array(500) { "light number $it" },
            videoId = OLDER,
            savedAt = MONDAY - 30.days,
        )
        saveWatched(*Array(300) { "light number $it" }, videoId = NEWER)

        val results = search.search("light")

        assertTrue(results.hasMore)
        val starts =
            results.videos.associate { video ->
                video.videoId to video.moments.map { it.start }
            }
        assertEquals((0 until 300).map { (it * 10).seconds }, starts[NEWER])
        assertEquals((300 until 500).map { (it * 10).seconds }, starts[OLDER])
    }
}
