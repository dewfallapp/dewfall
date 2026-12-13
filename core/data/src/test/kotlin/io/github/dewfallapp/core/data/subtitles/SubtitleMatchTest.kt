package io.github.dewfallapp.core.data.subtitles

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * The query builder: every query becomes plain words in quoted phrases, as the transcript-search
 * spec's "A query is plain words" asks. SubtitleSearchDaoTest runs the same expressions on SQLite.
 */
class SubtitleMatchTest {
    @Test
    fun aQueryWithNoLetterOrDigitGivesNothing() {
        assertNull(subtitleMatch(""))
        assertNull(subtitleMatch("   "))
        assertNull(subtitleMatch("?! --"))
        assertNull(subtitleMatch("\"\" * ( ) [ ] ^ :"))
    }

    @Test
    fun oneWordMatchesWordsThatStartWithIt() {
        assertEquals("\"light*\"", subtitleMatch("light"))
    }

    @Test
    fun wordsBecomeOnePhraseEach() {
        assertEquals("\"light*\" \"straightedge*\"", subtitleMatch("light straightedge"))
    }

    @Test
    fun whiteSpaceOfEveryKindSeparatesWords() {
        assertEquals(
            "\"light*\" \"lamp*\" \"glass*\" \"star*\"",
            subtitleMatch("  light\tlamp\n\u00A0glass\u00A0star  "),
        )
    }

    @Test
    fun aOneCharacterWordMatchesOnlyItself() {
        assertEquals("\"a\"", subtitleMatch("a"))
        assertEquals("\"plan*\" \"a\" \"route*\"", subtitleMatch("plan a route"))
        assertEquals("\"7\"", subtitleMatch("7"))
    }

    @Test
    fun operatorWordsStayPlainWordsInEitherCase() {
        assertEquals("\"now*\" \"OR*\" \"never*\"", subtitleMatch("now OR never"))
        assertEquals("\"AND*\" \"NOT*\" \"NEAR*\"", subtitleMatch("AND NOT NEAR"))
        assertEquals("\"near*\" \"or*\"", subtitleMatch("near or"))
    }

    @Test
    fun quotesMinusStarsBracketsAndParenthesesAreDropped() {
        assertEquals("\"lamp*\" \"light*\"", subtitleMatch("\"lamp\" -light"))
        assertEquals("\"light*\"", subtitleMatch("light*"))
        assertEquals("\"Music*\"", subtitleMatch("[Music]"))
        assertEquals("\"lamp*\" \"light*\"", subtitleMatch("(lamp) ^light"))
        assertEquals("\"text light*\"", subtitleMatch("text:light"))
    }

    @Test
    fun aWordWithPunctuationInsideIsItsPartsInARow() {
        assertEquals("\"don t\"", subtitleMatch("don't"))
        assertEquals("\"well known*\"", subtitleMatch("well-known"))
        assertEquals("\"t square*\"", subtitleMatch("t-square"))
        assertEquals("\"don t\"", subtitleMatch("don\u2019t"))
    }

    @Test
    fun aWordOfPunctuationOnlyIsDropped() {
        assertEquals("\"lamp*\" \"light*\"", subtitleMatch("lamp - light"))
    }

    @Test
    fun accentsAndLettersOutsideAsciiStayAsTyped() {
        assertEquals("\"Caf\u00E9*\"", subtitleMatch("Caf\u00E9"))
        assertEquals(
            "\"\u041C\u043E\u0441\u043A\u0432\u0430*\"",
            subtitleMatch("\u041C\u043E\u0441\u043A\u0432\u0430"),
        )
        assertEquals("\"\u6771\u4EAC*\"", subtitleMatch("\u6771\u4EAC"))
    }

    @Test
    fun aCombiningAccentStaysWithItsLetter() {
        assertEquals("\"cafe\u0301*\"", subtitleMatch("cafe\u0301"))
    }

    @Test
    fun aPartOfMarksAloneIsDropped() {
        assertEquals("\"light*\"", subtitleMatch("\u0301 light"))
        assertEquals("\"don*\"", subtitleMatch("don'\u0301"))
    }

    @Test
    fun aLetterOutsideTheBasicMultilingualPlaneIsOneCodePoint() {
        // U+10400, a Deseret capital letter, is one code point in two chars.
        assertEquals("\"\uD801\uDC00\"", subtitleMatch("\uD801\uDC00"))
        assertEquals("\"\uD801\uDC00\uD801\uDC00*\"", subtitleMatch("\uD801\uDC00\uD801\uDC00"))
    }

    @Test
    fun digitsAreWords() {
        assertEquals("\"1984*\"", subtitleMatch("1984"))
        assertEquals("\"3 5\"", subtitleMatch("3.5"))
    }

    @Test
    fun onlyTheFirstTwentyWordsCount() {
        val words = (1..25).map { "word" + ('a' + it) }

        assertEquals(
            words.take(MAX_QUERY_WORDS).joinToString(" ") { "\"$it*\"" },
            subtitleMatch(words.joinToString(" ")),
        )
    }

    @Test
    fun theTwentyWordsAreCountedBeforePunctuationIsDropped() {
        val query = (List(MAX_QUERY_WORDS) { "-" } + "light").joinToString(" ")

        assertNull(subtitleMatch(query))
    }
}
