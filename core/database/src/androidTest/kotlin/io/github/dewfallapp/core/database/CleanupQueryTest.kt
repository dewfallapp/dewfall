package io.github.dewfallapp.core.database

import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith

/** The cleanup spec's choice of finished downloads, as CleanupDao's queries make it. */
@RunWith(AndroidJUnit4::class)
class CleanupQueryTest {
    private val database = inMemoryDatabase()
    private val downloads = database.downloadDao()
    private val cleanup = database.cleanupDao()
    private val watch = database.watchStateDao()
    private val kept = database.keptVideoDao()

    private val cutoff: Instant = WEDNESDAY
    private val before: Instant = cutoff - 1.hours
    private val after: Instant = cutoff + 1.hours

    @AfterTest fun closeDatabase() = database.close()

    /** Video [n]'s download, asked for at [requested], in [state] since [updated]. */
    private suspend fun download(
        n: Int,
        requested: Instant = MONDAY,
        updated: Instant = MONDAY + 1.hours,
        state: DownloadState = DownloadState.DOWNLOADED,
    ) {
        downloads.insertIfAbsent(
            waiting(videoId(n), requested)
                .copy(state = state, updatedAt = updated, downloadedBytes = 100),
        )
    }

    /**
     * Video [n]'s watch state, marked watched at [watchedAt], or not, last changed at [updated].
     */
    private suspend fun watchState(n: Int, watchedAt: Instant?, updated: Instant = watchedAt!!) {
        watch.insertIfMissing(
            WatchStateEntity(
                videoId(n),
                positionMs = 0,
                watchedAt = watchedAt,
                updatedAt = updated,
            ),
        )
    }

    private suspend fun watchedRule(held: String? = null) =
        cleanup.cleanupCandidates(cutoff, null, held).map { it.videoId }.sorted()

    private suspend fun unwatchedRule(held: String? = null) =
        cleanup.cleanupCandidates(null, cutoff, held).map { it.videoId }.sorted()

    @Test
    fun theWatchedRuleTakesMarksAtOrBeforeItsCutoff() = runTest {
        download(1)
        watchState(1, before)
        download(2)
        watchState(2, cutoff)
        download(3)
        watchState(3, cutoff + 1.milliseconds)
        download(4)

        assertEquals(listOf(videoId(1), videoId(2)), watchedRule())
    }

    @Test
    fun theUnwatchedRuleTakesDownloadsFinishedAtOrBeforeItsCutoff() = runTest {
        download(1, updated = before)
        download(2, updated = cutoff)
        download(3, updated = cutoff + 1.milliseconds)
        download(4, updated = before)
        watchState(4, before)

        // 4 is watched, so only the watched rule may take it.
        assertEquals(listOf(videoId(1), videoId(2)), unwatchedRule())
    }

    @Test
    fun anUnwatchedVideoTouchedAfterTheCutoffStays() = runTest {
        download(1, updated = before)
        watchState(1, watchedAt = null, updated = cutoff)
        download(2, updated = before)
        watchState(2, watchedAt = null, updated = cutoff + 1.milliseconds)

        assertEquals(listOf(videoId(1)), unwatchedRule())
    }

    @Test
    fun keptVideosStay() = runTest {
        download(1)
        watchState(1, before)
        download(2, updated = before)
        kept.keep(videoId(1), MONDAY)
        kept.keep(videoId(2), MONDAY)

        assertEquals(emptyList(), cleanup.cleanupCandidates(cutoff, cutoff, null))
    }

    @Test
    fun theHeldVideoStays() = runTest {
        download(1)
        watchState(1, before)
        download(2)
        watchState(2, before)
        download(3, updated = before)

        assertEquals(listOf(videoId(2)), watchedRule(held = videoId(1)))
        assertEquals(emptyList(), unwatchedRule(held = videoId(3)))
    }

    @Test
    fun unfinishedDownloadsStay() = runTest {
        val unfinished =
            listOf(
                DownloadState.WAITING,
                DownloadState.DOWNLOADING,
                DownloadState.PAUSED,
                DownloadState.FAILED,
            )
        unfinished.forEachIndexed { i, state ->
            download(i, updated = MONDAY, state = state)
            watchState(i, before)
            download(i + 10, updated = MONDAY, state = state)
        }

        assertEquals(emptyList(), cleanup.cleanupCandidates(cutoff, cutoff, null))
    }

    @Test
    fun aVideoWatchedBeforeItWasDownloadedAgainIsLeftByTheWatchedRule() = runTest {
        // Watched on Monday, then downloaded again on Tuesday.
        download(1, requested = TUESDAY, updated = TUESDAY + 1.hours)
        watchState(1, MONDAY)

        assertEquals(emptyList(), watchedRule())
        assertEquals(listOf(videoId(1)), unwatchedRule())
        assertEquals(emptyList(), cleanup.watchedFinishedIds().first())
    }

    @Test
    fun aMarkDuringTheDownloadCountsAsWatched() = runTest {
        download(1, requested = MONDAY, updated = TUESDAY)
        watchState(1, MONDAY + 1.hours)

        assertEquals(listOf(videoId(1)), watchedRule())
        assertEquals(emptyList(), unwatchedRule())
        assertEquals(listOf(videoId(1)), cleanup.watchedFinishedIds().first())
    }

    @Test
    fun nullCutoffsTakeNothing() = runTest {
        download(1, updated = before)
        download(2)
        watchState(2, before)

        assertEquals(emptyList(), cleanup.cleanupCandidates(null, null, null))
    }

    @Test
    fun removingDeletesExactlyTheRowsItReturns() = runTest {
        download(1)
        watchState(1, before)
        download(2, updated = before)
        download(3)
        watchState(3, after)
        download(4, state = DownloadState.WAITING)
        watchState(4, before)
        download(5)
        watchState(5, before)
        kept.keep(videoId(5), MONDAY)

        val removed = cleanup.removeForCleanup(cutoff, cutoff, null).map { it.videoId }.sorted()

        assertEquals(listOf(videoId(1), videoId(2)), removed)
        val left = downloads.downloads().first().map { it.videoId }.sorted()
        assertEquals(listOf(videoId(3), videoId(4), videoId(5)), left)
    }

    @Test
    fun removingMoreRowsThanOneStatementTakes() = runTest {
        for (n in 1..1200) {
            download(n, updated = before)
        }

        assertEquals(1200, cleanup.removeForCleanup(null, cutoff, null).size)
        assertEquals(emptyList(), downloads.downloads().first())
    }

    @Test
    fun watchedFinishedIdsLeaveOutKeptUnwatchedAndUnfinished() = runTest {
        download(1)
        watchState(1, before)
        download(2)
        watchState(2, after + 7.days)
        download(3)
        watchState(3, before)
        kept.keep(videoId(3), MONDAY)
        download(4)
        download(5, state = DownloadState.PAUSED)
        watchState(5, before)
        download(6)
        watchState(6, watchedAt = null, updated = before)

        assertEquals(listOf(videoId(1), videoId(2)), cleanup.watchedFinishedIds().first())
    }
}
