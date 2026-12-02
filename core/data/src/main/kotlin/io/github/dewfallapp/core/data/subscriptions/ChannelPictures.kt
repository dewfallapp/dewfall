package io.github.dewfallapp.core.data.subscriptions

import io.github.dewfallapp.core.database.ChannelDao
import io.github.dewfallapp.core.logging.LogField
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.ChannelId
import javax.inject.Inject
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Marks the dispatcher that the saved channel pictures are checked and deleted on. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
internal annotation class ChannelPicturesDispatcher

/** What [ChannelPictures.keep] did. It holds no channel, so it can be logged by name. */
enum class PictureKeep {
    /** A new picture is saved and recorded. */
    SAVED,

    /** Nothing was asked for: the saved picture is the one to keep, or there is none to save. */
    UNCHANGED,

    /** The image host answered with something that isn't kept, or the file couldn't be written. */
    REFUSED,

    /** The request failed before the whole answer came, such as when the host can't be reached. */
    UNREACHABLE,
}

/**
 * Keeps each subscribed channel's picture on the phone, in [ChannelPictureFiles], as the
 * subscriptions spec's "A check keeps each subscribed channel's picture" and "A saved channel
 * picture goes with its subscription" say. The check calls [keep] after each channel's save, and
 * [cleanUp] before its first channel. RoomSubscriptionsRepository calls [cleanUp] after an
 * unsubscribe and a move.
 *
 * Main-safe. It logs no channel, link or path.
 */
interface ChannelPictures {
    /**
     * Saves the picture of the subscribed channel with [channelId] when the link to save from its
     * avatars isn't the one its saved picture came from, or that picture's file is missing, and
     * deletes the picture it replaces. A cancellation goes on to the caller. A failure of the
     * database throws, as the check's other reads and writes do.
     */
    suspend fun keep(channelId: ChannelId): PictureKeep

    /**
     * Deletes every file in the pictures' folder that no subscribed channel names, `.part` files
     * included. It waits for a [keep] in progress. It throws only CancellationException.
     */
    suspend fun cleanUp()
}

/**
 * Runs [ChannelPictures] over the `channels` table. One lock covers [keep] and [cleanUp], so a
 * cleanup never deletes a picture that a save is writing.
 */
@Singleton
internal class RoomChannelPictures
@Inject
constructor(
    private val channelDao: ChannelDao,
    private val files: ChannelPictureFiles,
    private val saver: ChannelPictureSaver,
    @ChannelPicturesDispatcher private val dispatcher: CoroutineDispatcher,
    logger: Logger,
) : ChannelPictures {
    private val log = logger.withTag("ChannelPictures")
    private val lock = Mutex()

    override suspend fun keep(channelId: ChannelId): PictureKeep = lock.withLock {
        val row = channelDao.channel(channelId.value) ?: return@withLock PictureKeep.UNCHANGED
        val link = saver.linkToSave(row.avatars) ?: return@withLock PictureKeep.UNCHANGED
        val old = row.pictureFile
        if (link == row.pictureLink && old != null && isFile(old)) {
            return@withLock PictureKeep.UNCHANGED
        }
        val name = files.newName()
        when (saver.save(link, files.part(name), files.file(name))) {
            PictureSave.SAVED -> record(channelId, name, link, old)
            PictureSave.REFUSED -> PictureKeep.REFUSED
            PictureSave.UNREACHABLE -> PictureKeep.UNREACHABLE
        }
    }

    /**
     * Records the new picture [name] from [link], then deletes [old], or deletes the new picture
     * when the channel is no longer subscribed. It isn't cancelled halfway, so the row and the
     * files agree.
     */
    private suspend fun record(
        channelId: ChannelId,
        name: String,
        link: String,
        old: String?,
    ): PictureKeep =
        withContext(NonCancellable) {
            val changed = channelDao.setPicture(channelId.value, name, link)
            withContext(dispatcher) {
                if (changed == 0) {
                    files.file(name).delete()
                } else if (old != null && old != name) {
                    files.file(old).delete()
                }
            }
            if (changed == 0) PictureKeep.UNCHANGED else PictureKeep.SAVED
        }

    // Room and SQLite throw several unrelated types when the database fails. A cleanup that fails
    // changes nothing, and the next one tries again.
    @Suppress("TooGenericExceptionCaught")
    override suspend fun cleanUp() {
        try {
            lock.withLock {
                val named = channelDao.pictureFiles().toSet()
                val deleted =
                    withContext(dispatcher) {
                        var count = 0
                        for (name in files.names()) {
                            if (name !in named && files.file(name).delete()) count++
                        }
                        count
                    }
                if (deleted > 0) {
                    log.info("Channel pictures deleted", LogField.count("files", deleted))
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.warn("Channel pictures not cleaned", error = e)
        }
    }

    private suspend fun isFile(name: String): Boolean =
        withContext(dispatcher) { files.file(name).isFile }
}
