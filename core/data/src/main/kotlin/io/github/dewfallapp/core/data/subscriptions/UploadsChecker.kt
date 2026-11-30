package io.github.dewfallapp.core.data.subscriptions

import io.github.dewfallapp.core.model.UploadsCheck
import kotlinx.coroutines.flow.StateFlow

/**
 * The check for new videos: it asks YouTube for the latest uploads of every subscribed channel, one
 * channel after another, and saves them, so their new videos reach the inbox. It runs in the
 * app-wide scope, apart from any screen, so leaving a screen doesn't stop it. The user starts it
 * with [start], and the overnight work with [runInBackground], and both share one check. See
 * docs/architecture.md#the-check-for-new-videos and the subscriptions and background-sync specs in
 * openspec/.
 *
 * Main-safe. It logs counts only, never a channel or a video.
 */
interface UploadsChecker {
    /**
     * The check's state, the same for every screen. It holds no user data. Its failure is that of
     * the last check the user asked for, by [start], so a check that only the background asked for
     * shows none.
     */
    val state: StateFlow<UploadsCheck>

    /**
     * Starts a check for the user, unless one runs, and returns at once. A check that runs becomes
     * the user's too: it goes on when its background caller is cancelled, and asks for every
     * channel.
     */
    fun start()

    /**
     * Runs a check for the overnight work, or waits for the one that runs, and returns how it
     * ended. A check that this call starts goes on after the last channel that the background's
     * last check reached, and ends at the last channel. Cancelling the caller cancels a check that
     * this call started, unless [start] was called for it meanwhile, so no request goes out after
     * the one in flight. Throws only CancellationException.
     */
    suspend fun runInBackground(): CheckOutcome
}

/** How a check ended, for the overnight work. */
enum class CheckOutcome {
    /** It went through every channel it was to ask for. */
    FINISHED,

    /** It stopped because YouTube couldn't be reached. */
    CANT_REACH_YOUTUBE,

    /** It stopped because YouTube refused to answer, or answered in a way the app can't read. */
    YOUTUBE_NOT_LOADING,

    /** It stopped because the phone couldn't read or save, such as on a full disk. */
    PHONE_FAILED,

    /** It was cancelled, because its only caller, the overnight work, stopped. */
    STOPPED,
}
