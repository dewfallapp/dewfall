package io.github.dewfallapp.core.model

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LetterOrDigitTest {
    @Test
    fun `letters and numbers of any script count`() {
        assertTrue(hasLetterOrDigit("light"))
        assertTrue(hasLetterOrDigit("42"))
        assertTrue(hasLetterOrDigit("φως"))
        // A superscript two and a Roman numeral, which the search's query builder counts too.
        assertTrue(hasLetterOrDigit("²"))
        assertTrue(hasLetterOrDigit("Ⅷ"))
        // A letter outside the Basic Multilingual Plane, a surrogate pair in a String.
        assertTrue(hasLetterOrDigit("\uD840\uDC00"))
    }

    @Test
    fun `spaces, punctuation and marks alone don't count`() {
        assertFalse(hasLetterOrDigit(""))
        assertFalse(hasLetterOrDigit("  "))
        assertFalse(hasLetterOrDigit("?!"))
        assertFalse(hasLetterOrDigit("\"-*"))
        assertFalse(hasLetterOrDigit("\u0301"))
    }
}
