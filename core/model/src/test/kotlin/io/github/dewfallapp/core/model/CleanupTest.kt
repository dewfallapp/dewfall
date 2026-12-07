package io.github.dewfallapp.core.model

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

private val LONDON: ZoneId = ZoneId.of("Europe/London")

/** The instant of [time] on [date] in London. */
private fun at(date: String, time: String): Instant =
    Instant.fromEpochMilliseconds(
        ZonedDateTime.of(LocalDate.parse(date), LocalTime.parse(time), LONDON)
            .toInstant()
            .toEpochMilli(),
    )

private val NOW = at("2026-12-07", "23:00")

class CleanupTest {
    @Test
    fun `the choices come in the card's order, and the defaults are the next night and off`() {
        assertEquals(
            listOf("NEXT_NIGHT", "RIGHT_AWAY", "AFTER_A_WEEK", "NEVER"),
            WatchedCleanup.entries.map { it.name },
        )
        assertEquals(CleanupSettings(WatchedCleanup.NEXT_NIGHT, false), CleanupSettings.DEFAULT)
    }

    @Test
    fun `the next night counts 3 hours in a night run and 24 in any other`() {
        val settings = CleanupSettings(WatchedCleanup.NEXT_NIGHT, clearUnwatched = false)
        assertEquals(
            CleanupCutoffs(NOW - 3.hours, null),
            cleanupCutoffs(settings, CleanupRun.Overnight(NOW, night = true)),
        )
        assertEquals(
            CleanupCutoffs(NOW - 24.hours, null),
            cleanupCutoffs(settings, CleanupRun.Overnight(NOW, night = false)),
        )
    }

    @Test
    fun `after a week counts 7 days at any hour`() {
        val settings = CleanupSettings(WatchedCleanup.AFTER_A_WEEK, clearUnwatched = false)
        for (night in listOf(true, false)) {
            assertEquals(
                CleanupCutoffs(NOW - 7.days, null),
                cleanupCutoffs(settings, CleanupRun.Overnight(NOW, night)),
            )
        }
    }

    @Test
    fun `right away deletes every watched download in an overnight run too`() {
        val settings = CleanupSettings(WatchedCleanup.RIGHT_AWAY, clearUnwatched = false)
        assertEquals(
            CleanupCutoffs(NOW, null),
            cleanupCutoffs(settings, CleanupRun.Overnight(NOW, night = false)),
        )
    }

    @Test
    fun `never deletes no watched download`() {
        val settings = CleanupSettings(WatchedCleanup.NEVER, clearUnwatched = false)
        val cutoffs = cleanupCutoffs(settings, CleanupRun.Overnight(NOW, night = true))
        assertEquals(CleanupCutoffs(null, null), cutoffs)
        assertTrue(cutoffs.none)
    }

    @Test
    fun `the switch clears unwatched downloads after 14 days, only overnight`() {
        val settings = CleanupSettings(WatchedCleanup.NEVER, clearUnwatched = true)
        assertEquals(
            CleanupCutoffs(null, NOW - 14.days),
            cleanupCutoffs(settings, CleanupRun.Overnight(NOW, night = true)),
        )
        val rightAway = CleanupSettings(WatchedCleanup.RIGHT_AWAY, clearUnwatched = true)
        assertEquals(
            CleanupCutoffs(NOW, null),
            cleanupCutoffs(rightAway, CleanupRun.RightAway(NOW)),
        )
    }

    @Test
    fun `the watcher deletes only under right away`() {
        for (choice in WatchedCleanup.entries - WatchedCleanup.RIGHT_AWAY) {
            val cutoffs = cleanupCutoffs(CleanupSettings(choice, true), CleanupRun.RightAway(NOW))
            assertTrue(cutoffs.none, choice.name)
        }
    }

    @Test
    fun `night runs go from 18 00 to before 06 00`() {
        assertFalse(isNightRun(LocalTime.parse("17:59")))
        assertTrue(isNightRun(LocalTime.parse("18:00")))
        assertTrue(isNightRun(LocalTime.parse("23:59")))
        assertTrue(isNightRun(LocalTime.parse("00:00")))
        assertTrue(isNightRun(LocalTime.parse("05:59")))
        assertFalse(isNightRun(LocalTime.parse("06:00")))
        assertFalse(isNightRun(LocalTime.parse("12:00")))
    }

    @Test
    fun `a night's key is the date of its evening`() {
        val evening = LocalDate.parse("2026-12-07")
        assertEquals(evening, nightKey(LocalDateTime.parse("2026-12-07T18:00")))
        assertEquals(evening, nightKey(LocalDateTime.parse("2026-12-07T23:00")))
        assertEquals(evening, nightKey(LocalDateTime.parse("2026-12-08T05:59")))
    }

    @Test
    fun `the night's first night run records its own start`() {
        assertEquals(
            NightReference(NOW, night = true, recorded = true),
            nightReference(null, NOW, LONDON),
        )
    }

    @Test
    fun `later runs of the same night count from its first`() {
        for (time in listOf("00:30", "02:00", "05:59")) {
            val later = at("2026-12-08", time)
            assertEquals(
                NightReference(NOW, night = true, recorded = false),
                nightReference(NOW, later, LONDON),
                time,
            )
        }
    }

    @Test
    fun `the next evening starts a new night`() {
        val tuesday = at("2026-12-08", "23:00")
        assertEquals(
            NightReference(tuesday, night = true, recorded = true),
            nightReference(NOW, tuesday, LONDON),
        )
    }

    @Test
    fun `a day run counts from its own start and records nothing`() {
        val noon = at("2026-12-08", "12:00")
        assertEquals(
            NightReference(noon, night = false, recorded = false),
            nightReference(NOW, noon, LONDON),
        )
        val six = at("2026-12-08", "06:00")
        assertEquals(
            NightReference(six, night = false, recorded = false),
            nightReference(NOW, six, LONDON),
        )
    }

    @Test
    fun `a daytime run stopped at 12 30 doesn't change how the night counts`() {
        // The day run records nothing, so the 23:00 run finds no time of its night.
        val dayRun = nightReference(null, at("2026-12-07", "12:00"), LONDON)
        assertFalse(dayRun.recorded)
        val night = nightReference(null, NOW, LONDON)
        assertEquals(NightReference(NOW, night = true, recorded = true), night)
        // A video watched at 15:00 is due in that run.
        val cutoffs =
            cleanupCutoffs(
                CleanupSettings.DEFAULT,
                CleanupRun.Overnight(night.reference, night.night),
            )
        val watchedBefore = checkNotNull(cutoffs.watchedBefore)
        assertTrue(at("2026-12-07", "15:00") <= watchedBefore)
    }

    @Test
    fun `a video watched just before plugging in stays all night`() {
        val watched = at("2026-12-07", "21:00")
        for (time in
            listOf("23:00" to "2026-12-07", "00:30" to "2026-12-08", "02:00" to "2026-12-08")) {
            val start = nightReference(NOW, at(time.second, time.first), LONDON)
            val cutoffs =
                cleanupCutoffs(CleanupSettings.DEFAULT, CleanupRun.Overnight(start.reference, true))
            assertTrue(watched > checkNotNull(cutoffs.watchedBefore), time.first)
        }
        val tuesday = nightReference(NOW, at("2026-12-08", "23:00"), LONDON)
        val cutoffs =
            cleanupCutoffs(CleanupSettings.DEFAULT, CleanupRun.Overnight(tuesday.reference, true))
        assertTrue(watched <= checkNotNull(cutoffs.watchedBefore))
    }

    @Test
    fun `a stored time after the run's start is replaced`() {
        val future = NOW + 30.minutes
        assertEquals(
            NightReference(NOW, night = true, recorded = true),
            nightReference(future, NOW, LONDON),
        )
    }

    @Test
    fun `a stored day time is no night's start`() {
        val noon = at("2026-12-07", "12:00")
        assertEquals(
            NightReference(NOW, night = true, recorded = true),
            nightReference(noon, NOW, LONDON),
        )
    }

    @Test
    fun `the spring change keeps the night`() {
        // Clocks go forward at 01:00 on March 29, 2026 in London.
        val first = at("2026-03-28", "23:00")
        val later = at("2026-03-29", "05:30")
        assertEquals(
            NightReference(first, night = true, recorded = false),
            nightReference(first, later, LONDON),
        )
    }

    @Test
    fun `the autumn change keeps the night`() {
        // Clocks go back at 02:00 on October 25, 2026 in London.
        val first = at("2026-10-24", "18:30")
        val later = at("2026-10-25", "05:30")
        assertEquals(
            NightReference(first, night = true, recorded = false),
            nightReference(first, later, LONDON),
        )
    }

    @Test
    fun `a time zone change only moves the key's local date`() {
        val first = at("2026-12-07", "23:00")
        // 23:30 in London is 00:30 in Paris, still the night of December 7 there.
        val paris = ZoneId.of("Europe/Paris")
        assertEquals(
            NightReference(first, night = true, recorded = false),
            nightReference(first, first + 30.minutes, paris),
        )
        // 10:00 in London is 19:00 in Tokyo, a new night there, and the stored 23:00 in London
        // was 08:00 in Tokyo, a day time.
        val tokyo = ZoneId.of("Asia/Tokyo")
        val run = at("2026-12-08", "10:00")
        assertEquals(
            NightReference(run, night = true, recorded = true),
            nightReference(first, run, tokyo),
        )
    }

    @Test
    fun `a night's earliest start is 18 00 on its evening`() {
        val evening = at("2026-12-07", "18:00")
        assertEquals(evening, nightStart(at("2026-12-08", "00:30"), LONDON))
        assertEquals(evening, nightStart(at("2026-12-07", "23:00"), LONDON))
        assertEquals(evening, nightStart(evening, LONDON))
    }

    @Test
    fun `a later run counts from the night's earliest start`() {
        val earliest = nightStart(at("2026-12-08", "00:30"), LONDON)
        assertEquals(
            NightReference(earliest, night = true, recorded = false),
            nightReference(earliest, at("2026-12-08", "02:00"), LONDON),
        )
    }

    @Test
    fun `no cutoff for a null side`() {
        assertNull(CleanupCutoffs(null, null).watchedBefore)
        assertFalse(CleanupCutoffs(NOW, null).none)
    }
}
