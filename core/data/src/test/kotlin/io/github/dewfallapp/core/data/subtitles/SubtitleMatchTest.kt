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
    fun `a query with no letter or digit gives nothing`() {
        assertNull(subtitleMatch(""))
        assertNull(subtitleMatch("   "))
        assertNull(subtitleMatch("?! --"))
        assertNull(subtitleMatch("\"\" * ( ) [ ] ^ :"))
    }

    @Test
    fun `one word matches words that start with it`() {
        assertEquals("\"light*\"", subtitleMatch("light"))
    }

    @Test
    fun `words become one phrase each`() {
        assertEquals("\"light*\" \"straightedge*\"", subtitleMatch("light straightedge"))
    }

    @Test
    fun `white space of every kind separates words`() {
        assertEquals(
            "\"light*\" \"lamp*\" \"glass*\" \"star*\"",
            subtitleMatch("  light\tlamp\n\u00A0glass\u00A0star  "),
        )
    }

    @Test
    fun `a one-character word matches only itself`() {
        assertEquals("\"a\"", subtitleMatch("a"))
        assertEquals("\"plan*\" \"a\" \"route*\"", subtitleMatch("plan a route"))
        assertEquals("\"7\"", subtitleMatch("7"))
    }

    @Test
    fun `operator words stay plain words in either case`() {
        assertEquals("\"now*\" \"OR*\" \"never*\"", subtitleMatch("now OR never"))
        assertEquals("\"AND*\" \"NOT*\" \"NEAR*\"", subtitleMatch("AND NOT NEAR"))
        assertEquals("\"near*\" \"or*\"", subtitleMatch("near or"))
    }

    @Test
    fun `quotes, minus signs, stars, brackets and parentheses are dropped`() {
        assertEquals("\"lamp*\" \"light*\"", subtitleMatch("\"lamp\" -light"))
        assertEquals("\"light*\"", subtitleMatch("light*"))
        assertEquals("\"Music*\"", subtitleMatch("[Music]"))
        assertEquals("\"lamp*\" \"light*\"", subtitleMatch("(lamp) ^light"))
        assertEquals("\"text light*\"", subtitleMatch("text:light"))
    }

    @Test
    fun `a word with punctuation inside is its parts in a row`() {
        assertEquals("\"don t\"", subtitleMatch("don't"))
        assertEquals("\"well known*\"", subtitleMatch("well-known"))
        assertEquals("\"t square*\"", subtitleMatch("t-square"))
        assertEquals("\"don t\"", subtitleMatch("don\u2019t"))
    }

    @Test
    fun `a word of punctuation only is dropped`() {
        assertEquals("\"lamp*\" \"light*\"", subtitleMatch("lamp - light"))
    }

    @Test
    fun `accents and letters outside ASCII stay as typed`() {
        assertEquals("\"Caf\u00E9*\"", subtitleMatch("Caf\u00E9"))
        assertEquals(
            "\"\u041C\u043E\u0441\u043A\u0432\u0430*\"",
            subtitleMatch("\u041C\u043E\u0441\u043A\u0432\u0430"),
        )
        assertEquals("\"\u6771\u4EAC*\"", subtitleMatch("\u6771\u4EAC"))
    }

    @Test
    fun `a combining accent stays with its letter`() {
        assertEquals("\"cafe\u0301*\"", subtitleMatch("cafe\u0301"))
    }

    @Test
    fun `marks don't count toward the two letters of a prefix`() {
        // An a with a combining acute accent (U+0301) is one letter, like the built-in U+00E1.
        assertEquals("\"a\u0301\"", subtitleMatch("a\u0301"))
        assertEquals("\"\u00E1\"", subtitleMatch("\u00E1"))
        assertEquals("\"a\u0301b*\"", subtitleMatch("a\u0301b"))
        assertEquals("\"\u00E1b*\"", subtitleMatch("\u00E1b"))
        assertEquals("\"ab*\"", subtitleMatch("ab"))
    }

    @Test
    fun `a part of marks alone is dropped`() {
        assertEquals("\"light*\"", subtitleMatch("\u0301 light"))
        assertEquals("\"don*\"", subtitleMatch("don'\u0301"))
    }

    @Test
    fun `a letter outside the Basic Multilingual Plane is one letter`() {
        // U+10400, a Deseret capital letter, is one code point in two chars.
        assertEquals("\"\uD801\uDC00\"", subtitleMatch("\uD801\uDC00"))
        assertEquals("\"\uD801\uDC00\uD801\uDC00*\"", subtitleMatch("\uD801\uDC00\uD801\uDC00"))
    }

    @Test
    fun `digits are words`() {
        assertEquals("\"1984*\"", subtitleMatch("1984"))
        assertEquals("\"3 5\"", subtitleMatch("3.5"))
    }

    @Test
    fun `only the first twenty words count`() {
        val words = (1..25).map { "word" + ('a' + it) }

        assertEquals(
            words.take(MAX_QUERY_WORDS).joinToString(" ") { "\"$it*\"" },
            subtitleMatch(words.joinToString(" ")),
        )
    }

    @Test
    fun `the twenty words are counted before punctuation is dropped`() {
        val query = (List(MAX_QUERY_WORDS) { "-" } + "light").joinToString(" ")

        assertNull(subtitleMatch(query))
    }
}
