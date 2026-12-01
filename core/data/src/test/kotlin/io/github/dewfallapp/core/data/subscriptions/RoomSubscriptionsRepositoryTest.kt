package io.github.dewfallapp.core.data.subscriptions

import io.github.dewfallapp.core.data.database.FixedClock
import io.github.dewfallapp.core.database.ChannelDao
import io.github.dewfallapp.core.database.ChannelEntity
import io.github.dewfallapp.core.database.ChannelOverviewRow
import io.github.dewfallapp.core.model.Channel
import io.github.dewfallapp.core.model.ChannelId
import io.github.dewfallapp.core.model.ChannelOverview
import io.github.dewfallapp.core.model.PublishedTime
import io.github.dewfallapp.core.model.SubscribedChannel
import io.github.dewfallapp.core.model.Thumbnail
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private val NOW = Instant.parse("2026-11-22T12:00:00Z")
private val CHANNEL =
    Channel(
        id = ChannelId("UCaaaaaaaaaaaaaaaaaaaaaa"),
        name = "Kettle and Crumb",
        avatars = listOf(Thumbnail("https://yt3.example.invalid/a", 88, 88)),
        description = "Bread.",
    )
private val ROW =
    ChannelEntity(
        id = "UCaaaaaaaaaaaaaaaaaaaaaa",
        name = "Kettle and Crumb",
        description = "Bread.",
        avatars = listOf(Thumbnail("https://yt3.example.invalid/a", 88, 88)),
        subscribedAt = NOW,
    )

/** Records what it was asked, and returns the rows each test gives it. */
private class FakeChannelDao(
    private val all: Flow<List<ChannelEntity>> = flowOf(emptyList()),
    private val one: Flow<ChannelEntity?> = flowOf(null),
    private val overviews: Flow<List<ChannelOverviewRow>> = flowOf(emptyList()),
    private val gate: CompletableDeferred<Unit>? = null,
) : ChannelDao {
    val subscribed = mutableListOf<ChannelEntity>()
    val batches = mutableListOf<List<ChannelEntity>>()

    /** The IDs already subscribed, which subscribeAll gives -1 for. */
    val existing = mutableSetOf<String>()
    val unsubscribed = mutableListOf<String>()
    val askedFor = mutableListOf<String>()
    val moved = mutableListOf<Pair<String, ChannelEntity>>()

    override fun subscribedChannels(): Flow<List<ChannelEntity>> = all

    override fun channelOverviews(): Flow<List<ChannelOverviewRow>> = overviews

    override fun subscribedChannel(id: String): Flow<ChannelEntity?> {
        askedFor += id
        return one
    }

    override suspend fun subscribe(channel: ChannelEntity) {
        gate?.await()
        subscribed += channel
    }

    override suspend fun subscribeAll(channels: List<ChannelEntity>): List<Long> {
        gate?.await()
        batches += channels
        return channels.mapIndexed { place, row -> if (row.id in existing) -1L else place + 1L }
    }

    override suspend fun unsubscribe(id: String) {
        gate?.await()
        unsubscribed += id
    }

    override suspend fun channel(id: String): ChannelEntity? = error("Not used")

    override suspend fun setPicture(id: String, file: String, link: String): Int = error("Not used")

    override suspend fun pictureFiles(): List<String> = error("Not used")

    override suspend fun moveVideos(fromId: String, toId: String) = error("Not used")

    override suspend fun moveSubscription(fromId: String, to: ChannelEntity) {
        gate?.await()
        moved += fromId to to
    }
}

/** Where the saved pictures live in these tests. Only paths are made, never files. */
private val PICTURE_FILES = ChannelPictureFiles(File("/data/pictures"))
private const val PICTURE = "0b4f5c1e-7d2a-4f6b-9c3d-2e1f0a9b8c7d"

/** Counts the cleanups, and records what the DAO had unsubscribed and moved at each. */
private class CleanUpPictures(private val dao: FakeChannelDao) : ChannelPictures {
    val cleanUps = mutableListOf<Pair<List<String>, List<String>>>()

    override suspend fun keep(channelId: ChannelId): PictureKeep = error("Not used")

    override suspend fun cleanUp() {
        cleanUps += dao.unsubscribed.toList() to dao.moved.map { it.first }
    }
}

private fun TestScope.repository(
    dao: FakeChannelDao,
    pictures: ChannelPictures = CleanUpPictures(dao),
) = RoomSubscriptionsRepository(dao, FixedClock(NOW), backgroundScope, PICTURE_FILES, pictures)

// runCurrent is still marked experimental.
@OptIn(ExperimentalCoroutinesApi::class)
class RoomSubscriptionsRepositoryTest {
    @Test
    fun `subscribing saves the channel with the clock's time`() = runTest {
        val dao = FakeChannelDao()
        val repository = repository(dao)

        repository.subscribe(CHANNEL)

        assertEquals(listOf(ROW), dao.subscribed)
    }

    @Test
    fun `subscribing to many saves them in one batch with one time, and counts the new ones`() =
        runTest {
            val dao = FakeChannelDao()
            dao.existing += "UCbbbbbbbbbbbbbbbbbbbbbb"
            val repository = repository(dao)
            val second =
                Channel(ChannelId("UCbbbbbbbbbbbbbbbbbbbbbb"), "Orbit Hour", emptyList(), "")
            val third = Channel(ChannelId("UCcccccccccccccccccccccc"), "Tidewater", emptyList(), "")

            val added = repository.subscribeAll(listOf(CHANNEL, second, third))

            assertEquals(2, added)
            assertEquals(1, dao.batches.size)
            assertEquals(
                listOf(
                    "UCaaaaaaaaaaaaaaaaaaaaaa",
                    "UCbbbbbbbbbbbbbbbbbbbbbb",
                    "UCcccccccccccccccccccccc",
                ),
                dao.batches.single().map { it.id },
            )
            assertEquals(setOf(NOW), dao.batches.single().map { it.subscribedAt }.toSet())
            assertEquals(ROW, dao.batches.single().first())
        }

    @Test
    fun `subscribing to no channels touches nothing`() = runTest {
        val dao = FakeChannelDao()
        val repository = repository(dao)

        assertEquals(0, repository.subscribeAll(emptyList()))
        assertEquals(emptyList(), dao.batches)
    }

    @Test
    fun `a batch subscribe finishes when the caller is cancelled`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val dao = FakeChannelDao(gate = gate)
        val repository = repository(dao)
        val caller = launch { repository.subscribeAll(listOf(CHANNEL)) }
        runCurrent()

        caller.cancel()
        gate.complete(Unit)
        runCurrent()

        assertEquals(listOf(listOf(ROW)), dao.batches)
    }

    @Test
    fun `unsubscribing passes the ID`() = runTest {
        val dao = FakeChannelDao()
        val repository = repository(dao)

        repository.unsubscribe(CHANNEL.id)

        assertEquals(listOf("UCaaaaaaaaaaaaaaaaaaaaaa"), dao.unsubscribed)
    }

    @Test
    fun `moving passes both IDs and the new channel's details`() = runTest {
        val dao = FakeChannelDao()
        val repository = repository(dao)
        val moved = CHANNEL.copy(id = ChannelId("UCbbbbbbbbbbbbbbbbbbbbbb"), name = "Kettle")

        repository.moveSubscription(from = CHANNEL.id, to = moved)

        assertEquals(
            listOf(
                "UCaaaaaaaaaaaaaaaaaaaaaa" to
                    ROW.copy(id = "UCbbbbbbbbbbbbbbbbbbbbbb", name = "Kettle"),
            ),
            dao.moved,
        )
    }

    @Test
    fun `rows come back as subscribed channels, without repeats`() = runTest {
        val dao = FakeChannelDao(all = flowOf(listOf(ROW), listOf(ROW), emptyList()))
        val repository = repository(dao)

        assertEquals(
            listOf(listOf(SubscribedChannel(CHANNEL, NOW)), emptyList()),
            repository.subscribedChannels().toList(),
        )
    }

    @Test
    fun `overview rows come back with their last upload, sorted, without repeats`() = runTest {
        val tea = ROW.copy(id = "UCbbbbbbbbbbbbbbbbbbbbbb", name = "afternoon Tea")
        val rows =
            listOf(
                ChannelOverviewRow(ROW, lastPublishedAt = NOW, lastPublishedApproximate = true),
                ChannelOverviewRow(tea, lastPublishedAt = null, lastPublishedApproximate = null),
            )
        val dao = FakeChannelDao(overviews = flowOf(rows, rows.reversed(), emptyList()))
        val repository = repository(dao)

        val teaChannel =
            CHANNEL.copy(id = ChannelId("UCbbbbbbbbbbbbbbbbbbbbbb"), name = "afternoon Tea")
        assertEquals(
            listOf(
                listOf(
                    ChannelOverview(SubscribedChannel(teaChannel, NOW), lastUpload = null),
                    ChannelOverview(
                        SubscribedChannel(CHANNEL, NOW),
                        lastUpload = PublishedTime(NOW, isApproximate = true),
                    ),
                ),
                emptyList(),
            ),
            repository.channelOverviews().toList(),
        )
    }

    @Test
    fun `an exact last upload stays exact`() = runTest {
        val row = ChannelOverviewRow(ROW, lastPublishedAt = NOW, lastPublishedApproximate = false)
        val dao = FakeChannelDao(overviews = flowOf(listOf(row)))
        val repository = repository(dao)

        assertEquals(
            PublishedTime(NOW, isApproximate = false),
            repository.channelOverviews().toList().single().single().lastUpload,
        )
    }

    @Test
    fun `one channel and whether it is subscribed`() = runTest {
        val dao = FakeChannelDao(one = flowOf(null, ROW, ROW.copy(name = "Renamed"), null))
        val repository = repository(dao)

        assertEquals(
            listOf(
                null,
                SubscribedChannel(CHANNEL, NOW),
                SubscribedChannel(CHANNEL.copy(name = "Renamed"), NOW),
                null,
            ),
            repository.subscribedChannel(CHANNEL.id).toList(),
        )
        assertEquals(listOf(false, true, false), repository.isSubscribed(CHANNEL.id).toList())
        assertEquals(List(2) { "UCaaaaaaaaaaaaaaaaaaaaaa" }, dao.askedFor)
    }

    @Test
    fun `a subscribe finishes when the caller is cancelled`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val dao = FakeChannelDao(gate = gate)
        val repository = repository(dao)
        val caller = launch { repository.subscribe(CHANNEL) }
        runCurrent()

        caller.cancel()
        gate.complete(Unit)
        runCurrent()

        assertEquals(listOf(ROW), dao.subscribed)
    }

    @Test
    fun `an unsubscribe finishes when the caller is cancelled`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val dao = FakeChannelDao(gate = gate)
        val repository = repository(dao)
        val caller = launch { repository.unsubscribe(CHANNEL.id) }
        runCurrent()

        caller.cancel()
        gate.complete(Unit)
        runCurrent()

        assertEquals(listOf("UCaaaaaaaaaaaaaaaaaaaaaa"), dao.unsubscribed)
    }

    @Test
    fun `a move finishes when the caller is cancelled`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val dao = FakeChannelDao(gate = gate)
        val repository = repository(dao)
        val moved = CHANNEL.copy(id = ChannelId("UCbbbbbbbbbbbbbbbbbbbbbb"))
        val caller = launch { repository.moveSubscription(from = CHANNEL.id, to = moved) }
        runCurrent()

        caller.cancel()
        gate.complete(Unit)
        runCurrent()

        assertEquals(listOf("UCaaaaaaaaaaaaaaaaaaaaaa"), dao.moved.map { it.first })
    }

    @Test
    fun `unsubscribing cleans up the pictures after the row goes`() = runTest {
        val dao = FakeChannelDao()
        val pictures = CleanUpPictures(dao)

        repository(dao, pictures).unsubscribe(CHANNEL.id)

        assertEquals(listOf(listOf("UCaaaaaaaaaaaaaaaaaaaaaa") to emptyList()), pictures.cleanUps)
    }

    @Test
    fun `moving cleans up the pictures after the move`() = runTest {
        val dao = FakeChannelDao()
        val pictures = CleanUpPictures(dao)
        val moved = CHANNEL.copy(id = ChannelId("UCbbbbbbbbbbbbbbbbbbbbbb"))

        repository(dao, pictures).moveSubscription(from = CHANNEL.id, to = moved)

        assertEquals(
            listOf(emptyList<String>() to listOf("UCaaaaaaaaaaaaaaaaaaaaaa")),
            pictures.cleanUps,
        )
    }

    @Test
    fun `a cancelled unsubscribe still cleans up the pictures`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val dao = FakeChannelDao(gate = gate)
        val pictures = CleanUpPictures(dao)
        val caller = launch { repository(dao, pictures).unsubscribe(CHANNEL.id) }
        runCurrent()

        caller.cancel()
        gate.complete(Unit)
        runCurrent()

        assertEquals(1, pictures.cleanUps.size)
    }

    @Test
    fun `a row's saved picture comes back as its absolute path, and none as null`() = runTest {
        val withPicture =
            ROW.copy(pictureFile = PICTURE, pictureLink = "https://yt3.example.invalid/b")
        val other = ROW.copy(id = "UCbbbbbbbbbbbbbbbbbbbbbb", name = "Orbit Hour")
        val overview = ChannelOverviewRow(withPicture, null, null)
        val dao =
            FakeChannelDao(
                all = flowOf(listOf(withPicture, other)),
                one = flowOf(withPicture),
                overviews = flowOf(listOf(overview)),
            )
        val repository = repository(dao)
        val path = File("/data/pictures", PICTURE).absolutePath

        assertEquals(
            listOf(path, null),
            repository.subscribedChannels().toList().single().map { it.savedPicture },
        )
        assertEquals(path, repository.subscribedChannel(CHANNEL.id).toList().single()?.savedPicture)
        assertEquals(
            path,
            repository.channelOverviews().toList().single().single().subscription.savedPicture,
        )
    }
}
