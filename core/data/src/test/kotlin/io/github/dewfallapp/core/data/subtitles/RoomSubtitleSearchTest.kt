package io.github.dewfallapp.core.data.subtitles

import io.github.dewfallapp.core.database.SubtitleMatchRow
import io.github.dewfallapp.core.database.SubtitleSearchDao
import io.github.dewfallapp.core.model.ChannelId
import io.github.dewfallapp.core.model.SubtitleMoment
import io.github.dewfallapp.core.model.SubtitleSearchResults
import io.github.dewfallapp.core.model.SubtitleSearchVideo
import io.github.dewfallapp.core.model.Thumbnail
import io.github.dewfallapp.core.model.VideoId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest

private val TODAY = Instant.parse("2026-11-18T09:00:00Z")
private const val CHANNEL = "UCaaaaaaaaaaaaaaaaaaaaaa"
private val THUMBNAILS = listOf(Thumbnail("https://i.example.invalid/vi/x/hq.jpg", 480, 360))

private fun videoId(n: Int): String = "v" + n.toString().padStart(10, '0')

private fun row(
    id: Long,
    video: Int,
    startMs: Long,
    watchedAt: Instant = TODAY,
    text: String = "light",
    offsets: String = "0 0 0 5",
) =
    SubtitleMatchRow(
        id = id,
        videoId = videoId(video),
        startMs = startMs,
        endMs = startMs + 2_000,
        text = text,
        matchOffsets = offsets,
        title = "Video $video",
        channelId = CHANNEL,
        channelName = "Tidewater Woodshop",
        durationMs = 2_160_000,
        thumbnails = THUMBNAILS,
        watchedAt = watchedAt,
    )

/**
 * Records each call and answers with [rows], or throws [failure]. Its saved IDs are [savedIds] and
 * its covered IDs [coveredIds], Flows that a test may give any answers.
 */
private class FakeSubtitleSearchDao(
    private val rows: List<SubtitleMatchRow> = emptyList(),
    private val failure: Exception? = null,
    private val savedIds: Flow<List<String>> = MutableStateFlow(emptyList()),
    private val coveredIds: Flow<List<String>> = MutableStateFlow(emptyList()),
) : SubtitleSearchDao() {
    val calls = mutableListOf<Pair<String, Int>>()

    override fun savedVideoIds(): Flow<List<String>> = savedIds

    override fun coveredVideoIds(): Flow<List<String>> = coveredIds

    override suspend fun search(match: String, limit: Int): List<SubtitleMatchRow> {
        calls += match to limit
        failure?.let { throw it }
        return rows.take(limit)
    }
}

class RoomSubtitleSearchTest {
    @Test
    fun `a query with no letter or digit reads nothing`() = runTest {
        val dao = FakeSubtitleSearchDao(listOf(row(1, 1, 0)))

        val results = RoomSubtitleSearch(dao).search("?! --")

        assertSame(SubtitleSearchResults.EMPTY, results)
        assertEquals(emptyList(), dao.calls)
    }

    @Test
    fun `it asks for the built match and one line more than the cap`() = runTest {
        val dao = FakeSubtitleSearchDao()

        RoomSubtitleSearch(dao).search("light straightedge")

        assertEquals(listOf("\"light*\" \"straightedge*\"" to 501), dao.calls)
    }

    @Test
    fun `five hundred lines are all, with no more`() = runTest {
        val rows = (500 downTo 1).map { row(it.toLong(), 1, it * 1_000L) }

        val results = RoomSubtitleSearch(FakeSubtitleSearchDao(rows)).search("light")

        assertEquals(500, results.videos.single().moments.size)
        assertFalse(results.hasMore)
    }

    @Test
    fun `five hundred and one lines keep the first five hundred and say more`() = runTest {
        // Rowids descending, as the query gives them: the 501st row is the smallest rowid.
        val rows = (501 downTo 1).map { row(it.toLong(), 1, it * 1_000L) }

        val results = RoomSubtitleSearch(FakeSubtitleSearchDao(rows)).search("light")

        val moments = results.videos.single().moments
        assertEquals(500, moments.size)
        assertEquals((2L..501L).toList(), moments.map { it.lineId })
        assertTrue(results.hasMore)
    }

    @Test
    fun `videos come newest watched first, whatever their row order`() = runTest {
        // Video 1 was saved last, so its rows come first, but video 2 was watched later.
        val rows =
            listOf(
                row(30, 1, 5_000, watchedAt = TODAY - 7.days),
                row(20, 2, 9_000, watchedAt = TODAY),
                row(10, 3, 1_000, watchedAt = TODAY - 4.days),
            )

        val results = RoomSubtitleSearch(FakeSubtitleSearchDao(rows)).search("light")

        assertEquals(
            listOf(videoId(2), videoId(3), videoId(1)),
            results.videos.map { it.videoId.value },
        )
    }

    @Test
    fun `videos watched at the same time come by their IDs`() = runTest {
        val rows = listOf(row(20, 2, 0), row(10, 1, 0))

        val results = RoomSubtitleSearch(FakeSubtitleSearchDao(rows)).search("light")

        assertEquals(listOf(videoId(1), videoId(2)), results.videos.map { it.videoId.value })
    }

    @Test
    fun `a video's lines come by start, then ID`() = runTest {
        val rows =
            listOf(
                row(14, 1, 2_461_000),
                row(13, 1, 192_000),
                row(12, 1, 1_104_000),
                row(11, 1, 192_000),
            )

        val results = RoomSubtitleSearch(FakeSubtitleSearchDao(rows)).search("light")

        assertEquals(listOf(11L, 13L, 12L, 14L), results.videos.single().moments.map { it.lineId })
    }

    @Test
    fun `every column is mapped`() = runTest {
        val rows =
            listOf(
                row(
                    id = 7,
                    video = 1,
                    startMs = 468_000,
                    text = "Hold the straightedge against the light",
                    offsets = "0 0 34 5",
                ),
            )

        val results = RoomSubtitleSearch(FakeSubtitleSearchDao(rows)).search("light")

        assertEquals(
            SubtitleSearchResults(
                videos =
                    listOf(
                        SubtitleSearchVideo(
                            videoId = VideoId(videoId(1)),
                            title = "Video 1",
                            channelId = ChannelId(CHANNEL),
                            channelName = "Tidewater Woodshop",
                            duration = 2_160_000.milliseconds,
                            thumbnails = THUMBNAILS,
                            watchedAt = TODAY,
                            moments =
                                listOf(
                                    SubtitleMoment(
                                        lineId = 7,
                                        start = 468_000.milliseconds,
                                        end = 470_000.milliseconds,
                                        text = "Hold the straightedge against the light",
                                        matches = listOf(34..38),
                                    ),
                                ),
                        ),
                    ),
                hasMore = false,
            ),
            results,
        )
    }

    @Test
    fun `missing details stay missing`() = runTest {
        val rows =
            listOf(
                row(1, 1, 0)
                    .copy(
                        title = null,
                        channelId = null,
                        channelName = null,
                        durationMs = null,
                        thumbnails = emptyList(),
                    ),
            )

        val video = RoomSubtitleSearch(FakeSubtitleSearchDao(rows)).search("light").videos.single()

        assertEquals(null, video.title)
        assertEquals(null, video.channelId)
        assertEquals(null, video.channelName)
        assertEquals(null, video.duration)
        assertEquals(emptyList(), video.thumbnails)
    }

    @Test
    fun `a database failure is thrown on`() = runTest {
        val failure = IllegalStateException("The database failed")

        val thrown =
            assertFailsWith<IllegalStateException> {
                RoomSubtitleSearch(FakeSubtitleSearchDao(failure = failure)).search("light")
            }

        assertSame(failure, thrown)
    }

    @Test
    fun `saved IDs become a set of video IDs`() = runTest {
        val dao = FakeSubtitleSearchDao(savedIds = flow { emit(listOf(videoId(2), videoId(1))) })

        val sets = RoomSubtitleSearch(dao).savedVideoIds().toList()

        assertEquals(listOf(setOf(VideoId(videoId(1)), VideoId(videoId(2)))), sets)
    }

    @Test
    fun `the same saved set twice in a row comes once`() = runTest {
        val answers = flow {
            emit(listOf(videoId(1)))
            emit(listOf(videoId(1)))
            emit(listOf(videoId(1), videoId(2)))
            emit(listOf(videoId(2), videoId(1)))
            emit(emptyList())
        }

        val sets =
            RoomSubtitleSearch(FakeSubtitleSearchDao(savedIds = answers)).savedVideoIds().toList()

        assertEquals(
            listOf(
                setOf(VideoId(videoId(1))),
                setOf(VideoId(videoId(1)), VideoId(videoId(2))),
                emptySet(),
            ),
            sets,
        )
    }

    @Test
    fun `a failed read of the saved IDs is thrown on`() = runTest {
        val failure = IllegalStateException("The database failed")
        val dao = FakeSubtitleSearchDao(savedIds = flow { throw failure })

        val thrown =
            assertFailsWith<IllegalStateException> {
                RoomSubtitleSearch(dao).savedVideoIds().toList()
            }

        assertSame(failure, thrown)
    }

    @Test
    fun `covered IDs become a set of video IDs, without repeats`() = runTest {
        val answers = flow {
            emit(listOf(videoId(2), videoId(1)))
            emit(listOf(videoId(1), videoId(2)))
            emit(listOf(videoId(2)))
        }

        val sets =
            RoomSubtitleSearch(FakeSubtitleSearchDao(coveredIds = answers))
                .coveredVideoIds()
                .toList()

        assertEquals(
            listOf(setOf(VideoId(videoId(1)), VideoId(videoId(2))), setOf(VideoId(videoId(2)))),
            sets,
        )
    }

    @Test
    fun `a failed read of the covered IDs is thrown on`() = runTest {
        val failure = IllegalStateException("The database failed")
        val dao = FakeSubtitleSearchDao(coveredIds = flow { throw failure })

        val thrown =
            assertFailsWith<IllegalStateException> {
                RoomSubtitleSearch(dao).coveredVideoIds().toList()
            }

        assertSame(failure, thrown)
    }
}
