package io.github.dewfallapp.feature.settings.ui

import io.github.dewfallapp.core.model.SubtitleRetention
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

/** One plural lookup: the resource, the quantity that picks its form, and the number put in it. */
private data class Lookup(val id: Int, val quantity: Int, val number: String)

/** The label of [retention] in [locale], with a lookup that records what it was asked. */
private fun label(retention: SubtitleRetention, locale: Locale, asked: MutableList<Lookup>) =
    retentionLabel(retention, locale, forever = "Forever") { id, quantity, number ->
        asked += Lookup(id, quantity, number)
        "plural $number"
    }

/**
 * Tests that each choice picks its plural resource with the right quantity, and writes its number
 * in the phone's own digits, as the settings spec's dialog asks.
 */
class RetentionLabelTest {
    @Test
    fun `each choice picks its plural and its quantity`() {
        val expected =
            mapOf(
                SubtitleRetention.THREE_MONTHS to
                    Lookup(R.plurals.settings_subtitles_months, 3, "3"),
                SubtitleRetention.SIX_MONTHS to Lookup(R.plurals.settings_subtitles_months, 6, "6"),
                SubtitleRetention.ONE_YEAR to Lookup(R.plurals.settings_subtitles_years, 1, "1"),
            )
        for ((retention, lookup) in expected) {
            val asked = mutableListOf<Lookup>()

            assertEquals("plural ${lookup.number}", label(retention, Locale.UK, asked))
            assertEquals(listOf(lookup), asked)
        }
    }

    @Test
    fun `Forever looks up no plural`() {
        val asked = mutableListOf<Lookup>()

        assertEquals("Forever", label(SubtitleRetention.FOREVER, Locale.UK, asked))
        assertEquals(emptyList(), asked)
    }

    @Test
    fun `a language with its own digits writes them, and keeps the quantity`() {
        val arabic = Locale.forLanguageTag("ar-EG")
        val expected =
            mapOf(
                SubtitleRetention.THREE_MONTHS to
                    Lookup(R.plurals.settings_subtitles_months, 3, "\u0663"),
                SubtitleRetention.SIX_MONTHS to
                    Lookup(R.plurals.settings_subtitles_months, 6, "\u0666"),
                SubtitleRetention.ONE_YEAR to
                    Lookup(R.plurals.settings_subtitles_years, 1, "\u0661"),
            )
        for ((retention, lookup) in expected) {
            val asked = mutableListOf<Lookup>()

            assertEquals("plural ${lookup.number}", label(retention, arabic, asked))
            assertEquals(listOf(lookup), asked)
        }
    }
}
