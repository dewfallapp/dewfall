package io.github.dewfallapp.core.database

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.dewfallapp.core.model.DownloadFailure
import io.github.dewfallapp.core.model.VideoKind
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith

/** A week before MONDAY, for videos published long before anyone subscribed. */
private val LAST_WEEK: Instant = MONDAY - 7.days

/**
 * The background-sync spec's downloads that the app queues by itself, against the phone's own
 * SQLite: which videos it queues, the order it runs them in, what the user's queue reads, and the
 * waiting rows it removes.
 */
@RunWith(AndroidJUnit4::class)
class AppDownloadsQueryTest {
    private val database = inMemoryDatabase()
    private val videos = database.videoDao()
    private val channels = database.channelDao()
    private val watch = database.watchStateDao()
    private val kept = database.keptVideoDao()
    private val downloads = database.downloadDao()
    private val queue = database.downloadQueueDao()
    private val app = database.appDownloadDao()

    @AfterTest fun closeDatabase() = database.close()

    private suspend fun candidates(): List<String> =
        app.appCandidates(VideoKind.VIDEO).map { it.id }

    /** Queues the candidates as the app's rows, as RoomDownloadQueue does, at [at]. */
    private suspend fun queueForApp(at: Instant): Int =
        app.queueForApp(
            app.appCandidates(VideoKind.VIDEO).map {
                waiting(it.id, at).copy(publishedAt = it.publishedAt, byApp = true)
            },
        )

    /** A video of [channelId] published [hoursAfter] hours after [LAST_WEEK]. */
    private fun old(n: Int, hoursAfter: Int, channelId: String = CHANNEL_A) =
        video(videoId(n), channelId = channelId, publishedAt = LAST_WEEK + hoursAfter.hours)

    @Test
    fun theAppQueuesTheInboxsVideosNewestFirst() = runTest {
        channels.subscribe(channel(subscribedAt = MONDAY))
        // Listed in an order that differs from their publish order, as a save may list them.
        val fresh =
            listOf(
                video(videoId(1), publishedAt = TUESDAY + 1.hours),
                video(videoId(2), publishedAt = TUESDAY + 3.hours),
                video(videoId(3), publishedAt = TUESDAY + 2.hours),
            )
        videos.saveChannelUploads(details(), listed(WEDNESDAY, *fresh.toTypedArray()))

        assertEquals(listOf(videoId(2), videoId(3), videoId(1)), candidates())
        assertEquals(3, queueForApp(WEDNESDAY))

        val claimed = (1..3).map { app.claimNextForApp(WEDNESDAY)?.videoId }
        assertEquals(listOf(videoId(2), videoId(3), videoId(1)), claimed)
        assertNull(app.claimNextForApp(WEDNESDAY))
    }

    @Test
    fun aLaterNightsNewerVideoRunsBeforeAnEarlierNightsBacklog() = runTest {
        channels.subscribe(channel(subscribedAt = MONDAY))
        videos.saveChannelUploads(details(), listed(MONDAY, old(1, 3), old(2, 2)))
        assertEquals(2, queueForApp(MONDAY))
        val fresh = video(videoId(9), publishedAt = WEDNESDAY)
        videos.saveChannelUploads(details(), listed(WEDNESDAY, fresh, old(1, 3), old(2, 2)))
        assertEquals(1, queueForApp(WEDNESDAY))

        assertEquals(videoId(9), app.claimNextForApp(WEDNESDAY)?.videoId)
        assertEquals(videoId(1), app.claimNextForApp(WEDNESDAY)?.videoId)
        assertEquals(videoId(2), app.claimNextForApp(WEDNESDAY)?.videoId)
    }

    @Test
    fun theAppQueuesOnlyWhatTheInboxShows() = runTest {
        channels.subscribe(channel(subscribedAt = MONDAY))
        val saved =
            listOf(
                video(videoId(1), publishedAt = TUESDAY),
                video(videoId(2), publishedAt = TUESDAY - 1.hours),
                video(videoId(3), publishedAt = TUESDAY - 2.hours, kind = VideoKind.SHORT),
                video(videoId(4), publishedAt = TUESDAY - 3.hours, kind = VideoKind.LIVE),
                old(5, 3),
                old(6, 2),
                old(7, 1),
            )
        videos.saveChannelUploads(details(), listed(TUESDAY, *saved.toTypedArray()))
        watch.markWatched(videoId(2), TUESDAY)
        // Old and not new, but started since subscribing, so the inbox shows it.
        watch.savePosition(videoId(7), positionMs = 60_000, now = TUESDAY)

        assertEquals(listOf(videoId(1), videoId(7)), candidates())
    }

    @Test
    fun aVideoThatHadADownloadIsNeverQueuedAgain() = runTest {
        channels.subscribe(channel(subscribedAt = MONDAY))
        val fresh = (1..3).map { video(videoId(it), publishedAt = TUESDAY + it.hours) }
        videos.saveChannelUploads(details(), listed(TUESDAY, *fresh.toTypedArray()))
        // The user downloaded 1 and removed it, and 2 still has a download.
        downloads.request(waiting(videoId(1)))
        downloads.remove(videoId(1))
        downloads.request(waiting(videoId(2)))

        assertEquals(listOf(videoId(3)), candidates())
        assertEquals(1, queueForApp(TUESDAY))
        // The app's row, cancelled, leaves its history behind.
        downloads.remove(videoId(3))
        assertEquals(emptyList(), candidates())
    }

    @Test
    fun theUsersQueueNeverReadsTheAppsRows() = runTest {
        channels.subscribe(channel(subscribedAt = MONDAY))
        videos.saveChannelUploads(
            details(),
            listed(TUESDAY, video(videoId(1), publishedAt = TUESDAY)),
        )
        queueForApp(TUESDAY)

        assertNull(queue.claimNext(TUESDAY))
        assertEquals(emptyList(), queue.queuedStates())
        app.claimNextForApp(TUESDAY)
        // A row the app's run left DOWNLOADING doesn't count for the user's stop check either.
        assertEquals(emptyList(), queue.queuedStates())
        assertEquals(1, queue.resetDownloading(WEDNESDAY))
        app.claimNextForApp(WEDNESDAY)
        assertEquals(0, app.resetUserDownloading(WEDNESDAY))
    }

    @Test
    fun aStopPausesOnlyTheUsersRows() = runTest {
        channels.subscribe(channel(subscribedAt = MONDAY))
        videos.saveChannelUploads(
            details(),
            listed(TUESDAY, video(videoId(1), publishedAt = TUESDAY)),
        )
        queueForApp(TUESDAY)
        downloads.request(waiting(videoId(2)))

        app.pauseQueued(WEDNESDAY)

        assertEquals(DownloadState.WAITING, downloads.row(videoId(1))?.state)
        assertEquals(DownloadState.PAUSED, downloads.row(videoId(2))?.state)
    }

    @Test
    fun goingOnWithAPausedOrFailedAppsRowMakesItTheUsers() = runTest {
        channels.subscribe(channel(subscribedAt = MONDAY))
        val fresh = (1..2).map { video(videoId(it), publishedAt = TUESDAY + it.hours) }
        videos.saveChannelUploads(details(), listed(TUESDAY, *fresh.toTypedArray()))
        queueForApp(TUESDAY)
        downloads.pause(videoId(1), TUESDAY)
        app.claimNextForApp(TUESDAY)?.let {
            queue.fail(it.videoId, DownloadFailure.YOUTUBE, true, TUESDAY)
        }

        assertTrue(downloads.request(waiting(videoId(1), WEDNESDAY)))
        assertTrue(downloads.request(waiting(videoId(2), WEDNESDAY)))

        assertEquals(false, downloads.row(videoId(1))?.byApp)
        assertEquals(false, downloads.row(videoId(2))?.byApp)
        assertEquals(videoId(2), queue.claimNext(WEDNESDAY)?.videoId)
    }

    @Test
    fun askingForAnAppsWaitingRowMakesItTheUsers() = runTest {
        channels.subscribe(channel(subscribedAt = MONDAY))
        videos.saveChannelUploads(
            details(),
            listed(TUESDAY, video(videoId(1), publishedAt = TUESDAY)),
        )
        queueForApp(TUESDAY)
        // A night's run chose its formats, wrote part of it and tried YouTube twice, then put it
        // back, so the request has a row with something to keep and something to clear.
        assertEquals(videoId(1), app.claimNextForApp(TUESDAY)?.videoId)
        assertEquals(
            1,
            queue.setFormats(
                videoId(1),
                22,
                "video/mp4",
                900,
                140,
                "audio/mp4",
                100,
                "en",
                TUESDAY,
            ),
        )
        assertEquals(1, queue.setProgress(videoId(1), 400, TUESDAY))
        assertEquals(1, queue.backToWaiting(videoId(1), 2, TUESDAY))
        val before = requireNotNull(downloads.row(videoId(1)))
        assertEquals(DownloadState.WAITING, before.state)
        assertTrue(before.byApp)
        assertEquals(2, before.youtubeTries)
        assertEquals(400L, before.downloadedBytes)
        assertEquals(22, before.videoItag)
        assertEquals(140, before.audioItag)

        assertTrue(downloads.request(waiting(videoId(1), WEDNESDAY)))

        val after = requireNotNull(downloads.row(videoId(1)))
        assertEquals(DownloadState.WAITING, after.state)
        assertFalse(after.byApp)
        assertEquals(WEDNESDAY, after.requestedAt)
        assertEquals(0, after.youtubeTries)
        assertEquals(
            before.copy(
                byApp = false,
                requestedAt = WEDNESDAY,
                updatedAt = WEDNESDAY,
                youtubeTries = 0,
            ),
            after,
        )
        assertEquals(videoId(1), queue.claimNext(WEDNESDAY)?.videoId)
    }

    @Test
    fun askingForAUsersWaitingRowOrAnAppsRunningRowChangesNothing() = runTest {
        channels.subscribe(channel(subscribedAt = MONDAY))
        videos.saveChannelUploads(
            details(),
            listed(TUESDAY, video(videoId(1), publishedAt = TUESDAY)),
        )
        queueForApp(TUESDAY)
        assertEquals(videoId(1), app.claimNextForApp(TUESDAY)?.videoId)
        downloads.request(waiting(videoId(2), MONDAY))
        val running = downloads.row(videoId(1))
        val users = downloads.row(videoId(2))

        assertFalse(downloads.request(waiting(videoId(1), WEDNESDAY)))
        assertFalse(downloads.request(waiting(videoId(2), WEDNESDAY)))

        assertEquals(running, downloads.row(videoId(1)))
        assertEquals(users, downloads.row(videoId(2)))
    }

    @Test
    fun theCountHoldsOnlyTheAppsWaitingAndRunningRows() = runTest {
        assertEquals(0, app.countAppQueued())
        app.insertAppRows(
            listOf(
                waiting(videoId(1)).copy(byApp = true),
                waiting(videoId(2)).copy(byApp = true, state = DownloadState.DOWNLOADING),
                waiting(videoId(3)).copy(byApp = true, state = DownloadState.PAUSED),
                waiting(videoId(4)).copy(byApp = true, state = DownloadState.FAILED),
                waiting(videoId(5)).copy(byApp = true, state = DownloadState.DOWNLOADED),
                waiting(videoId(6)),
                waiting(videoId(7)).copy(state = DownloadState.DOWNLOADING),
            ),
        )

        assertEquals(2, app.countAppQueued())
    }

    @Test
    fun theFailureOfAFailedRowIsRead() = runTest {
        downloads.request(waiting(videoId(1)))
        queue.claimNext(MONDAY)
        queue.fail(videoId(1), DownloadFailure.NO_SPACE, true, MONDAY)
        downloads.request(waiting(videoId(2)))

        assertEquals(DownloadFailure.NO_SPACE, app.failureOf(videoId(1)))
        assertNull(app.failureOf(videoId(2)))
    }

    @Test
    fun waitingAppsRowsThatLeftTheInboxAreRemovedUnlessKept() = runTest {
        channels.subscribe(channel(subscribedAt = MONDAY))
        channels.subscribe(channel(id = CHANNEL_B, subscribedAt = MONDAY))
        val a = (1..5).map { video(videoId(it), publishedAt = TUESDAY + it.hours) }
        videos.saveChannelUploads(details(), listed(TUESDAY, *a.toTypedArray()))
        val b = video(videoId(9), channelId = CHANNEL_B, publishedAt = TUESDAY)
        videos.saveChannelUploads(details(id = CHANNEL_B), listed(TUESDAY, b))
        assertEquals(6, queueForApp(TUESDAY))
        // 1 is watched, 2 is watched and kept, 3 is paused, 4 failed, 5 was started and stays.
        watch.markWatched(videoId(1), WEDNESDAY)
        watch.markWatched(videoId(2), WEDNESDAY)
        kept.keep(videoId(2), WEDNESDAY)
        watch.markWatched(videoId(3), WEDNESDAY)
        downloads.pause(videoId(3), WEDNESDAY)
        watch.markWatched(videoId(4), WEDNESDAY)
        queue.markDownloading(videoId(4), WEDNESDAY)
        queue.fail(videoId(4), DownloadFailure.YOUTUBE, true, WEDNESDAY)
        watch.savePosition(videoId(5), positionMs = 60_000, now = WEDNESDAY)
        // And the user unsubscribes from channel B.
        channels.unsubscribe(CHANNEL_B)

        assertEquals(2, app.removeLeftInbox(VideoKind.VIDEO))

        val left = downloads.downloads().first().map { it.videoId }.toSet()
        assertEquals(setOf(videoId(2), videoId(3), videoId(4), videoId(5)), left)
        // Their history stays, so the app never queues them again.
        channels.subscribe(channel(id = CHANNEL_B, subscribedAt = WEDNESDAY))
        assertEquals(emptyList(), candidates())
    }

    @Test
    fun aRowThatLeftTheInboxWithBytesEndsTheWaitForSpace() = runTest {
        channels.subscribe(channel(subscribedAt = MONDAY))
        val a = (1..3).map { video(videoId(it), publishedAt = TUESDAY + it.hours) }
        videos.saveChannelUploads(details(), listed(TUESDAY, *a.toTypedArray()))
        assertEquals(3, queueForApp(TUESDAY))
        // 3 runs, meets the limit with 100 bytes and waits; 1 waits with none.
        app.markAppDownloading(videoId(3), WEDNESDAY)
        queue.setProgress(videoId(3), 100, WEDNESDAY)
        queue.waitForSpace(videoId(3), youtubeTries = 0, limitBytes = 10_000, WEDNESDAY)

        // 1, which holds no bytes, leaves the inbox: the wait goes on.
        watch.markWatched(videoId(1), WEDNESDAY)
        assertEquals(1, app.removeLeftInbox(VideoKind.VIDEO))
        assertTrue(downloads.spaceWait().first().holds)

        // 3, which holds bytes, leaves it: the wait ends.
        watch.markWatched(videoId(3), WEDNESDAY)
        assertEquals(1, app.removeLeftInbox(VideoKind.VIDEO))
        assertFalse(downloads.spaceWait().first().exists)
    }

    @Test
    fun theDownloadsScreenListsTheUsersRowsThenTheAppsNewestFirst() = runTest {
        channels.subscribe(channel(subscribedAt = MONDAY))
        videos.saveChannelUploads(details(), listed(MONDAY, old(1, 3), old(2, 2)))
        queueForApp(MONDAY)
        downloads.request(waiting(videoId(8), TUESDAY))
        val fresh = video(videoId(9), publishedAt = WEDNESDAY)
        videos.saveChannelUploads(details(), listed(WEDNESDAY, fresh, old(1, 3), old(2, 2)))
        queueForApp(WEDNESDAY)
        downloads.request(waiting(videoId(7), WEDNESDAY))

        assertEquals(
            listOf(videoId(8), videoId(7), videoId(9), videoId(1), videoId(2)),
            downloads.downloads().first().map { it.videoId },
        )
    }

    @Test
    fun aVideoThatGotADownloadAfterTheCandidatesWereReadIsLeftOut() = runTest {
        channels.subscribe(channel(subscribedAt = MONDAY))
        val fresh = (1..2).map { video(videoId(it), publishedAt = TUESDAY + it.hours) }
        videos.saveChannelUploads(details(), listed(TUESDAY, *fresh.toTypedArray()))
        val rows =
            app.appCandidates(VideoKind.VIDEO).map {
                waiting(it.id, TUESDAY).copy(publishedAt = it.publishedAt, byApp = true)
            }
        // Between the read and the queueing, the user downloads 1 and removes it again.
        downloads.request(waiting(videoId(1)))
        downloads.remove(videoId(1))

        assertEquals(1, app.queueForApp(rows))

        assertNull(downloads.row(videoId(1)))
        assertEquals(true, downloads.row(videoId(2))?.byApp)
    }
}
