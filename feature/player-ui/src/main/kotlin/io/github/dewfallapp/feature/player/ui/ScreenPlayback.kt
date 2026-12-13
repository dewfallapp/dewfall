package io.github.dewfallapp.feature.player.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableLongState
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.Player
import io.github.dewfallapp.feature.player.logic.MomentSeek
import io.github.dewfallapp.feature.player.logic.StartAction
import io.github.dewfallapp.feature.player.logic.keepsMoment
import io.github.dewfallapp.feature.player.logic.momentSeek
import io.github.dewfallapp.feature.player.logic.startAction

/**
 * What the video screen keeps about its own playback: whether it [started], its [playbackId], the
 * position to go on from, and the moment of Search subtitles that it still has to reach. Android's
 * saved state keeps all of it through process death, as the player spec's privacy requirement says.
 * [startAtMs] is the moment the screen opened at, or null, and [startPlayback] starts a playback at
 * a position and returns its ID. Call its functions on the main thread.
 */
@Stable
internal class ScreenPlayback(
    private val startAtMs: Long?,
    private val startPlayback: (Long) -> String,
    startedState: MutableState<Boolean>,
    playbackIdState: MutableState<String?>,
    positionState: MutableLongState,
    moment: PendingMoment,
) {
    var started by startedState
        private set

    var playbackId by playbackIdState
        private set

    /** The screen's own last position, or C.TIME_UNSET. */
    var positionMs by positionState

    /**
     * The moment the screen opened at, until its playback reaches it: then the moment is done, and
     * the screen stands where playback leaves it, as any other. Until then, "Try again" starts from
     * it.
     */
    val momentMs: Long?
        get() = startAtMs.takeIf { momentPending }

    private var momentPending by moment.pending

    /**
     * Whether the playback still has to seek to [momentMs]: one that this screen started began
     * there, and one it went on with didn't.
     */
    private var seekNeeded by moment.seekNeeded

    /** Whether the screen opened at a moment. */
    val atMoment: Boolean
        get() = startAtMs != null

    /**
     * Keeps the playback [id] and the position it starts from, so a retry that fails before the
     * player has an item still goes on from that position. A playback that this screen started
     * begins at a pending moment by itself, so it needs no seek there.
     */
    fun record(id: String, positionMs: Long) {
        playbackId = id
        started = true
        seekNeeded = false
        if (positionMs != C.TIME_UNSET) this.positionMs = positionMs
    }

    /** Starts a new playback at [positionMs], which is the moment while one is pending. */
    fun start(positionMs: Long) = record(startPlayback(positionMs), positionMs)

    /** The first start: from the moment, or from where the service resumes the video. */
    fun open() {
        momentPending = atMoment
        start(startAtMs ?: C.TIME_UNSET)
    }

    /**
     * Goes on with the playback [id] that [player] already holds, plays it, and seeks to the
     * moment, at once or, while the item still loads, when [ReachMoment] sees that it can. Play
     * goes first: a seek while play is off would save the moment as the video's position, and
     * opening a moment changes no saved position by itself.
     */
    fun goOnAtMoment(id: String, player: Player?) {
        val moment = checkNotNull(startAtMs) { "No moment" }
        record(id, moment)
        momentPending = true
        seekNeeded = true
        player?.play()
        if (player != null) reachMoment(player, failed = false)
    }

    /**
     * Seeks [player] to the pending moment, if it needs to, once its item is this screen's playback
     * and [momentSeek] can decide, and then forgets the moment. A live item stays at its live edge.
     * While the item still loads, or its playback [failed], the moment stays pending.
     */
    fun reachMoment(player: Player, failed: Boolean) {
        val moment = momentMs
        if (moment == null || player.currentMediaItem?.mediaId != playbackId) return
        val seek = momentSeek(player.isCurrentMediaItemLive, player.duration, failed)
        if (seek == MomentSeek.WAIT) return
        val seeks = seek == MomentSeek.SEEK && seekNeeded
        dropMoment()
        if (seeks) player.seekTo(moment)
    }

    /** Forgets the pending moment. */
    fun dropMoment() {
        momentPending = false
        seekNeeded = false
    }
}

/**
 * The saved state of a moment for [ScreenPlayback]: whether it is still [pending], and whether it
 * needs a seek. A pending moment has to survive a new activity, such as after a theme change. The
 * moment's time isn't here, because the back stack's key already holds it. The screen's own saved
 * position still begins at the moment, as at the start of any playback.
 */
internal class PendingMoment(
    val pending: MutableState<Boolean>,
    val seekNeeded: MutableState<Boolean>,
)

/** The [ScreenPlayback] of a screen that opened at [startAtMs], kept in Android's saved state. */
@Composable
internal fun rememberScreenPlayback(
    startAtMs: Long?,
    startPlayback: (Long) -> String,
): ScreenPlayback {
    val started = rememberSaveable { mutableStateOf(false) }
    val playbackId = rememberSaveable { mutableStateOf<String?>(null) }
    val position = rememberSaveable { mutableLongStateOf(C.TIME_UNSET) }
    val momentPending = rememberSaveable { mutableStateOf(false) }
    val seekNeeded = rememberSaveable { mutableStateOf(false) }
    return remember(startAtMs, startPlayback) {
        ScreenPlayback(
            startAtMs = startAtMs,
            startPlayback = startPlayback,
            startedState = started,
            playbackIdState = playbackId,
            positionState = position,
            moment = PendingMoment(momentPending, seekNeeded),
        )
    }
}

/**
 * Starts playback the first time the screen opens, or goes on with the playback of this screen's
 * video that [playbackOfThisVideo] finds, as [startAction] decides from what [screen] keeps,
 * whether its playback ID is still [known], that playback, and whether it [failed]. [player] reads
 * the player. [onFollow] tells the ViewModel which playback is its own: the one it goes on with, or
 * its own after it was made again, as after "Don't keep activities". [onLeave] runs when this
 * composition leaves, such as on a rotation.
 *
 * When the screen comes back after process death, or after the session was gone, it first drops a
 * moment that playback never reached, as [keepsMoment] decides, so it waits at the saved position.
 */
@Composable
internal fun StartOnOpen(
    screen: ScreenPlayback,
    known: Boolean,
    player: () -> Player?,
    failed: () -> Boolean,
    playbackOfThisVideo: () -> String?,
    onFollow: (String) -> Unit,
    onLeave: () -> Unit,
) {
    val currentPlayer by rememberUpdatedState(player)
    val hasFailed by rememberUpdatedState(failed)
    val find by rememberUpdatedState(playbackOfThisVideo)
    val follow by rememberUpdatedState(onFollow)
    val leave by rememberUpdatedState(onLeave)
    // A wait that a tap started for the database's answer ends with this composition.
    DisposableEffect(Unit) { onDispose { leave() } }
    LaunchedEffect(Unit) {
        if (!keepsMoment(screen.started, known, hasFailed())) screen.dropMoment()
        val playing = find()
        val action =
            startAction(
                screen.started,
                known,
                playsThisVideo = playing != null,
                atMoment = screen.atMoment,
                playbackFailed = playing != null && hasFailed(),
            )
        when (action) {
            StartAction.PLAY -> screen.open()
            StartAction.GO_ON -> {
                if (playing != null) {
                    screen.record(playing, C.TIME_UNSET)
                    follow(playing)
                }
            }
            StartAction.GO_ON_AT_MOMENT -> {
                if (playing != null) {
                    screen.goOnAtMoment(playing, currentPlayer())
                    follow(playing)
                }
            }
            StartAction.NOTHING -> screen.playbackId?.let(follow)
            StartAction.WAIT_FOR_PLAY -> Unit
        }
    }
}

/**
 * While [screen] has a moment to reach, looks at each change of [player] until its playback reaches
 * it, as [ScreenPlayback.reachMoment] says. [failed] tells whether the playback failed.
 */
@Composable
internal fun ReachMoment(screen: ScreenPlayback, player: Player?, failed: () -> Boolean) {
    val hasFailed by rememberUpdatedState(failed)
    val pending = screen.momentMs != null
    DisposableEffect(screen, player, pending) {
        if (player == null || !pending) return@DisposableEffect onDispose {}
        val listener =
            object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) {
                    screen.reachMoment(player, hasFailed())
                }
            }
        player.addListener(listener)
        screen.reachMoment(player, hasFailed())
        onDispose { player.removeListener(listener) }
    }
}
