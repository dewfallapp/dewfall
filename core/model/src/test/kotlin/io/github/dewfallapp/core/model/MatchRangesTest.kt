package io.github.dewfallapp.core.model

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * matchRanges turns SQLite's offsets(), byte offsets in UTF-8, into ranges of a Kotlin string's
 * indices. SubtitleSearchDaoTest checks the same lines through SQLite itself.
 */
class MatchRangesTest {
    @Test
    fun `ASCII tokens become their indices`() {
        assertEquals(
            listOf(4..13, 25..29),
            matchRanges("The lighthouse threw its light far", "0 0 4 10 0 0 25 5"),
        )
    }

    @Test
    fun `an accented letter takes two bytes and one index`() {
        // "Caf", an e with an acute accent (U+00E9) and a space are 6 bytes and 5 indices.
        assertEquals(listOf(5..9), matchRanges("Caf\u00E9 light", "0 0 6 5"))
    }

    @Test
    fun `a letter outside the Basic Multilingual Plane takes four bytes and two indices`() {
        // U+1D11E, the treble clef, is 4 bytes in UTF-8 and a surrogate pair in Kotlin.
        val text = "Caf\u00E9 light \uD834\uDD1E light"
        assertEquals(listOf(5..9, 14..18), matchRanges(text, "0 0 6 5 0 0 17 5"))
    }

    @Test
    fun `a token of the clef itself covers both halves of the pair`() {
        val text = "a \uD834\uDD1E b"
        assertEquals(listOf(2..3), matchRanges(text, "0 0 2 4"))
    }

    @Test
    fun `ranges come sorted, whatever the order of the tokens`() {
        assertEquals(listOf(0..4, 10..14), matchRanges("light and light", "0 1 10 5 0 0 0 5"))
    }

    @Test
    fun `overlapping and touching ranges are merged`() {
        assertEquals(listOf(0..9), matchRanges("lighthouse", "0 0 0 10 0 1 0 5"))
        assertEquals(listOf(0..7), matchRanges("abcdefgh", "0 0 0 4 0 1 4 4"))
    }

    @Test
    fun `an empty offsets string gives no range`() {
        assertEquals(emptyList(), matchRanges("light", ""))
        assertEquals(emptyList(), matchRanges("light", "   "))
    }

    @Test
    fun `an offsets string that is not numbers in fours gives no range`() {
        assertEquals(emptyList(), matchRanges("light", "0 0 0"))
        assertEquals(emptyList(), matchRanges("light", "0 0 x 5"))
        assertEquals(emptyList(), matchRanges("light", "0 0 0 5 0"))
    }

    @Test
    fun `a token past the end is left out`() {
        assertEquals(listOf(0..4), matchRanges("light", "0 0 0 5 0 0 3 9"))
        assertEquals(emptyList(), matchRanges("light", "0 0 40 5"))
    }

    @Test
    fun `a token that starts or ends inside a character is left out`() {
        // Byte 4 is the second byte of U+00E9.
        assertEquals(emptyList(), matchRanges("Caf\u00E9", "0 0 4 1"))
        assertEquals(emptyList(), matchRanges("Caf\u00E9", "0 0 0 4"))
    }

    @Test
    fun `a token of no bytes is left out`() {
        assertEquals(emptyList(), matchRanges("light", "0 0 2 0"))
    }
}
