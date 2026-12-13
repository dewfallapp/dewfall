package io.github.dewfallapp.feature.subtitlesearch.logic

import io.github.dewfallapp.core.model.SubtitleMoment
import io.github.dewfallapp.core.model.SubtitleSearchVideo
import io.github.dewfallapp.core.model.TimeAgo
import io.github.dewfallapp.core.model.VideoId
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

private val ZONE: ZoneId = ZoneId.of("Europe/London")

/** Midday in London, so a day back stays inside one calendar day. */
private val NOW = Instant.parse("2026-12-13T12:00:00Z")

private fun video(id: String, lines: Int) =
    SubtitleSearchVideo(
        videoId = VideoId(id),
        title = null,
        channelId = null,
        channelName = null,
        duration = null,
        thumbnails = emptyList(),
        watchedAt = NOW,
        moments =
            List(lines) { line ->
                SubtitleMoment(line.toLong(), Duration.ZERO, 1.seconds, "light", listOf(0..4))
            },
    )

class SubtitleSearchTextTest {
    @Test
    fun `the count adds every video's moments`() {
        val results =
            SubtitleResultsArea.Results(
                query = "light",
                videos =
                    listOf(
                        video("aqz-KE-bpKQ", 3),
                        video("dQw4w9WgXcQ", 1),
                        video("jNQXAC9IVRw", 2),
                    ),
                hasMore = false,
            )

        assertEquals(6, results.momentCount)
        assertEquals(3, results.videos.size)
    }

    @Test
    fun `the clock text has minutes and seconds under an hour`() {
        assertEquals("03:12", clockTime(3.minutes + 12.seconds).text)
        assertEquals("00:00", clockTime(Duration.ZERO).text)
        assertEquals("59:59", clockTime(59.minutes + 59.seconds + 999.milliseconds).text)
    }

    @Test
    fun `the clock text has hours from an hour on`() {
        assertEquals("1:02:03", clockTime(1.hours + 2.minutes + 3.seconds).text)
        assertEquals("12:00:00", clockTime(12.hours).text)
    }

    @Test
    fun `the clock time has its parts for the spoken time`() {
        assertEquals(ClockTime(0, 3, 12), clockTime(3.minutes + 12.seconds))
        assertEquals(ClockTime(1, 2, 3), clockTime(1.hours + 2.minutes + 3.seconds))
    }

    @Test
    fun `a start before zero counts as zero`() {
        assertEquals(ClockTime(0, 0, 0), clockTime((-5).seconds))
    }

    @Test
    fun `watched counts calendar days, weeks, months and years`() {
        assertEquals(TimeAgo.Today, watchedAgo(NOW - 5.minutes, NOW, ZONE))
        assertEquals(TimeAgo.Yesterday, watchedAgo(NOW - 24.hours, NOW, ZONE))
        assertEquals(TimeAgo.Days(4), watchedAgo(Instant.parse("2026-12-09T09:00:00Z"), NOW, ZONE))
        assertEquals(TimeAgo.Weeks(2), watchedAgo(Instant.parse("2026-11-29T09:00:00Z"), NOW, ZONE))
        assertEquals(
            TimeAgo.Months(3),
            watchedAgo(Instant.parse("2026-09-13T09:00:00Z"), NOW, ZONE),
        )
        assertEquals(
            TimeAgo.Years(2),
            watchedAgo(Instant.parse("2024-12-13T09:00:00Z"), NOW, ZONE),
        )
    }

    @Test
    fun `a watched time after now counts as today`() {
        assertEquals(TimeAgo.Today, watchedAgo(NOW + 3.hours, NOW, ZONE))
    }

    @Test
    fun `highlights keep the ranges inside the text and leave out the others`() {
        val text = "the light"

        assertEquals(listOf(4..8), highlights(text, listOf(4..8)))
        assertEquals(listOf(0..2), highlights(text, listOf(0..2, 4..9, 12..14)))
        assertEquals(emptyList(), highlights("", listOf(0..0)))
    }

    @Test
    fun `line breaks are found last first, a CR LF pair as one`() {
        assertEquals(listOf(8..8, 3..4), lineBreaksFromLast("one\r\ntwo\nthree"))
        assertEquals(listOf(3..3), lineBreaksFromLast("one\rtwo"))
        assertEquals(emptyList(), lineBreaksFromLast("one two"))
    }
}
