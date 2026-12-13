package io.github.dewfallapp.core.model

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * matchRanges turns SQLite's offsets(), byte offsets in UTF-8, into ranges of a Kotlin string's
 * indices. SubtitleSearchDaoTest checks the same lines through SQLite itself.
 */
class MatchRangesTest {
    @Test
    fun asciiTokensBecomeTheirIndices() {
        assertEquals(
            listOf(4..13, 25..29),
            matchRanges("The lighthouse threw its light far", "0 0 4 10 0 0 25 5"),
        )
    }

    @Test
    fun anAccentedLetterTakesTwoBytesAndOneIndex() {
        // "Caf", an e with an acute accent (U+00E9) and a space are 6 bytes and 5 indices.
        assertEquals(listOf(5..9), matchRanges("Caf\u00E9 light", "0 0 6 5"))
    }

    @Test
    fun aLetterOutsideTheBasicMultilingualPlaneTakesFourBytesAndTwoIndices() {
        // U+1D11E, the treble clef, is 4 bytes in UTF-8 and a surrogate pair in Kotlin.
        val text = "Caf\u00E9 light \uD834\uDD1E light"
        assertEquals(listOf(5..9, 14..18), matchRanges(text, "0 0 6 5 0 0 17 5"))
    }

    @Test
    fun aTokenOfTheClefItselfCoversBothHalvesOfThePair() {
        val text = "a \uD834\uDD1E b"
        assertEquals(listOf(2..3), matchRanges(text, "0 0 2 4"))
    }

    @Test
    fun rangesComeSortedWhateverTheOrderOfTheTokens() {
        assertEquals(listOf(0..4, 10..14), matchRanges("light and light", "0 1 10 5 0 0 0 5"))
    }

    @Test
    fun overlappingAndTouchingRangesAreMerged() {
        assertEquals(listOf(0..9), matchRanges("lighthouse", "0 0 0 10 0 1 0 5"))
        assertEquals(listOf(0..7), matchRanges("abcdefgh", "0 0 0 4 0 1 4 4"))
    }

    @Test
    fun anEmptyOffsetsStringGivesNoRange() {
        assertEquals(emptyList(), matchRanges("light", ""))
        assertEquals(emptyList(), matchRanges("light", "   "))
    }

    @Test
    fun anOffsetsStringThatIsNotNumbersInFoursGivesNoRange() {
        assertEquals(emptyList(), matchRanges("light", "0 0 0"))
        assertEquals(emptyList(), matchRanges("light", "0 0 x 5"))
        assertEquals(emptyList(), matchRanges("light", "0 0 0 5 0"))
    }

    @Test
    fun aTokenPastTheEndIsLeftOut() {
        assertEquals(listOf(0..4), matchRanges("light", "0 0 0 5 0 0 3 9"))
        assertEquals(emptyList(), matchRanges("light", "0 0 40 5"))
    }

    @Test
    fun aTokenThatStartsOrEndsInsideACharacterIsLeftOut() {
        // Byte 4 is the second byte of U+00E9.
        assertEquals(emptyList(), matchRanges("Caf\u00E9", "0 0 4 1"))
        assertEquals(emptyList(), matchRanges("Caf\u00E9", "0 0 0 4"))
    }

    @Test
    fun aTokenOfNoBytesIsLeftOut() {
        assertEquals(emptyList(), matchRanges("light", "0 0 2 0"))
    }
}
