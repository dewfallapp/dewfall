package io.github.dewfallapp.core.download

import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.DownloadProgress
import javax.inject.Inject
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay

/**
 * The progress notification's ID. The media notification uses 1001, a download 2001 and the wait
 * for space 2002.
 */
internal const val PROGRESS_NOTIFICATION_ID = 2003

/**
 * The shortest time between two changes of the progress notification, and the shortest time after a
 * post before the notice reads whether it shows.
 */
internal val PROGRESS_PACE = 1.seconds

/** What the progress notification shows: the video's place, of how many, and its percent. */
internal data class ProgressLook(val place: Int, val of: Int, val percent: Int?)

/** Posts, reads and takes away the progress notification. */
internal interface ProgressShade {
    /** Posts the notification for [look], or replaces the one that shows. */
    fun post(look: ProgressLook)

    /** Whether the notification is among the app's active notifications. */
    fun isShown(): Boolean

    /** Takes the notification away, if it shows. */
    fun cancel()
}

/**
 * The progress notification of one run of the app's own downloads, as the downloads spec's "A
 * notification shows the progress of the app's own downloads" and the requirements after it say. It
 * posts at the run's first progress, then changes only when what it shows changes, and at most once
 * each [PROGRESS_PACE]: a change that comes sooner is only kept, and the next report after the pace
 * posts the latest. It takes the notification away at the end of each of the run's turns, and posts
 * it again in the next turn. When it finds that a notification it posted at least [PROGRESS_PACE]
 * ago no longer shows, the user swiped it away, or Android doesn't show Dewfall's notifications, so
 * it posts nothing more in this run. It counts a swipe only from a read made at least
 * [PROGRESS_PACE] after its last post, because Android adds a post to the app's active
 * notifications a little after `notify` returns: before an update, it reads at the next report
 * after the pace, and at a turn's end that finds the notification gone within the pace, it waits
 * out the rest of the pace, at most a second, and reads again, so a swipe just before the run gives
 * way still counts. A post, a read or a removal that fails is logged and the run goes on. The
 * runner calls it from one coroutine at a time. See the downloads spec and
 * docs/architecture.md#the-progress-notification.
 */
internal class OvernightProgress(
    private val shade: ProgressShade,
    private val time: TimeSource,
    logger: Logger,
) : AppRunReport {
    private val log = logger.withTag("Downloads")

    private var place = 0
    private var of = 0
    private var percent: Int? = null

    /** What this turn's notification shows, or null while no post of this turn has worked. */
    private var posted: ProgressLook? = null

    /** When the notice last posted or tried to post, or null before its first. */
    private var lastPost: TimeMark? = null

    /** Whether the user swiped the notification away during this run. */
    private var swiped = false

    override suspend fun next(place: Int, of: Int) {
        this.place = place
        this.of = of
        percent = null
        if (posted != null) show()
    }

    override suspend fun progress(progress: DownloadProgress) {
        percent = progress.percent
        show()
    }

    override suspend fun paused() {
        if (posted == null) return
        if (!isShown() && !shownOnceListed()) swiped = true
        change { shade.cancel() }
        posted = null
    }

    /** Posts what the run reached, unless nothing changed, the pace holds or it was swiped. */
    private fun show() {
        val look = ProgressLook(place, of, percent)
        if (!mayShow() || look == posted || !isPaced()) return
        if (posted != null && !isShown()) {
            swiped = true
        } else {
            lastPost = time.markNow()
            // A failed update leaves the last post showing, so the turn's end still takes it away.
            if (change { shade.post(look) }) posted = look
        }
    }

    /** Whether the run claimed a video and the user didn't swipe the notification away. */
    private fun mayShow(): Boolean = !swiped && place > 0

    /**
     * Whether the notification shows once Android had time to list the last post: within the pace,
     * it waits out the rest of the pace and reads again. After the pace, the last read stands.
     */
    private suspend fun shownOnceListed(): Boolean {
        val rest = lastPost?.let { PROGRESS_PACE - it.elapsedNow() }
        if (rest == null || !rest.isPositive()) return false
        delay(rest)
        return isShown()
    }

    /** Whether [PROGRESS_PACE] has passed since the last post, or none was made. */
    private fun isPaced(): Boolean = lastPost?.let { it.elapsedNow() >= PROGRESS_PACE } ?: true

    /**
     * Whether the notification shows. A read that fails counts as shown, so no swipe is made up.
     */
    private fun isShown(): Boolean {
        var shown = true
        change { shown = shade.isShown() }
        return shown
    }

    /** Runs [action] on the shade, and says whether it ran. A failure is only logged. */
    @Suppress("TooGenericExceptionCaught")
    private fun change(action: () -> Unit): Boolean =
        try {
            action()
            true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.warn("Progress notification not changed", error = e)
            false
        }
}

/** Makes the progress notice for each run of the overnight work, so each run starts unswiped. */
internal class OvernightProgressFactory
@Inject
constructor(
    private val shade: ProgressShade,
    private val time: TimeSource,
    private val logger: Logger,
) {
    /** A new notice for one run. */
    fun create(): OvernightProgress = OvernightProgress(shade, time, logger)
}

/**
 * Takes away a progress notification that an ended process left showing. DewfallApplication's
 * `onCreate` calls [clear] before anything that can start a run of the app's downloads. A removal
 * that fails is only logged.
 */
class LeftoverProgress
@Inject
internal constructor(private val shade: ProgressShade, logger: Logger) {
    private val log = logger.withTag("Downloads")

    /** Takes the progress notification away, if it shows. */
    @Suppress("TooGenericExceptionCaught")
    fun clear() {
        try {
            shade.cancel()
        } catch (e: Exception) {
            log.warn("Progress notification not cleared", error = e)
        }
    }
}

/**
 * How the progress notification looks, which [AndroidProgressShade] builds, as plain values, so the
 * choices that keep it calm and private are tested on the JVM.
 */
internal data class ProgressNotice(
    /** The text's string, with a percent or without. */
    val text: Int,
    /** The text's arguments: the place, the total and the percent when known. */
    val args: List<Int>,
    /** The bar's value from 0 to 100, or null for a bar with no end. */
    val bar: Int?,
    val visibility: Int,
    val ongoing: Boolean,
    val category: String,
)

/**
 * The notice for [look]: "Video 3 of 6, 45%", or "Video 3 of 6" while the size is unknown, private
 * on the lock screen, where the public version holds only the title, and not ongoing, so the user
 * can swipe it away on every Android version.
 */
internal fun progressNotice(look: ProgressLook): ProgressNotice {
    val percent = look.percent
    return ProgressNotice(
        text =
            when (percent) {
                null -> R.string.progress_notification_place
                else -> R.string.progress_notification_place_percent
            },
        args = listOfNotNull(look.place, look.of, percent),
        bar = percent,
        visibility = Notification.VISIBILITY_PRIVATE,
        ongoing = false,
        category = Notification.CATEGORY_PROGRESS,
    )
}

/** The progress bar's maximum, a percentage. */
private const val PROGRESS_WHOLE = 100

/**
 * The progress notification, "Downloading new videos" with [progressNotice]'s text and bar, in the
 * "Downloads" channel, which makes no sound, through the platform's NotificationManager. It names
 * no video. Tapping it opens the Downloads screen. Android drops it when the user doesn't allow
 * Dewfall's notifications, which the app never asks for. See the downloads spec.
 */
internal class AndroidProgressShade
@Inject
constructor(@ApplicationContext private val context: Context, private val screens: AppScreens) :
    ProgressShade {
    private val manager = context.getSystemService(NotificationManager::class.java)

    override fun post(look: ProgressLook) {
        createDownloadsChannel(context, manager)
        manager.notify(PROGRESS_NOTIFICATION_ID, notification(progressNotice(look)))
    }

    override fun isShown(): Boolean =
        manager.activeNotifications.any { it.id == PROGRESS_NOTIFICATION_ID }

    override fun cancel() {
        manager.cancel(PROGRESS_NOTIFICATION_ID)
    }

    private fun notification(notice: ProgressNotice): Notification {
        val title = context.getString(R.string.progress_notification_title)
        val lockScreen =
            Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.stat_sys_download)
                .setContentTitle(title)
                .build()
        return Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(context.getString(notice.text, *notice.args.toTypedArray()))
            .setProgress(PROGRESS_WHOLE, notice.bar ?: 0, notice.bar == null)
            .setContentIntent(screens.downloads(context))
            .setVisibility(notice.visibility)
            .setPublicVersion(lockScreen)
            .setOngoing(notice.ongoing)
            .setOnlyAlertOnce(true)
            .setCategory(notice.category)
            .build()
    }
}
