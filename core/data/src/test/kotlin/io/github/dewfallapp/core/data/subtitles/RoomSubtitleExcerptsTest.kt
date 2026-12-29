package io.github.dewfallapp.core.data.subtitles

import io.github.dewfallapp.core.database.SubtitleExcerptDao
import io.github.dewfallapp.core.database.SubtitleExcerptRow
import io.github.dewfallapp.core.model.SubtitleExcerpt
import io.github.dewfallapp.core.model.SubtitleExcerptLine
import io.github.dewfallapp.core.model.VideoId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest

private val WATCHED = Instant.parse("2026-11-18T09:00:00Z")
private val VIDEO = VideoId("v0000000001")

private val ROWS =
    listOf(
        SubtitleExcerptRow(7, 10_000, "one", "Starlight", "Orbit Hour", WATCHED),
        SubtitleExcerptRow(8, 12_000, "two", "Starlight", "Orbit Hour", WATCHED),
    )

/** Answers with [answers] and records what it was asked. */
private class FakeSubtitleExcerptDao(private val answers: Flow<List<SubtitleExcerptRow>>) :
    SubtitleExcerptDao {
    val calls = mutableListOf<Triple<String, Long, Int>>()

    override fun around(videoId: String, lineId: Long, each: Int): Flow<List<SubtitleExcerptRow>> {
        calls += Triple(videoId, lineId, each)
        return answers
    }
}

class RoomSubtitleExcerptsTest {
    @Test
    fun `it asks for three lines on each side and maps them`() = runTest {
        val dao = FakeSubtitleExcerptDao(flowOf(ROWS))

        val excerpts = RoomSubtitleExcerpts(dao).around(VIDEO, lineId = 8).toList()

        assertEquals(listOf(Triple(VIDEO.value, 8L, 3)), dao.calls)
        val expected =
            SubtitleExcerpt(
                title = "Starlight",
                channelName = "Orbit Hour",
                watchedAt = WATCHED,
                lines =
                    listOf(
                        SubtitleExcerptLine(7, 10.seconds, "one"),
                        SubtitleExcerptLine(8, 12.seconds, "two"),
                    ),
            )
        assertEquals(listOf<SubtitleExcerpt?>(expected), excerpts)
    }

    @Test
    fun `a line that goes gives null, and the same answer again gives nothing`() = runTest {
        val dao = FakeSubtitleExcerptDao(flowOf(ROWS, ROWS.toList(), emptyList(), emptyList()))

        val excerpts = RoomSubtitleExcerpts(dao).around(VIDEO, lineId = 8).toList()

        assertEquals(listOf(2, null), excerpts.map { it?.lines?.size })
    }

    @Test
    fun `a database that fails throws`() = runTest {
        val dao = FakeSubtitleExcerptDao(flow { error("disk") })

        assertFailsWith<IllegalStateException> {
            RoomSubtitleExcerpts(dao).around(VIDEO, lineId = 8).toList()
        }
    }
}
