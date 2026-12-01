package io.github.dewfallapp.core.data.subscriptions

import io.github.dewfallapp.core.database.ChannelDao
import io.github.dewfallapp.core.database.ChannelEntity
import io.github.dewfallapp.core.database.ChannelOverviewRow
import io.github.dewfallapp.core.logging.LogLevel
import io.github.dewfallapp.core.logging.LogWriter
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.ChannelId
import io.github.dewfallapp.core.model.Thumbnail
import java.io.File
import java.io.IOException
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

private const val ID = "UCaaaaaaaaaaaaaaaaaaaaaa"
private const val OLD_LINK = "https://yt3.ggpht.com/made-up-old=s160"
private const val NEW_LINK = "https://yt3.ggpht.com/made-up-new=s160"
private val AVATARS = listOf(Thumbnail(NEW_LINK, 160, 160))
private val SUBSCRIBED_AT = Instant.parse("2026-12-01T09:00:00Z")

private fun row(
    avatars: List<Thumbnail> = AVATARS,
    pictureFile: String? = null,
    pictureLink: String? = null,
) = ChannelEntity(ID, "Kettle and Crumb", "", avatars, SUBSCRIBED_AT, pictureFile, pictureLink)

/** Keeps the rows in memory. Only the reads and writes of the pictures are used. */
private class PictureDao(var row: ChannelEntity?, private val fails: Boolean = false) : ChannelDao {
    override suspend fun channel(id: String): ChannelEntity? = row?.takeIf { it.id == id }

    override suspend fun setPicture(id: String, file: String, link: String): Int {
        val current = row?.takeIf { it.id == id } ?: return 0
        row = current.copy(pictureFile = file, pictureLink = link)
        return 1
    }

    override suspend fun pictureFiles(): List<String> {
        if (fails) throw IOException("unreadable")
        return listOfNotNull(row?.pictureFile)
    }

    override fun subscribedChannels(): Flow<List<ChannelEntity>> = emptyFlow()

    override fun channelOverviews(): Flow<List<ChannelOverviewRow>> = emptyFlow()

    override fun subscribedChannel(id: String): Flow<ChannelEntity?> = emptyFlow()

    override suspend fun subscribe(channel: ChannelEntity) = error("Not used")

    override suspend fun subscribeAll(channels: List<ChannelEntity>): List<Long> = error("Not used")

    override suspend fun unsubscribe(id: String) = error("Not used")

    override suspend fun moveVideos(fromId: String, toId: String) = error("Not used")
}

/**
 * Writes [IMAGE] for each save, or answers [answer], and records the links asked for. It can hold
 * each save until [gate] completes, and run [during] while it holds.
 */
private class FakeSaver(
    private val answer: PictureSave = PictureSave.SAVED,
    private val gate: CompletableDeferred<Unit>? = null,
) : ChannelPictureSaver {
    val asked = mutableListOf<String>()
    var during: () -> Unit = {}

    override fun linkToSave(avatars: List<Thumbnail>): String? = avatars.firstOrNull()?.url

    override suspend fun save(link: String, part: File, target: File): PictureSave {
        asked += link
        part.parentFile?.mkdirs()
        part.writeBytes(IMAGE)
        during()
        gate?.await()
        if (answer != PictureSave.SAVED) {
            part.delete()
            return answer
        }
        part.renameTo(target)
        return PictureSave.SAVED
    }
}

private val IMAGE = byteArrayOf(1, 2, 3)

@OptIn(ExperimentalCoroutinesApi::class)
class ChannelPicturesTest {
    private val files = ChannelPictureFiles(Files.createTempDirectory("pictures").toFile())
    private val lines = mutableListOf<String>()
    private val logger = Logger(LogWriter { _, _, text -> lines += text }, LogLevel.DEBUG)

    private fun TestScope.pictures(dao: PictureDao, saver: FakeSaver) =
        RoomChannelPictures(dao, files, saver, StandardTestDispatcher(testScheduler), logger)

    private fun savedFile(dao: PictureDao): File = files.file(checkNotNull(dao.row?.pictureFile))

    @Test
    fun `a first save writes the picture and records its name and link`() = runTest {
        val dao = PictureDao(row())
        val saver = FakeSaver()

        assertEquals(PictureKeep.SAVED, pictures(dao, saver).keep(ChannelId(ID)))

        assertEquals(listOf(NEW_LINK), saver.asked)
        assertEquals(NEW_LINK, dao.row?.pictureLink)
        assertTrue(files.isPicture(savedFile(dao)))
        assertTrue(IMAGE.contentEquals(savedFile(dao).readBytes()))
        assertEquals(listOf(dao.row?.pictureFile), files.names())
    }

    @Test
    fun `the same link with its file asks for nothing`() = runTest {
        val name = files.newName()
        files.root.mkdirs()
        files.file(name).writeBytes(IMAGE)
        val dao = PictureDao(row(pictureFile = name, pictureLink = NEW_LINK))
        val saver = FakeSaver()

        assertEquals(PictureKeep.UNCHANGED, pictures(dao, saver).keep(ChannelId(ID)))

        assertEquals(emptyList(), saver.asked)
        assertEquals(name, dao.row?.pictureFile)
    }

    @Test
    fun `the same link with its file missing saves it again`() = runTest {
        val name = files.newName()
        val dao = PictureDao(row(pictureFile = name, pictureLink = NEW_LINK))
        val saver = FakeSaver()

        assertEquals(PictureKeep.SAVED, pictures(dao, saver).keep(ChannelId(ID)))

        assertEquals(listOf(NEW_LINK), saver.asked)
        assertNotEquals(name, dao.row?.pictureFile)
        assertTrue(savedFile(dao).isFile)
    }

    @Test
    fun `a new link saves a new file and deletes the old one`() = runTest {
        val old = files.newName()
        files.root.mkdirs()
        files.file(old).writeBytes(IMAGE)
        val dao = PictureDao(row(pictureFile = old, pictureLink = OLD_LINK))

        assertEquals(PictureKeep.SAVED, pictures(dao, FakeSaver()).keep(ChannelId(ID)))

        assertNotEquals(old, dao.row?.pictureFile)
        assertFalse(files.file(old).exists())
        assertEquals(listOf(dao.row?.pictureFile), files.names())
    }

    @Test
    fun `a channel with no picture link, or not subscribed, asks for nothing`() = runTest {
        val saver = FakeSaver()

        assertEquals(
            PictureKeep.UNCHANGED,
            pictures(PictureDao(row(avatars = emptyList())), saver).keep(ChannelId(ID)),
        )
        assertEquals(PictureKeep.UNCHANGED, pictures(PictureDao(null), saver).keep(ChannelId(ID)))

        assertEquals(emptyList(), saver.asked)
    }

    @Test
    fun `a failed save keeps the row and the old file`() = runTest {
        val old = files.newName()
        files.root.mkdirs()
        files.file(old).writeBytes(IMAGE)
        for ((answer, kept) in
            listOf(
                PictureSave.REFUSED to PictureKeep.REFUSED,
                PictureSave.UNREACHABLE to PictureKeep.UNREACHABLE,
            )) {
            val dao = PictureDao(row(pictureFile = old, pictureLink = OLD_LINK))

            assertEquals(kept, pictures(dao, FakeSaver(answer)).keep(ChannelId(ID)))

            assertEquals(old, dao.row?.pictureFile)
            assertEquals(OLD_LINK, dao.row?.pictureLink)
            assertEquals(listOf(old), files.names())
        }
    }

    @Test
    fun `an unsubscribe during the save deletes the new file`() = runTest {
        val dao = PictureDao(row())
        val saver = FakeSaver()
        saver.during = { dao.row = null }

        assertEquals(PictureKeep.UNCHANGED, pictures(dao, saver).keep(ChannelId(ID)))

        assertEquals(emptyList(), files.names())
    }

    @Test
    fun `a cleanup deletes unnamed files and parts, and keeps named ones`() = runTest {
        val named = files.newName()
        val stray = files.newName()
        files.root.mkdirs()
        files.file(named).writeBytes(IMAGE)
        files.file(stray).writeBytes(IMAGE)
        files.part(files.newName()).writeBytes(IMAGE)
        val dao = PictureDao(row(pictureFile = named, pictureLink = NEW_LINK))

        pictures(dao, FakeSaver()).cleanUp()

        assertEquals(listOf(named), files.names())
        assertEquals(listOf("Channel pictures deleted files=2"), lines)
    }

    @Test
    fun `a cleanup waits for a save in progress, so it keeps the new picture`() = runTest {
        val gate = CompletableDeferred<Unit>()
        val dao = PictureDao(row())
        val pictures = pictures(dao, FakeSaver(gate = gate))
        val keep = launch { pictures.keep(ChannelId(ID)) }
        runCurrent()
        val cleanUp = launch { pictures.cleanUp() }
        runCurrent()

        // The save holds its part, which the waiting cleanup hasn't deleted.
        assertEquals(1, files.names().size)
        assertTrue(files.names().single().endsWith(".part"))

        gate.complete(Unit)
        keep.join()
        cleanUp.join()

        assertEquals(listOf(dao.row?.pictureFile), files.names())
    }

    @Test
    fun `a cleanup whose read fails deletes nothing and logs it`() = runTest {
        val stray = files.newName()
        files.root.mkdirs()
        files.file(stray).writeBytes(IMAGE)

        pictures(PictureDao(row(), fails = true), FakeSaver()).cleanUp()

        assertEquals(listOf(stray), files.names())
        assertEquals(1, lines.size)
        assertTrue(lines.single().startsWith("Channel pictures not cleaned"), lines.single())
    }

    @Test
    fun `nothing logged holds a link, a name or a channel`() = runTest {
        val dao = PictureDao(row())
        val pictures = pictures(dao, FakeSaver())
        pictures.keep(ChannelId(ID))
        files.file(files.newName()).writeBytes(IMAGE)
        pictures.cleanUp()

        assertNull(lines.firstOrNull { "yt3" in it || ID in it || files.root.path in it })
        assertFalse(lines.any { line -> files.names().any { it in line } })
    }
}
