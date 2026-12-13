package io.github.dewfallapp.core.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

class SubtitleRetentionTest {
    private val runStart = Instant.parse("2026-12-13T02:00:00Z")

    @Test
    fun `the choices come in the dialog's order`() {
        assertEquals(
            listOf(
                SubtitleRetention.THREE_MONTHS,
                SubtitleRetention.SIX_MONTHS,
                SubtitleRetention.ONE_YEAR,
                SubtitleRetention.FOREVER,
            ),
            SubtitleRetention.entries,
        )
    }

    @Test
    fun `each finite choice keeps subtitles for its days`() {
        assertEquals(90.days, SubtitleRetention.THREE_MONTHS.keepFor)
        assertEquals(180.days, SubtitleRetention.SIX_MONTHS.keepFor)
        assertEquals(365.days, SubtitleRetention.ONE_YEAR.keepFor)
    }

    @Test
    fun `forever keeps them with no end`() {
        assertNull(SubtitleRetention.FOREVER.keepFor)
        assertNull(SubtitleRetention.FOREVER.cutoff(runStart))
    }

    @Test
    fun `the cutoff counts back from the run's start`() {
        assertEquals(
            Instant.parse("2026-09-14T02:00:00Z"),
            SubtitleRetention.THREE_MONTHS.cutoff(runStart),
        )
        assertEquals(
            Instant.parse("2025-12-13T02:00:00Z"),
            SubtitleRetention.ONE_YEAR.cutoff(runStart),
        )
    }

    @Test
    fun `the default is forever`() {
        assertEquals(SubtitleRetention.FOREVER, SubtitleRetention.DEFAULT)
    }
}
