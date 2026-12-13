package io.github.dewfallapp.feature.player.logic

/** What the video screen does with playback when its back stack entry shows. */
enum class StartAction {
    /** The entry opened for the first time: start playing, from its moment if it has one. */
    PLAY,

    /**
     * The entry opened for the first time, and the player already plays this video, such as from
     * the mini player: go on with that playback as it is, and start nothing.
     */
    GO_ON,

    /**
     * The entry opened for the first time at a moment of Search subtitles, and the player already
     * holds this video, playing, paused or still loading, and hasn't failed: go on with that
     * playback, play it, and seek it to the moment once [momentSeek] says so.
     */
    GO_ON_AT_MOMENT,

    /**
     * The entry came back after the system ended the process or stopped the player: wait at the
     * saved position for the user to press play, and fetch nothing until then.
     */
    WAIT_FOR_PLAY,

    /** The entry is back after a configuration change, and its playback goes on. */
    NOTHING,
}

/**
 * What the video screen does with playback when its entry shows: whether playback [started] before,
 * as the entry's saved state says, whether its playback ID is still [playbackIdKnown] to the
 * player, which it isn't after the session was gone, whether the player's current item
 * [playsThisVideo], a playback of this screen's video that another screen started, whether the
 * entry opened [atMoment] of Search subtitles, and whether that playback [playbackFailed]. A failed
 * playback starts again at the moment, as "Try again" would. Once playback started, the moment
 * never applies again.
 */
fun startAction(
    started: Boolean,
    playbackIdKnown: Boolean,
    playsThisVideo: Boolean,
    atMoment: Boolean = false,
    playbackFailed: Boolean = false,
): StartAction =
    when {
        !started && playsThisVideo && atMoment && !playbackFailed -> StartAction.GO_ON_AT_MOMENT
        !started && playsThisVideo && !atMoment -> StartAction.GO_ON
        !started -> StartAction.PLAY
        playbackIdKnown -> StartAction.NOTHING
        else -> StartAction.WAIT_FOR_PLAY
    }

/**
 * What a playback that the video screen goes on with does about its moment, as [momentSeek] says.
 */
enum class MomentSeek {
    /** Seek to the moment now. */
    SEEK,

    /** Never seek: the item is live, so it stays at its live edge. */
    SKIP,

    /** Ask again at the player's next change: the item still loads, or failed. */
    WAIT,
}

/**
 * Whether a playback that the video screen goes on with, opened at a moment, seeks there now. A
 * [live] item never does, so it stays at its live edge. An item that [failed] waits, so "Try again"
 * starts it at the moment, as [retryFrom] says. Otherwise it seeks once its length, [durationMs],
 * is known, which comes with the item's preparation. Before that the item still loads, its length
 * is C.TIME_UNSET, and it can't say yet whether it is live. The duration is a Long because the
 * player reports one; this module has no Media3, so any negative length counts as unknown, as
 * C.TIME_UNSET is.
 */
fun momentSeek(live: Boolean, durationMs: Long, failed: Boolean): MomentSeek =
    when {
        failed -> MomentSeek.WAIT
        live -> MomentSeek.SKIP
        durationMs >= 0 -> MomentSeek.SEEK
        else -> MomentSeek.WAIT
    }

/**
 * Where "Try again", or play after the session was gone, starts while the screen has
 * [pendingMomentMs], a moment it hasn't sought to yet, such as one whose playback failed while it
 * loaded: from the moment, not from the failed item's position. Otherwise it is the playing
 * position, [playingMs], or null when the player doesn't play this screen's playback.
 */
fun retryFrom(pendingMomentMs: Long?, playingMs: Long?): Long? = pendingMomentMs ?: playingMs

/**
 * Whether a screen that comes back with a moment it hasn't reached yet keeps it. A screen that
 * hasn't [started] has no moment to keep yet. A playback whose ID is still [playbackIdKnown], as
 * after a rotation, still has to reach it, and so does one that [playbackFailed], whose "Try again"
 * starts from it. A playback whose ID is gone with no failure, as after process death or after the
 * session was gone, drops it, so the screen waits at the saved position, as for any video: the
 * moment applies only when the screen first opens.
 */
fun keepsMoment(started: Boolean, playbackIdKnown: Boolean, playbackFailed: Boolean): Boolean =
    !started || playbackIdKnown || playbackFailed
