package io.github.dewfallapp.core.database

import androidx.room3.useWriterConnection
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.dewfallapp.core.model.VideoKind
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith

/** The subscriptions spec's requirements about subscribing and unsubscribing. */
@RunWith(AndroidJUnit4::class)
class ChannelDaoTest {
    private val database = inMemoryDatabase()
    private val channels = database.channelDao()

    @AfterTest fun closeDatabase() = database.close()

    @Test
    fun subscribingKeepsTheChannelAndItsDetails() = runTest {
        channels.subscribe(channel())

        assertEquals(listOf(channel()), channels.subscribedChannels().first())
        assertEquals(channel(), channels.subscribedChannel(CHANNEL_A).first())
    }

    @Test
    fun aChannelNeverSubscribedToIsNotThere() = runTest {
        channels.subscribe(channel(id = CHANNEL_A))

        assertNull(channels.subscribedChannel(CHANNEL_B).first())
        assertEquals(listOf(CHANNEL_A), channels.subscribedChannels().first().map { it.id })
    }

    @Test
    fun subscribingAgainKeepsTheFirstTimeAndDetails() = runTest {
        channels.subscribe(channel(subscribedAt = MONDAY))
        channels.subscribe(channel(name = "Another name", subscribedAt = TUESDAY))

        assertEquals(listOf(channel(subscribedAt = MONDAY)), channels.subscribedChannels().first())
    }

    @Test
    fun unsubscribingRemovesTheChannel() = runTest {
        channels.subscribe(channel())

        channels.unsubscribe(CHANNEL_A)

        assertNull(channels.subscribedChannel(CHANNEL_A).first())
        assertEquals(emptyList(), channels.subscribedChannels().first())
    }

    @Test
    fun unsubscribingFromAChannelNotSubscribedChangesNothing() = runTest {
        channels.subscribe(channel(id = CHANNEL_A))

        channels.unsubscribe(CHANNEL_B)

        assertEquals(listOf(channel(id = CHANNEL_A)), channels.subscribedChannels().first())
    }

    @Test
    fun watchedVideosStayAfterUnsubscribing() = runTest {
        val halfWatched = videoId(1)
        val watched = videoId(2)
        channels.subscribe(channel())
        database
            .videoDao()
            .saveChannelUploads(details(), listed(MONDAY, video(halfWatched), video(watched)))
        database.watchStateDao().savePosition(halfWatched, 300_000, TUESDAY)
        database.watchStateDao().markWatched(watched, TUESDAY)

        channels.unsubscribe(CHANNEL_A)

        assertNotNull(database.videoDao().video(halfWatched))
        assertNotNull(database.videoDao().video(watched))
        assertEquals(300_000, database.watchStateDao().watchState(halfWatched).first()?.positionMs)
        assertEquals(TUESDAY, database.watchStateDao().watchState(watched).first()?.watchedAt)
    }

    @Test
    fun subscribingAgainLaterTakesTheNewTime() = runTest {
        channels.subscribe(channel(subscribedAt = MONDAY))
        channels.unsubscribe(CHANNEL_A)

        channels.subscribe(channel(subscribedAt = WEDNESDAY))

        assertEquals(WEDNESDAY, channels.subscribedChannel(CHANNEL_A).first()?.subscribedAt)
    }

    @Test
    fun subscribingToManyGivesMinusOneForThoseAlreadySubscribed() = runTest {
        channels.subscribe(channel(id = CHANNEL_B, name = "Old name", subscribedAt = MONDAY))

        val ids =
            channels.subscribeAll(
                listOf(
                    channel(id = CHANNEL_A, subscribedAt = TUESDAY),
                    channel(id = CHANNEL_B, name = "New name", subscribedAt = TUESDAY),
                ),
            )

        assertEquals(1, ids.count { it != -1L })
        assertEquals(-1L, ids[1])
        val b = channels.subscribedChannel(CHANNEL_B).first()
        assertEquals("Old name", b?.name)
        assertEquals(MONDAY, b?.subscribedAt)
        assertEquals(TUESDAY, channels.subscribedChannel(CHANNEL_A).first()?.subscribedAt)
    }

    @Test
    fun subscribingToMoreThan999ChannelsAtOnceWorks() = runTest {
        val many = (1..1200).map { channel(id = "UCmany" + it.toString().padStart(18, '0')) }

        val ids = channels.subscribeAll(many)

        assertEquals(1200, ids.count { it != -1L })
        assertEquals(1200, channels.subscribedChannels().first().size)
    }

    @Test
    fun subscribingToManyThatFailsPartWayKeepsNone() = runTest {
        channels.subscribe(channel(id = CHANNEL_B, subscribedAt = MONDAY))
        val refused = "UCrefused" + "0".repeat(15)
        // A trigger refuses the second row, after the first was written in the same transaction.
        database.useWriterConnection { connection ->
            connection.usePrepared(
                "CREATE TRIGGER refuse_channel BEFORE INSERT ON channels " +
                    "WHEN NEW.id = '$refused' BEGIN SELECT RAISE(ABORT, 'test'); END",
            ) {
                it.step()
            }
        }

        assertFails { channels.subscribeAll(listOf(channel(), channel(id = refused))) }

        assertEquals(
            listOf(channel(id = CHANNEL_B, subscribedAt = MONDAY)),
            channels.subscribedChannels().first(),
        )
    }

    @Test
    fun subscribingToNoChannelsChangesNothing() = runTest {
        channels.subscribe(channel())

        assertEquals(emptyList(), channels.subscribeAll(emptyList()))
        assertEquals(listOf(channel()), channels.subscribedChannels().first())
    }

    @Test
    fun channelsComeByNameIgnoringCase() = runTest {
        // By code point, "T" comes before "l", so only a case-insensitive order gives this one.
        channels.subscribe(channel(id = CHANNEL_A, name = "Tidewater Woodshop"))
        channels.subscribe(channel(id = CHANNEL_B, name = "larkspur Lectures"))

        assertEquals(
            listOf("larkspur Lectures", "Tidewater Woodshop"),
            channels.subscribedChannels().first().map { it.name },
        )
    }

    @Test
    fun aMoveKeepsTheTimeOfSubscribingUnderTheNewId() = runTest {
        channels.subscribe(channel(id = CHANNEL_A, name = "Old name", subscribedAt = MONDAY))

        channels.moveSubscription(
            CHANNEL_A,
            channel(id = CHANNEL_B, name = "New name", subscribedAt = WEDNESDAY),
        )

        assertNull(channels.subscribedChannel(CHANNEL_A).first())
        assertEquals(
            listOf(channel(id = CHANNEL_B, name = "New name", subscribedAt = MONDAY)),
            channels.subscribedChannels().first(),
        )
    }

    @Test
    fun aMoveOntoAnExistingSubscriptionKeepsItsOwnRow() = runTest {
        channels.subscribe(channel(id = CHANNEL_A, name = "Old name", subscribedAt = MONDAY))
        channels.subscribe(channel(id = CHANNEL_B, name = "Kept name", subscribedAt = TUESDAY))

        channels.moveSubscription(
            CHANNEL_A,
            channel(id = CHANNEL_B, name = "New name", subscribedAt = WEDNESDAY),
        )

        assertEquals(
            listOf(channel(id = CHANNEL_B, name = "Kept name", subscribedAt = TUESDAY)),
            channels.subscribedChannels().first(),
        )
    }

    @Test
    fun aMoveFromAChannelNotSubscribedChangesNothing() = runTest {
        channels.moveSubscription(CHANNEL_A, channel(id = CHANNEL_B, subscribedAt = WEDNESDAY))

        assertEquals(emptyList(), channels.subscribedChannels().first())
    }

    @Test
    fun aMoveTakesTheOldIdsVideosAlongAndKeepsTheirWatchState() = runTest {
        val started = videoId(1)
        channels.subscribe(channel(id = CHANNEL_A, subscribedAt = MONDAY))
        database
            .videoDao()
            .saveChannelUploads(details(id = CHANNEL_A), listed(TUESDAY, video(started)))
        database.watchStateDao().savePosition(started, 300_000, TUESDAY)

        channels.moveSubscription(CHANNEL_A, channel(id = CHANNEL_B, subscribedAt = WEDNESDAY))

        assertEquals(CHANNEL_B, database.videoDao().video(started)?.channelId)
        assertEquals(300_000, database.watchStateDao().watchState(started).first()?.positionMs)
        assertEquals(
            listOf(started),
            database.videoDao().inboxVideos(VideoKind.VIDEO).first().map { it.id },
        )
    }

    @Test
    fun aMoveFromAChannelNotSubscribedLeavesItsVideos() = runTest {
        val kept = videoId(1)
        database
            .videoDao()
            .saveChannelUploads(details(id = CHANNEL_A), listed(TUESDAY, video(kept)))

        channels.moveSubscription(CHANNEL_A, channel(id = CHANNEL_B, subscribedAt = WEDNESDAY))

        assertEquals(CHANNEL_A, database.videoDao().video(kept)?.channelId)
    }

    @Test
    fun aNewSubscriptionHasNoSavedPicture() = runTest {
        channels.subscribe(channel())

        val row = channels.channel(CHANNEL_A)
        assertNull(row?.pictureFile)
        assertNull(row?.pictureLink)
        assertEquals(emptyList(), channels.pictureFiles())
    }

    @Test
    fun setPictureRecordsTheFileAndLinkAndKeepsTheRest() = runTest {
        channels.subscribe(channel())

        assertEquals(1, channels.setPicture(CHANNEL_A, PICTURE_FILE, PICTURE_LINK))

        assertEquals(
            channel().copy(pictureFile = PICTURE_FILE, pictureLink = PICTURE_LINK),
            channels.channel(CHANNEL_A),
        )
        assertEquals(listOf(PICTURE_FILE), channels.pictureFiles())
    }

    @Test
    fun setPictureChangesNothingForAChannelNotSubscribed() = runTest {
        channels.subscribe(channel(id = CHANNEL_A))

        assertEquals(0, channels.setPicture(CHANNEL_B, PICTURE_FILE, PICTURE_LINK))

        assertNull(channels.channel(CHANNEL_B))
        assertEquals(emptyList(), channels.pictureFiles())
    }

    @Test
    fun savingUploadsKeepsTheSavedPicture() = runTest {
        channels.subscribe(channel())
        channels.setPicture(CHANNEL_A, PICTURE_FILE, PICTURE_LINK)

        database
            .videoDao()
            .saveChannelUploads(details(name = "New name"), listed(TUESDAY, video(videoId(1))))

        val row = channels.channel(CHANNEL_A)
        assertEquals("New name", row?.name)
        assertEquals(PICTURE_FILE, row?.pictureFile)
        assertEquals(PICTURE_LINK, row?.pictureLink)
    }

    @Test
    fun unsubscribingDropsTheSavedPictureFromTheNames() = runTest {
        channels.subscribe(channel(id = CHANNEL_A))
        channels.subscribe(channel(id = CHANNEL_B))
        channels.setPicture(CHANNEL_A, PICTURE_FILE, PICTURE_LINK)
        channels.setPicture(CHANNEL_B, OTHER_PICTURE_FILE, PICTURE_LINK)

        channels.unsubscribe(CHANNEL_A)

        assertEquals(listOf(OTHER_PICTURE_FILE), channels.pictureFiles())
    }

    @Test
    fun aMovedSubscriptionStartsWithNoSavedPicture() = runTest {
        channels.subscribe(channel(id = CHANNEL_A))
        channels.setPicture(CHANNEL_A, PICTURE_FILE, PICTURE_LINK)

        channels.moveSubscription(CHANNEL_A, channel(id = CHANNEL_B, subscribedAt = WEDNESDAY))

        assertNull(channels.channel(CHANNEL_B)?.pictureFile)
        assertEquals(emptyList(), channels.pictureFiles())
    }
}

private const val PICTURE_FILE = "0b4f5c1e-7d2a-4f6b-9c3d-2e1f0a9b8c7d"
private const val OTHER_PICTURE_FILE = "1c5a6d2f-8e3b-4a7c-8d4e-3f2a1b0c9d8e"
private const val PICTURE_LINK = "https://yt3.example.invalid/a=s160"
