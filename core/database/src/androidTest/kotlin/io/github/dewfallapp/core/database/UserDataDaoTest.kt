package io.github.dewfallapp.core.database

import androidx.room3.useWriterConnection
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith

/** The data-export spec's read of the rows and the import's merge, on the phone's SQLite. */
@RunWith(AndroidJUnit4::class)
class UserDataDaoTest {
    private val database = inMemoryDatabase()
    private val userData = database.userDataDao()
    private val channels = database.channelDao()
    private val watch = database.watchStateDao()
    private val kept = database.keptVideoDao()
    private val downloads = database.downloadDao()
    private val cleanup = database.cleanupDao()

    @AfterTest fun closeDatabase() = database.close()

    private fun state(
        n: Int,
        position: Long,
        watchedAt: Instant?,
        at: Instant,
    ) = WatchStateEntity(videoId(n), position, watchedAt, at)

    // The snapshot

    @Test
    fun theSnapshotHoldsEveryRowTheExportCarries() = runTest {
        channels.subscribe(channel(id = CHANNEL_A, name = "A", subscribedAt = TUESDAY))
        channels.subscribe(channel(id = CHANNEL_B, name = "B", subscribedAt = MONDAY))
        watch.savePosition(videoId(1), 250_000, MONDAY)
        watch.markWatched(videoId(2), TUESDAY)
        kept.keep(videoId(2), WEDNESDAY)

        val rows = userData.snapshot()

        assertEquals(
            listOf(
                SubscriptionRow(CHANNEL_B, "B", MONDAY),
                SubscriptionRow(CHANNEL_A, "A", TUESDAY),
            ),
            rows.subscriptions,
        )
        assertEquals(
            listOf(state(1, 250_000, null, MONDAY), state(2, 0, TUESDAY, TUESDAY)),
            rows.watchStates,
        )
        assertEquals(listOf(KeptVideoEntity(videoId(2), WEDNESDAY)), rows.kept)
        assertEquals(emptyList(), rows.hadDownload)
    }

    @Test
    fun anEmptyPhoneGivesEmptyLists() = runTest {
        assertEquals(
            UserDataRows(emptyList(), emptyList(), emptyList(), emptyList()),
            userData.snapshot(),
        )
    }

    @Test
    fun theListLeavesOutDownloadsOnThePhoneOrQueuedAndKeepsTheRest() = runTest {
        // Every state a row can have, and one removed download with no row left.
        val states =
            listOf(
                DownloadState.WAITING,
                DownloadState.DOWNLOADING,
                DownloadState.DOWNLOADED,
                DownloadState.PAUSED,
                DownloadState.FAILED,
            )
        for ((index, downloadState) in states.withIndex()) {
            val id = videoId(index + 1)
            downloads.request(waiting(id))
            database.useWriterConnection { connection ->
                connection.usePrepared("UPDATE downloads SET state = ? WHERE video_id = ?") {
                    it.bindText(1, downloadState.name)
                    it.bindText(2, id)
                    it.step()
                }
            }
        }
        downloads.request(waiting(videoId(9)))
        downloads.remove(videoId(9))

        val listed = userData.snapshot().hadDownload

        // PAUSED (4), FAILED (5) and the removed one (9) stay.
        assertEquals(listOf(videoId(4), videoId(5), videoId(9)), listed)
    }

    // The merge

    @Test
    fun aNewChannelIsSubscribedWithTheFilesNameAndTime() = runTest {
        userData.merge(rows(subscriptions = listOf(SubscriptionRow(CHANNEL_A, "A", MONDAY))))

        assertEquals(
            ChannelEntity(CHANNEL_A, "A", "", emptyList(), MONDAY),
            channels.channel(CHANNEL_A),
        )
    }

    @Test
    fun aSubscribedChannelKeepsThePhonesRow() = runTest {
        val phone = channel(id = CHANNEL_A, name = "Phone's name", subscribedAt = TUESDAY)
        channels.subscribe(phone)

        userData.merge(
            rows(
                subscriptions =
                    listOf(
                        SubscriptionRow(CHANNEL_A, "File's name", MONDAY),
                        SubscriptionRow(CHANNEL_B, "B", MONDAY),
                    ),
            ),
        )

        assertEquals(phone, channels.channel(CHANNEL_A))
        assertEquals(MONDAY, channels.channel(CHANNEL_B)?.subscribedAt)
    }

    @Test
    fun aNewWatchStateIsAdded() = runTest {
        userData.merge(rows(watchStates = listOf(state(1, 100, null, MONDAY))))

        assertEquals(listOf(state(1, 100, null, MONDAY)), userData.snapshot().watchStates)
    }

    @Test
    fun theLaterWatchStateWins() = runTest {
        watch.savePosition(videoId(1), 120_000, MONDAY)

        userData.merge(rows(watchStates = listOf(state(1, 0, WEDNESDAY, WEDNESDAY))))

        assertEquals(listOf(state(1, 0, WEDNESDAY, WEDNESDAY)), userData.snapshot().watchStates)
    }

    @Test
    fun thePhonesLaterWatchStateStays() = runTest {
        watch.markWatched(videoId(1), MONDAY)
        watch.markUnwatched(videoId(1), WEDNESDAY)

        userData.merge(rows(watchStates = listOf(state(1, 0, TUESDAY, TUESDAY))))

        assertEquals(listOf(state(1, 0, null, WEDNESDAY)), userData.snapshot().watchStates)
    }

    @Test
    fun aTieKeepsThePhonesWatchState() = runTest {
        watch.savePosition(videoId(1), 120_000, MONDAY)

        userData.merge(rows(watchStates = listOf(state(1, 5, MONDAY, MONDAY))))

        assertEquals(listOf(state(1, 120_000, null, MONDAY)), userData.snapshot().watchStates)
    }

    @Test
    fun aKeepTakesTheEarlierTime() = runTest {
        kept.keep(videoId(1), WEDNESDAY)
        kept.keep(videoId(2), MONDAY)

        userData.merge(
            rows(
                kept =
                    listOf(
                        KeptVideoEntity(videoId(1), MONDAY),
                        KeptVideoEntity(videoId(2), WEDNESDAY),
                        KeptVideoEntity(videoId(3), TUESDAY),
                    ),
            ),
        )

        assertEquals(
            listOf(
                KeptVideoEntity(videoId(1), MONDAY),
                KeptVideoEntity(videoId(2), MONDAY),
                KeptVideoEntity(videoId(3), TUESDAY),
            ),
            userData.snapshot().kept,
        )
    }

    @Test
    fun theListGainsTheFilesVideos() = runTest {
        downloads.request(waiting(videoId(1)))
        downloads.remove(videoId(1))

        userData.merge(rows(hadDownload = listOf(videoId(1), videoId(2))))

        assertEquals(listOf(videoId(1), videoId(2)), userData.snapshot().hadDownload)
    }

    @Test
    fun aSecondMergeChangesNothing() = runTest {
        channels.subscribe(channel(id = CHANNEL_B, subscribedAt = TUESDAY))
        watch.savePosition(videoId(5), 10, TUESDAY)
        val file =
            rows(
                subscriptions = listOf(SubscriptionRow(CHANNEL_A, "A", MONDAY)),
                watchStates = listOf(state(1, 100, null, MONDAY), state(5, 0, MONDAY, MONDAY)),
                kept = listOf(KeptVideoEntity(videoId(1), MONDAY)),
                hadDownload = listOf(videoId(3)),
            )
        userData.merge(file)
        val once = userData.snapshot()

        userData.merge(file)

        assertEquals(once, userData.snapshot())
    }

    @Test
    fun aMergeThatFailsPartWayAddsNoRow() = runTest {
        // A trigger makes the last kind of row, the list's, fail, after every other kind was
        // written in the same transaction.
        database.useWriterConnection { connection ->
            connection.usePrepared(
                "CREATE TRIGGER fail_history BEFORE INSERT ON download_history " +
                    "BEGIN SELECT RAISE(ABORT, 'test'); END",
            ) {
                it.step()
            }
        }

        assertFails {
            userData.merge(
                rows(
                    subscriptions = listOf(SubscriptionRow(CHANNEL_A, "A", MONDAY)),
                    watchStates = listOf(state(1, 100, null, MONDAY)),
                    kept = listOf(KeptVideoEntity(videoId(1), MONDAY)),
                    hadDownload = listOf(videoId(3)),
                ),
            )
        }

        assertEquals(
            UserDataRows(emptyList(), emptyList(), emptyList(), emptyList()),
            userData.snapshot(),
        )
    }

    // Cleanup after an import

    @Test
    fun anImportedMarkAfterTheDownloadsRequestCountsForCleanup() = runTest {
        downloadedAt(videoId(1), MONDAY)

        userData.merge(rows(watchStates = listOf(state(1, 0, TUESDAY, TUESDAY))))

        assertEquals(listOf(videoId(1)), cleanup.watchedFinishedIds().first())
    }

    @Test
    fun anImportedMarkOlderThanTheDownloadLeavesTheDownload() = runTest {
        // Watched on the old phone on Monday, downloaded on this one on Tuesday, then imported.
        downloadedAt(videoId(1), TUESDAY)

        userData.merge(rows(watchStates = listOf(state(1, 0, MONDAY, MONDAY))))

        assertEquals(emptyList(), cleanup.watchedFinishedIds().first())
    }

    /** A finished download of [id], asked for at [at]. */
    private suspend fun downloadedAt(id: String, at: Instant) {
        downloads.request(waiting(id, at))
        database.useWriterConnection { connection ->
            connection.usePrepared("UPDATE downloads SET state = 'DOWNLOADED' WHERE video_id = ?") {
                it.bindText(1, id)
                it.step()
            }
        }
    }

    private fun rows(
        subscriptions: List<SubscriptionRow> = emptyList(),
        watchStates: List<WatchStateEntity> = emptyList(),
        kept: List<KeptVideoEntity> = emptyList(),
        hadDownload: List<String> = emptyList(),
    ) = UserDataRows(subscriptions, watchStates, kept, hadDownload)
}
