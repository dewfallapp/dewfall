package io.github.dewfallapp.core.download

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.graphics.drawable.Icon
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.dewfallapp.core.data.database.ApplicationScope
import io.github.dewfallapp.core.data.download.SpaceWaitRecord
import io.github.dewfallapp.core.data.download.SpaceWaitState
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.SpaceRoom
import io.github.dewfallapp.core.model.SpaceWait
import io.github.dewfallapp.core.playback.SessionActivity
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.launch

/** The wait for space's notification ID. The media notification uses 1001, a download 2001. */
internal const val SPACE_WAIT_NOTIFICATION_ID = 2002

/** How long the notice waits to read the wait again after a read or a write that threw. */
internal val READ_AGAIN = 30.seconds

/**
 * How long after its post of a new wait's notification the notice counts it as showing without
 * reading, because Android lists a post among the active notifications a little after `notify`
 * returns. An update replaces a notification that Android already lists, so it starts no such wait,
 * and a swipe right after it is seen.
 */
internal val LISTED_AFTER = 1.seconds

/**
 * The app's screens that the wait for space's notification opens, which :app provides, as it
 * provides SessionActivity. Each is an immutable PendingIntent with its own action and request
 * code, so neither stands in for the other or for SessionActivity's.
 */
interface AppScreens {
    /** Opens the app on the Settings screen. */
    fun settings(context: Context): PendingIntent

    /** Opens the app on the Downloads screen. */
    fun downloads(context: Context): PendingIntent
}

/** Posts, reads and takes away the wait for space's notification. */
internal interface SpaceWaitNotifications {
    /**
     * Posts the notification for [wait]. As an [update], it replaces the one that shows and keeps
     * the time it shows; otherwise it shows now, as a new wait's notification does.
     */
    fun post(wait: SpaceWait, update: Boolean)

    /** Whether the notification is among the app's active notifications. */
    fun shows(): Boolean

    /** Takes the notification away, if it shows. */
    fun cancel()
}

/**
 * Follows the wait for space of the app's own downloads for the life of the process, and posts its
 * notification once per wait: when the wait holds and its notification wasn't posted, it posts it
 * and records that it did, whether or not Android shows it, so neither a new process nor a try that
 * keeps the wait posts it again, and a swipe keeps it away. When the wait's row exists but no
 * longer holds, it takes the notification away and ends the wait, so it stays ended. With no wait,
 * it takes the notification away. DewfallApplication's `onCreate` calls [start]. A read or a write
 * that fails, other than by cancellation, is logged, and the read starts again after [READ_AGAIN],
 * because the app-wide scope has no exception handler. A post or a removal of the notification that
 * fails is only logged, as [show] says. A post whose record failed isn't posted again when the read
 * starts again: only the record is tried again, so a notification that the user swiped away
 * meanwhile stays away. The record names the wait by its ID, so a late or retried record never
 * marks a wait that began since, which then posts its own. While a notified wait holds and its ID,
 * count, limit or sentence differs from what the notice last posted or updated, as at the first
 * state after a process start, it updates the notification in place if it still shows, once per
 * change. It counts the notification as showing within [LISTED_AFTER] of its post for a new wait,
 * and as not showing after a read that throws, so a notification that the user swiped away never
 * comes back during the wait. See docs/architecture.md#the-wait-for-space.
 */
@Singleton
class SpaceWaitNotice
@Inject
internal constructor(
    private val record: SpaceWaitRecord,
    private val notifications: SpaceWaitNotifications,
    @ApplicationScope scope: CoroutineScope,
    private val time: TimeSource,
    logger: Logger,
) {
    private val log = logger.withTag("Downloads")

    private val following = scope.launch(start = CoroutineStart.LAZY) { follow() }

    /**
     * The ID of the wait whose notification was posted but whose record failed, so the next try for
     * that wait only records it, and a later wait still posts. Only [act] reads and writes it, and
     * the collector runs [act] one call at a time.
     */
    private var postedFor: Long? = null

    /**
     * The wait's ID and what the notice last posted or updated for it, or decided not to update
     * because the notification didn't show, or null before that. Only [act] reads and writes it.
     */
    private var shown: Pair<Long, SpaceWait>? = null

    /**
     * When the notice last posted a new wait's notification, or null before its first such post in
     * this process. An update doesn't change it.
     */
    private var lastPost: TimeMark? = null

    /** Starts following the wait, at the process's start. */
    fun start() {
        following.start()
    }

    private suspend fun follow() {
        record
            .state()
            .distinctUntilChanged()
            .onEach(::act)
            .retryWhen { error, _ ->
                if (error is CancellationException || error !is Exception) return@retryWhen false
                log.warn("Wait for space not followed, read again later", error = error)
                delay(READ_AGAIN)
                true
            }
            .collect()
    }

    private suspend fun act(state: SpaceWaitState) {
        val wait = state.wait
        val waitId = state.waitId
        when {
            state.holds && wait != null && waitId != null -> {
                if (!state.notified) {
                    if (postedFor != waitId) post(waitId, wait, update = false)
                    postedFor = waitId
                    record.markNotified(waitId)
                } else if (shown != waitId to wait) {
                    if (stillShows()) post(waitId, wait, update = true)
                    shown = waitId to wait
                }
                postedFor = null
            }
            state.exists && !state.holds -> {
                forget()
                show { notifications.cancel() }
                if (waitId != null) record.endIfOver(waitId)
            }
            !state.exists -> {
                forget()
                show { notifications.cancel() }
            }
        }
    }

    private fun post(waitId: Long, wait: SpaceWait, update: Boolean) {
        if (!update) lastPost = time.markNow()
        shown = waitId to wait
        show { notifications.post(wait, update) }
    }

    private fun forget() {
        postedFor = null
        shown = null
    }

    /**
     * Whether the notification still shows: within [LISTED_AFTER] of the notice's post for a new
     * wait it counts as showing without a read. A read that fails is logged and counts as not
     * showing, so a notification that the user swiped away isn't brought back. The notification
     * then keeps its words until the wait's next change, which reads again.
     */
    private fun stillShows(): Boolean {
        if (lastPost?.let { it.elapsedNow() < LISTED_AFTER } == true) return true
        var shows = false
        show { shows = notifications.shows() }
        return shows
    }

    /**
     * Runs [change] on the notification. A failure is only logged, and the read goes on. A failed
     * post counts as one that Android dropped, as it drops one that the user doesn't allow, so the
     * wait is still recorded as notified and the notice doesn't post again every [READ_AGAIN]. A
     * failed removal can leave the notification showing until the notice removes or replaces it at
     * the wait's next change, or the user swipes it away.
     */
    @Suppress("TooGenericExceptionCaught")
    private fun show(change: () -> Unit) {
        try {
            change()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.warn("Wait for space notification not changed", error = e)
        }
    }
}

/**
 * The wait for space's notification, "Downloads paused" with the words for the wait's room and
 * count, in the "Downloads" channel, which makes no sound. It offers "Raise limit" and "Manage
 * downloads", or only "Manage downloads" while the storage can't be checked, and a tap on the rest
 * opens the app, as the download notification does. It names no video. It is private on the lock
 * screen, where Android shows only "Downloads paused" when the user hides sensitive notification
 * content. It posts through the platform's NotificationManager, and Android drops it when the user
 * doesn't allow Dewfall's notifications, which the app never asks for. See the downloads spec.
 */
internal class AndroidSpaceWaitNotifications
@Inject
constructor(
    @ApplicationContext private val context: Context,
    private val sessionActivity: SessionActivity,
    private val screens: AppScreens,
) : SpaceWaitNotifications {
    private val manager = context.getSystemService(NotificationManager::class.java)

    override fun post(wait: SpaceWait, update: Boolean) {
        createDownloadsChannel(context, manager)
        val shownAt = if (update) shownAt() else System.currentTimeMillis()
        manager.notify(SPACE_WAIT_NOTIFICATION_ID, notification(wait, shownAt))
    }

    override fun shows(): Boolean =
        manager.activeNotifications.any { it.id == SPACE_WAIT_NOTIFICATION_ID }

    /**
     * The time that the notification that shows was posted with, so an update keeps its time and
     * its place in the shade, or now when Android doesn't list it yet. A read that fails throws, so
     * the notice logs it and skips the update rather than give the notification a new time. A new
     * wait's post doesn't read it, so the notification of an earlier wait that a failed removal
     * left showing doesn't lend the new one its time.
     */
    private fun shownAt(): Long =
        manager.activeNotifications
            .firstOrNull { it.id == SPACE_WAIT_NOTIFICATION_ID }
            ?.notification
            ?.`when` ?: System.currentTimeMillis()

    override fun cancel() {
        manager.cancel(SPACE_WAIT_NOTIFICATION_ID)
    }

    private fun notification(wait: SpaceWait, shownAt: Long): Notification {
        val title = context.getString(R.string.space_wait_title)
        val text = text(wait)
        val lockScreen =
            Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(title)
                .build()
        val builder =
            Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(title)
                .setContentText(text)
                .setWhen(shownAt)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setContentIntent(sessionActivity.pendingIntent(context))
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setPublicVersion(lockScreen)
                .setOnlyAlertOnce(true)
                .setCategory(Notification.CATEGORY_STATUS)
        if (wait.room !is SpaceRoom.Unreadable) {
            builder.addAction(
                action(R.string.space_wait_raise_limit, screens.settings(context)),
            )
        }
        builder.addAction(action(R.string.space_wait_manage_downloads, screens.downloads(context)))
        return builder.build()
    }

    private fun action(label: Int, intent: PendingIntent): Notification.Action =
        Notification.Action.Builder(null as Icon?, context.getString(label), intent).build()

    private fun text(wait: SpaceWait): String {
        val resources = context.resources
        val videos = wait.videos
        return when (val room = wait.room) {
            is SpaceRoom.AtLimit -> {
                resources.getQuantityString(
                    R.plurals.space_wait_at_limit,
                    videos,
                    videos,
                    room.limit.gigabytes,
                )
            }
            is SpaceRoom.BelowLimit -> {
                resources.getQuantityString(
                    R.plurals.space_wait_near_limit,
                    videos,
                    videos,
                    room.limit.gigabytes,
                )
            }
            SpaceRoom.Unreadable -> {
                resources.getQuantityString(R.plurals.space_wait_unreadable, videos, videos)
            }
        }
    }
}
