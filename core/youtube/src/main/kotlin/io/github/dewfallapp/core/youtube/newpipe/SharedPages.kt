package io.github.dewfallapp.core.youtube.newpipe

import io.github.dewfallapp.core.model.VideoId
import kotlin.time.Duration
import kotlin.time.Duration.Companion.ZERO
import kotlin.time.Duration.Companion.minutes
import kotlin.time.TimeMark
import kotlin.time.TimeSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How long a fetched video page waits for the other call that may read it. */
internal val SHARED_PAGE_LIFETIME: Duration = 1.minutes

/**
 * Keeps the last video page that one of the [sharedBy] calls fetched, so another of them for the
 * same video and country reads it instead of fetching it again. Opening a video sends the details
 * call and the stream links call one after the other, so the page is fetched once. See
 * docs/architecture.md#how-a-call-runs.
 *
 * Each call reads a page at most once, counting the call that fetched it, so asking again, such as
 * the player's fetch of new links after YouTube refused one, never reads the page that answered the
 * last call: it reads one that only the other call has read, or fetches one. It keeps one page at a
 * time, and drops it once every call in [sharedBy] read it, when it keeps another page, or
 * [lifetime] after it kept it, through a timer in [scope]. The page is user data, so it stays in
 * memory and is never logged.
 *
 * The limit holds even when the timer runs late or not at all: [take] measures the page's age on
 * [timeSource] and treats a page that is [lifetime] old as gone. The app passes a monotonic source
 * that keeps counting while the phone sleeps, unlike the coroutine timer, so no call reads a page
 * more than a minute old. The timer only frees the memory, a minute of awake time after the page
 * was kept.
 *
 * Its entry is guarded by its own lock, because the timer runs outside the layer's Mutex. A page
 * itself is used only by a call, which holds the Mutex.
 */
internal class SharedPages<P : Any>(
    private val scope: CoroutineScope,
    private val sharedBy: Set<YouTubeCall>,
    private val lifetime: Duration = SHARED_PAGE_LIFETIME,
    private val timeSource: TimeSource = TimeSource.Monotonic,
) {
    private class Entry<P>(
        val videoId: VideoId,
        val country: String,
        val page: P,
        val readBy: MutableSet<YouTubeCall>,
        val keptAt: TimeMark,
    ) {
        fun isFor(videoId: VideoId, country: String): Boolean =
            this.videoId == videoId && this.country == country
    }

    /** Whether [call] shares pages and hasn't read this one yet. */
    private fun Entry<P>.isNewTo(call: YouTubeCall): Boolean = call in sharedBy && call !in readBy

    private val lock = Any()
    private var entry: Entry<P>? = null
    private var timer: Job? = null

    /** Whether it keeps a page now. */
    val keepsPage: Boolean
        get() = synchronized(lock) { entry != null }

    /**
     * The page kept for [videoId], asked for in [country], if [call] hasn't read it yet. It then
     * counts as read by [call]. Any other request of the [sharedBy] calls drops the kept page,
     * because the page may only answer the request that comes right after its fetch, as the player
     * spec's "Opening a video fetches its page once" says: a request for another video or country,
     * a second request of the same kind, or one whose fetch then fails.
     */
    fun take(videoId: VideoId, country: String, call: YouTubeCall): P? =
        synchronized(lock) {
            // A call that doesn't share pages is no request for details or links, so it reads
            // nothing and leaves the page as it is.
            if (call !in sharedBy) return null
            if (entry?.let { isExpired(it) } == true) drop()
            val kept = entry?.takeIf { it.isFor(videoId, country) && it.isNewTo(call) }
            if (kept == null) {
                drop()
                return null
            }
            kept.readBy += call
            if (kept.readBy.containsAll(sharedBy)) drop()
            kept.page
        }

    /**
     * Keeps [page], which [call] fetched for [videoId] in [country] and reads, in place of any
     * other.
     */
    fun keep(videoId: VideoId, country: String, call: YouTubeCall, page: P) {
        synchronized(lock) {
            drop()
            val kept = Entry(videoId, country, page, mutableSetOf(call), timeSource.markNow())
            entry = kept
            timer = scope.launch {
                // Counted from when the page was kept, so a timer that starts late still ends on
                // time.
                delay((lifetime - ageOf(kept)).coerceAtLeast(ZERO))
                synchronized(lock) { if (entry === kept) drop() }
            }
        }
    }

    private fun ageOf(kept: Entry<P>): Duration = kept.keptAt.elapsedNow()

    /** Whether [kept] is a minute old. */
    private fun isExpired(kept: Entry<P>): Boolean = ageOf(kept) >= lifetime

    /** Drops the entry and its timer. The caller holds the lock. */
    private fun drop() {
        entry = null
        timer?.cancel()
        timer = null
    }
}
