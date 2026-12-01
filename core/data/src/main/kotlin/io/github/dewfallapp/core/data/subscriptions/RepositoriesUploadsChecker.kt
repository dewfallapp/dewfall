package io.github.dewfallapp.core.data.subscriptions

import io.github.dewfallapp.core.data.channel.ChannelUploadsRepository
import io.github.dewfallapp.core.data.database.ApplicationScope
import io.github.dewfallapp.core.data.video.StoredVideosRepository
import io.github.dewfallapp.core.logging.LogField
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.ChannelId
import io.github.dewfallapp.core.model.ChannelUploads
import io.github.dewfallapp.core.model.SubscribedChannel
import io.github.dewfallapp.core.model.UploadsCheck
import io.github.dewfallapp.core.model.UploadsCheckFailure
import io.github.dewfallapp.core.model.YouTubeResult
import java.io.IOException
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * One check: who asked for it, where it starts, and how it ended. [userAsked] is written under the
 * checker's lock and read by the check's own coroutine too.
 */
private class Run(
    /** Whether the check goes on where the background's last check stopped. */
    val resumes: Boolean,
    userAsked: Boolean,
) {
    @Volatile var userAsked = userAsked
    lateinit var job: Job
    val tally = CheckTally()
    var failure: UploadsCheckFailure? = null

    /**
     * Set once a picture's request couldn't reach the image host, after which the check asks for no
     * more pictures. Read and written only by the check's own coroutine.
     */
    var picturesOff = false
    val outcome = CompletableDeferred<CheckOutcome>()

    /** Set under the lock when a check that started after the first channel won't go back to it. */
    var closed = false

    /** Whether a tap may join this check instead of starting one. */
    fun takesTaps(): Boolean = !job.isCancelled && !closed
}

/**
 * Runs the check through the repositories, in the app-wide scope, one channel after another, as
 * docs/architecture.md#the-check-for-new-videos describes.
 *
 * A read or a write on the phone that throws, such as on a full disk or a damaged database, ends
 * the check through the coroutine's exception handler, which logs it and lets the app go on, as the
 * channel page's failed saves do. Room and SQLite throw several unrelated types for those, so the
 * handler takes any exception but a cancellation, which never reaches it. Such a check ends with no
 * failure, so no banner shows: the inbox says so itself if its own reads fail too.
 *
 * A JVM lock, not a Mutex, guards [current]: [start] isn't a suspend function, and a cancel under
 * the lock can run the check's completion handler at once on the same thread, which takes the lock
 * again. The handler does little under it.
 */
@Singleton
internal class RepositoriesUploadsChecker
@Inject
constructor(
    private val subscriptions: SubscriptionsRepository,
    private val uploads: ChannelUploadsRepository,
    private val storedVideos: StoredVideosRepository,
    private val progress: CheckProgress,
    private val pictures: ChannelPictures,
    @ApplicationScope private val externalScope: CoroutineScope,
    logger: Logger,
) : UploadsChecker {
    private val log = logger.withTag("UploadsCheck")
    private val mutableState = MutableStateFlow(UploadsCheck())
    override val state: StateFlow<UploadsCheck> = mutableState.asStateFlow()

    private val lock = Any()

    /** The check whose end sets the state, or null. Guarded by [lock]. */
    private var current: Run? = null

    /** Whether a failure of the progress file was logged, so a broken file logs once. */
    private val progressFailureLogged = AtomicBoolean(false)

    override fun start() {
        synchronized(lock) {
            val running = current
            if (running != null && running.takesTaps()) {
                running.userAsked = true
            } else {
                launch(resumes = false, userAsked = true)
            }
        }
    }

    override suspend fun runInBackground(): CheckOutcome {
        val (run, started) = claimForBackground()
        try {
            return run.outcome.await()
        } catch (e: CancellationException) {
            if (started) {
                synchronized(lock) { if (!run.userAsked) run.job.cancel() }
            }
            throw e
        }
    }

    /**
     * Joins the running check, or starts one, and says whether this call started it. A check that
     * was cancelled may still have a request and a save in flight, so the background waits for it
     * to end before it starts another, and only a tap may overlap it.
     */
    private suspend fun claimForBackground(): Pair<Run, Boolean> {
        var claimed: Pair<Run, Boolean>? = null
        while (claimed == null) {
            var ending: Job? = null
            synchronized(lock) {
                val running = current
                when {
                    running == null -> claimed = launch(resumes = true, userAsked = false) to true
                    running.job.isCancelled -> ending = running.job
                    else -> claimed = running to false
                }
            }
            ending?.join()
        }
        return claimed
    }

    /** Starts a check as [current], and shows it running. Called under [lock]. */
    private fun launch(resumes: Boolean, userAsked: Boolean): Run {
        val run = Run(resumes, userAsked)
        current = run
        mutableState.value = UploadsCheck(running = true)
        val phoneFailed = CoroutineExceptionHandler { _, error ->
            log.error("Uploads check failed on the phone", error = error)
        }
        run.job = externalScope.launch(phoneFailed) { run.failure = check(run) }
        // Runs however the check ended, even if it never started, so the button comes back.
        run.job.invokeOnCompletion { cause -> end(run, cause) }
        return run
    }

    /**
     * Sets the state for the check's end, unless a newer check took over, and hands the outcome to
     * a background caller.
     */
    private fun end(run: Run, cause: Throwable?) {
        val outcome =
            when {
                cause is CancellationException -> CheckOutcome.STOPPED
                cause != null -> CheckOutcome.PHONE_FAILED
                else -> run.failure.toOutcome()
            }
        logEnd(run.tally, run.failure, outcome)
        synchronized(lock) {
            if (current === run) {
                current = null
                val shown = if (run.userAsked) run.failure else null
                mutableState.value = UploadsCheck(running = false, failure = shown)
            }
        }
        run.outcome.complete(outcome)
    }

    /**
     * Checks the subscribed channels, and returns why it stopped early, or null. A check that
     * resumes starts after the last channel the background's last check reached, and goes back to
     * the first channel only when the user asked for it. A check that reached its end clears the
     * progress.
     */
    private suspend fun check(run: Run): UploadsCheckFailure? {
        val channels = subscriptions.subscribedChannels().first()
        log.info("Uploads check started", LogField.count("channels", channels.size))
        pictures.cleanUp()
        val from =
            if (run.resumes) startAfter(kept(null) { progress.lastAnswered() }, channels) else 0
        if (from > 0) log.info("Uploads check goes on", LogField.count("from", from))
        val answered = HashSet<ChannelId>()
        val tail = channels.subList(from, channels.size)
        val stop =
            checkChannels(tail, run, answered, savesProgress = run.resumes)
                ?: if (from > 0 && goesBack(run)) {
                    checkChannels(channels.subList(0, from), run, answered, savesProgress = false)
                } else {
                    null
                }
        if (stop != null) return stop
        kept(Unit) { progress.clear() }
        return run.tally.failureAtEnd()
    }

    /**
     * Whether the check also asks for the channels before where it started, because the user asked
     * for it. Decided under [lock], so a tap after the answer starts a check of its own.
     */
    private fun goesBack(run: Run): Boolean =
        synchronized(lock) {
            if (!run.userAsked) run.closed = true
            run.userAsked
        }

    /**
     * Asks for each of [channels] in turn, and saves the answers. Returns why the check stops, or
     * null when it went through them. With [savesProgress], it records each channel whose answer it
     * kept, a saved upload or an error about that channel, under the ID that stays subscribed. Then
     * it keeps a saved channel's picture, after the progress, so a run stopped during the picture's
     * request goes on after that channel.
     */
    private suspend fun checkChannels(
        channels: List<SubscribedChannel>,
        run: Run,
        answered: MutableSet<ChannelId>,
        savesProgress: Boolean,
    ): UploadsCheckFailure? {
        for (subscribed in channels) {
            val asked = subscribed.channel.id
            // A moved channel subscribed under both IDs was already read under its new one.
            if (asked in answered) continue
            when (val result = uploads.latestUploads(asked)) {
                is YouTubeResult.Success -> {
                    val got = result.value.channel.id
                    answered += got
                    run.tally.onSaved(wasMoved = save(asked, result.value))
                    val place = CheckPlace(got, result.value.channel.name)
                    if (savesProgress) kept(Unit) { progress.save(place) }
                    keepPicture(pictures, run, got)
                }
                is YouTubeResult.Failure -> {
                    val stop = run.tally.onFailed(result.error)
                    if (stop != null) return stop
                    val place = CheckPlace(asked, subscribed.channel.name)
                    if (savesProgress) kept(Unit) { progress.save(place) }
                }
            }
        }
        return null
    }

    /**
     * Moves the subscription first when YouTube answered for [asked] under another ID, so the save
     * finds the new ID subscribed and refreshes its details. Returns whether it moved.
     */
    private suspend fun save(asked: ChannelId, got: ChannelUploads): Boolean {
        val moved = got.channel.id != asked
        if (moved) subscriptions.moveSubscription(from = asked, to = got.channel)
        storedVideos.saveUploads(got)
        return moved
    }

    /** Runs a read or a write of the progress, and gives [fallback] when the file fails. */
    private suspend fun <T> kept(fallback: T, block: suspend () -> T): T =
        try {
            block()
        } catch (e: IOException) {
            if (progressFailureLogged.compareAndSet(false, true)) {
                log.warn("Check progress not kept", error = e)
            }
            fallback
        }

    private fun logEnd(tally: CheckTally, failure: UploadsCheckFailure?, outcome: CheckOutcome) {
        val counts =
            arrayOf(
                LogField.count("saved", tally.saved),
                LogField.count("moved", tally.moved),
                LogField.count("skipped", tally.skipped),
                LogField.count("pictures", tally.pictures),
            )
        when {
            outcome == CheckOutcome.STOPPED -> log.info("Uploads check cancelled", *counts)
            failure == null -> log.info("Uploads check ended", *counts)
            else -> log.warn("Uploads check stopped", *counts, LogField.state("failure", failure))
        }
    }
}

/**
 * Where a check that resumes starts in [channels], which come in the database's order, by name with
 * `COLLATE NOCASE`, then by ID: after [last], found by its ID, or by its place in that order when
 * the user unsubscribed from it. It starts with the first channel when there is no progress, or
 * when [last] is or would be the last channel.
 */
internal fun startAfter(last: CheckPlace?, channels: List<SubscribedChannel>): Int {
    if (last == null) return 0
    val at = channels.indexOfFirst { it.channel.id == last.id }
    val next =
        if (at >= 0) {
            at + 1
        } else {
            val key = orderKey(last.name, last.id)
            channels.indexOfFirst { orderKey(it.channel.name, it.channel.id) > key }
        }
    return if (next <= 0 || next >= channels.size) 0 else next
}

/**
 * A channel's place in the database's order, as SQLite's `ORDER BY name COLLATE NOCASE, id` sorts
 * it: NOCASE folds only the ASCII letters and then compares the UTF-8 bytes, and the ID compares by
 * its bytes.
 */
private fun orderKey(name: String, id: ChannelId): OrderKey {
    val nameBytes = name.lowercaseAscii().toByteArray(Charsets.UTF_8)
    return OrderKey(nameBytes, id.value.toByteArray(Charsets.UTF_8))
}

private fun String.lowercaseAscii(): String =
    String(CharArray(length) { i -> lowercaseAscii(this[i]) })

private fun lowercaseAscii(c: Char): Char = if (c in 'A'..'Z') c + ('a' - 'A') else c

private class OrderKey(val name: ByteArray, val id: ByteArray) : Comparable<OrderKey> {
    override fun compareTo(other: OrderKey): Int {
        val byName = compareBytes(name, other.name)
        return if (byName != 0) byName else compareBytes(id, other.id)
    }
}

/** Compares [a] and [b] as unsigned bytes, as SQLite's memcmp does. */
private fun compareBytes(a: ByteArray, b: ByteArray): Int {
    for (i in 0 until minOf(a.size, b.size)) {
        val byByte = (a[i].toInt() and 0xFF) - (b[i].toInt() and 0xFF)
        if (byByte != 0) return byByte
    }
    return a.size - b.size
}

private fun UploadsCheckFailure?.toOutcome(): CheckOutcome =
    when (this) {
        null -> CheckOutcome.FINISHED
        UploadsCheckFailure.CANT_REACH_YOUTUBE -> CheckOutcome.CANT_REACH_YOUTUBE
        UploadsCheckFailure.YOUTUBE_NOT_LOADING -> CheckOutcome.YOUTUBE_NOT_LOADING
    }

/**
 * Keeps the picture of the channel with [id] through [pictures], unless an earlier picture's
 * request in [run] couldn't reach the image host. A picture that isn't saved changes nothing else.
 * See the subscriptions spec's "A check stops asking for pictures when the image host can't be
 * reached".
 */
private suspend fun keepPicture(pictures: ChannelPictures, run: Run, id: ChannelId) {
    if (run.picturesOff) return
    when (pictures.keep(id)) {
        PictureKeep.SAVED -> run.tally.onPictureSaved()
        PictureKeep.UNREACHABLE -> run.picturesOff = true
        PictureKeep.UNCHANGED,
        PictureKeep.REFUSED -> Unit
    }
}
