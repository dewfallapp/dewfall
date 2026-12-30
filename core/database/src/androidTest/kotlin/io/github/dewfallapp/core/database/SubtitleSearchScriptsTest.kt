package io.github.dewfallapp.core.database

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.dewfallapp.core.model.isLetterOrDigit
import io.github.dewfallapp.core.model.matchRanges
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith

/** The marks that still separate words, as [WORD_MARKS_ARGUMENT]'s comment lists them. */
private val LEFT_OUT =
    listOf(
        0x0488..0x0489,
        0x20DD..0x20E0,
        0x20E2..0x20E4,
        0xA670..0xA672,
        0xFE00..0xFE0F,
        0xE0100..0xE01EF,
    )

/** How many characters one line of the test of every character holds. */
private const val CHARACTERS_PER_LINE = 100

/**
 * The search in scripts whose words hold vowel signs and other marks, on the phone's own SQLite: a
 * mark is part of its word, as the transcript-search spec says. The match expressions are written
 * as the query builder in `:core:data` writes them. The words are escapes, because marks on their
 * own can't be read.
 */
@RunWith(AndroidJUnit4::class)
class SubtitleSearchScriptsTest {
    private val database = inMemoryDatabase()
    private val search = database.subtitleSearchDao()

    @AfterTest fun closeDatabase() = database.close()

    /** Saves [texts] as the lines of one watched video. */
    private suspend fun saveWatched(texts: List<String>) {
        val video = videoId(1)
        database.subtitlesDao().want(video)
        database
            .subtitlesDao()
            .save(
                VideoSubtitlesEntity(
                    videoId = video,
                    state = SubtitlesState.SAVED,
                    title = "A video",
                    thumbnails = THUMBNAILS,
                    savedAt = MONDAY,
                ),
                texts.mapIndexed { i, text ->
                    SubtitleLineEntity(
                        videoId = video,
                        startMs = i * 1_000L,
                        endMs = i * 1_000L + 900,
                        text = text,
                    )
                },
            )
        database.watchStateDao().markWatched(video, TUESDAY)
    }

    /** The places that [match] finds, by the text of their line. */
    private suspend fun places(match: String): Map<String, List<IntRange>> =
        search.search(match, limit = 500).associate {
            it.text to matchRanges(it.text, it.matchOffsets)
        }

    /**
     * A search for [word] finds it and [longer], which starts with it, each from its first
     * character to its last, and not [similar], which has the same letters with other marks.
     */
    private fun findsOnlyItsOwnWords(word: String, longer: String, similar: String) = runTest {
        saveWatched(listOf("$word light", "a $longer", "$similar light"))

        assertEquals(
            mapOf(
                "$word light" to listOf(word.indices),
                "a $longer" to listOf(2 until 2 + longer.length),
            ),
            places("\"$word*\""),
        )
    }

    /** "Water", the city Panipat, and "to drink". */
    @Test
    fun aHindiWordFindsOnlyItsOwnWords() =
        findsOnlyItsOwnWords(
            word = "\u092A\u093E\u0928\u0940",
            longer = "\u092A\u093E\u0928\u0940\u092A\u0924",
            similar = "\u092A\u0940\u0928\u0947",
        )

    /** "Leg", "legs" and "stick". */
    @Test
    fun aTamilWordFindsOnlyItsOwnWords() =
        findsOnlyItsOwnWords(
            word = "\u0B95\u0BBE\u0BB2\u0BCD",
            longer = "\u0B95\u0BBE\u0BB2\u0BCD\u0B95\u0BB3\u0BCD",
            similar = "\u0B95\u0BCB\u0BB2\u0BCD",
        )

    /** "Eat", "eat rice" and "together". Thai writes no spaces, so these start a run of text. */
    @Test
    fun aThaiWordFindsOnlyTheTextThatStartsWithIt() =
        findsOnlyItsOwnWords(
            word = "\u0E01\u0E34\u0E19",
            longer = "\u0E01\u0E34\u0E19\u0E02\u0E49\u0E32\u0E27",
            similar = "\u0E01\u0E31\u0E19",
        )

    /** "He wrote", "she wrote" and "it was written", with their vowels. */
    @Test
    fun anArabicWordWithItsVowelsFindsOnlyItsOwnWords() =
        findsOnlyItsOwnWords(
            word = "\u0643\u064E\u062A\u064E\u0628\u064E",
            longer = "\u0643\u064E\u062A\u064E\u0628\u064E\u062A\u0652",
            similar = "\u0643\u064F\u062A\u0650\u0628\u064E",
        )

    /** U+180B, a variation selector, picks the form of the letter before it. */
    @Test
    fun aMongolianVariationSelectorStaysInsideItsWord() = runTest {
        val word = "\u1828\u180B\u1820"
        saveWatched(listOf("$word light"))

        assertEquals(mapOf("$word light" to listOf(word.indices)), places("\"$word*\""))
    }

    /** U+0313 is no accent to the tokenizer, unlike U+0301 at the end of the same word. */
    @Test
    fun aGreekBreathingMarkStaysInsideItsWord() = runTest {
        val word = "\u03B1\u0313\u03C1\u03C7\u03B7\u0301"
        saveWatched(listOf("$word light"))

        assertEquals(mapOf("$word light" to listOf(word.indices)), places("\"$word*\""))
    }

    /**
     * Every character that the query builder keeps inside a word, which are the letters, numbers,
     * marks and private-use characters that this phone knows, must be part of a word in the index
     * too, apart from [LEFT_OUT]. When a new Android version fails this test, its Unicode made a
     * separator a letter or a mark, and [WORD_MARKS_ARGUMENT] needs that character.
     */
    @Test
    fun noCharacterOfAWordSplitsIt() = runTest {
        val characters =
            (0..Character.MAX_CODE_POINT).filter { codePoint ->
                isPartOfAWord(codePoint) && LEFT_OUT.none { codePoint in it }
            }
        val lines =
            characters.chunked(CHARACTERS_PER_LINE).map { chunk ->
                chunk.joinToString(" ") { "x" + String(Character.toChars(it)) + "y" }
            }
        saveWatched(lines)

        // A character that splits "x?y" leaves the word "y" behind it.
        val splitting =
            search.search("\"y\"", limit = lines.size).flatMap { row ->
                matchRanges(row.text, row.matchOffsets).map { place ->
                    "U+%04X".format(row.text.codePointBefore(place.first))
                }
            }

        assertEquals(emptyList(), splitting)
    }

    private fun isPartOfAWord(codePoint: Int): Boolean =
        isLetterOrDigit(codePoint) ||
            when (Character.getType(codePoint).toByte()) {
                Character.NON_SPACING_MARK,
                Character.COMBINING_SPACING_MARK,
                Character.ENCLOSING_MARK,
                Character.PRIVATE_USE -> true
                else -> false
            }

    /** The sun and the keycap end in marks, which must not become the start of the word. */
    @Test
    fun aWordRightNextToAnEmojiIsFound() = runTest {
        val lines =
            listOf(
                "\u2600\uFE0Flight",
                "1\uFE0F\u20E3light",
                "\uD83C\uDDEE\uD83C\uDDF3light",
                "light\u2600\uFE0F",
                "light\uD83C\uDDEE\uD83C\uDDF3",
            )
        saveWatched(lines)

        assertEquals(
            lines.associateWith { line ->
                val start = line.indexOf("light")
                listOf(start until start + "light".length)
            },
            places("\"light*\""),
        )
    }

    /** The 25 accents of U+0300 to U+0331 that `remove_diacritics` ignores, as separate marks. */
    @Test
    fun anAccentAsASeparateMarkDoesNotMatter() = runTest {
        val accents = (0x0300..0x0331).map { it.toChar() }.filter { it !in WORD_MARKS_ARGUMENT }
        assertEquals(25, accents.size)
        val lines = accents.map { "cafe$it opened" } + "caf\u00E9 opened"
        saveWatched(lines)

        assertEquals(lines.toSet(), places("\"cafe*\"").keys)
        assertEquals(lines.toSet(), places("\"cafe\u0301*\"").keys)
    }
}
