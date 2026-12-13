package io.github.dewfallapp.feature.player.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.C
import androidx.media3.common.Player
import dagger.hilt.android.lifecycle.withCreationCallback
import io.github.dewfallapp.core.model.ChannelId
import io.github.dewfallapp.core.model.PlaybackFailure
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.feature.player.logic.PlayerIntent
import io.github.dewfallapp.feature.player.logic.PlayerState
import io.github.dewfallapp.feature.player.logic.StoredPosition
import io.github.dewfallapp.feature.player.logic.WaitingPosition
import io.github.dewfallapp.feature.player.logic.page
import io.github.dewfallapp.feature.player.logic.retryFrom
import io.github.dewfallapp.feature.player.logic.videoAreaFailure
import io.github.dewfallapp.feature.player.logic.waitingPosition
import java.time.ZoneId
import kotlin.time.Clock
import kotlin.time.Duration
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/**
 * The video screen for [videoId], with its ViewModel and its playback. [startAt] is the moment of
 * Search subtitles that it opened at, or null. [onMinimize] runs when the user taps the minimize
 * button, and [onOpenChannel] when the user taps the channel. The app's navigation gives each
 * screen its own ViewModelStoreOwner, so each video gets its own ViewModel. See
 * openspec/specs/player/spec.md.
 *
 * Playback starts the first time the screen opens, from [startAt] when there is one, unless the
 * player already plays this video, which goes on as it is, or, at a moment, plays and jumps there.
 * Leaving the app keeps it playing in the background, unless it hasn't played yet, as the
 * connection decides, and minimizing leaves it to the mini player. When the screen comes back after
 * the system ended the process or stopped the player, it waits for the user to press play at the
 * position stored in the database, or its own saved one, as [waitingPosition] decides. The
 * fullscreen button shows the fullscreen player, and the back gesture leaves it.
 */
@Composable
fun PlayerRoute(
    videoId: VideoId,
    onMinimize: () -> Unit,
    onOpenChannel: (ChannelId) -> Unit,
    modifier: Modifier = Modifier,
    startAt: Duration? = null,
) {
    PlayerContent(
        startAtMs = startAt?.inWholeMilliseconds,
        onMinimize = onMinimize,
        onOpenChannel = onOpenChannel,
        viewModel = playerViewModel(videoId),
        modifier = modifier,
    )
}

/**
 * Connects the screen to its ViewModel and to the player. [startAtMs] is the moment it opened at,
 * or null.
 */
@Composable
internal fun PlayerContent(
    startAtMs: Long?,
    onMinimize: () -> Unit,
    onOpenChannel: (ChannelId) -> Unit,
    viewModel: PlayerViewModel,
    modifier: Modifier = Modifier,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val playback = viewModel.playback
    val player by playback.player.collectAsStateWithLifecycle()
    val failure by playback.failure.collectAsStateWithLifecycle()
    val screen = rememberScreenPlayback(startAtMs, viewModel::startPlayback)
    val playbackId = screen.playbackId
    // Read again when the player connects or goes, because the session's end clears the IDs.
    val known = remember(player, playbackId) { playbackId?.let(playback::videoOf) != null }
    val failed = { playback.failure.value != null }

    StartOnOpen(
        screen = screen,
        known = known,
        player = { playback.player.value },
        failed = failed,
        playbackOfThisVideo = viewModel::playbackOfThisVideo,
        onFollow = viewModel::follow,
        onLeave = viewModel::cancelStoredAnswer,
    )
    ReachMoment(screen, player, failed)
    FollowPlayback(player, playbackId, onSave = { screen.positionMs = it })
    SaveOnStop(player, playbackId, onSave = { screen.positionMs = it })
    // Called every time, with enabled, as BackHandler's reference asks, so the order of the back
    // handlers stays the same. The entry composes after NavDisplay's handler, so this one runs.
    BackHandler(enabled = state.fullscreen) { viewModel.dispatch(PlayerIntent.ExitFullscreen) }
    val waiting = screen.started && !known
    // Where a screen that waits for play stands: the database's stored position wins over the
    // screen's own, because the video may have played on in the background since. The route reads
    // it only while the screen waits, and never in screen state.
    val stored = waitingPositionWhile(waiting, viewModel.storedPosition, screen.positionMs)
    // A moment that playback hasn't reached yet wins: the screen waits there.
    val waitingAt = screen.momentMs?.let { WaitingPosition(it, it) } ?: stored
    // Try again, or play after the session was gone, goes on from the last position, or from a
    // moment that playback hasn't reached yet, such as one whose playback failed while it loaded.
    fun last(action: (Long) -> Unit) =
        viewModel.withLastPosition(
            retryFrom(screen.momentMs, playingAt(player, playbackId)),
            waitingAt,
            action,
        )
    if (state.fullscreen) {
        FullscreenPlayer(
            // Fullscreen has no details' message to share a failure with, so it shows the player's.
            content = videoAreaContent(failure, waiting, waitingAt.shownMs, player),
            page = state.details.page,
            onPlay = { last(screen::start) },
            onTryAgain = { last(screen::start) },
            onExit = { viewModel.dispatch(PlayerIntent.ExitFullscreen) },
            modifier = modifier,
        )
    } else {
        VideoScreen(
            state = state,
            content =
                videoAreaContent(
                    videoAreaFailure(state.details, failure),
                    waiting,
                    waitingAt.shownMs,
                    player,
                ),
            onTryAgainDetails = {
                last { positionMs ->
                    viewModel.tryAgainDetails(failure, positionMs)?.let { id ->
                        screen.record(id, positionMs)
                    }
                }
            },
            onPlay = { last(screen::start) },
            onIntent = viewModel::dispatch,
            onMinimize = onMinimize,
            onOpenChannel = onOpenChannel,
            modifier = modifier,
        )
    }
}

/**
 * The video screen with its video area showing [content]. [onTryAgainDetails] runs for the details'
 * "Try again", [onPlay] for play while it waits and the playback's "Try again", and the fullscreen
 * button and the other intents go to [onIntent].
 */
@Composable
private fun VideoScreen(
    state: PlayerState,
    content: VideoAreaContent,
    onTryAgainDetails: () -> Unit,
    onPlay: () -> Unit,
    onIntent: (PlayerIntent) -> Unit,
    onMinimize: () -> Unit,
    onOpenChannel: (ChannelId) -> Unit,
    modifier: Modifier = Modifier,
) {
    // The clock is read once per answer, so the screen itself stays a function of what it gets.
    val now = remember(state.details) { Clock.System.now() }
    val zone = remember(state.details) { ZoneId.systemDefault() }
    PlayerScreen(
        state = state,
        now = now,
        zone = zone,
        onIntent = { intent ->
            if (intent == PlayerIntent.TryAgain) onTryAgainDetails() else onIntent(intent)
        },
        onMinimize = onMinimize,
        onOpenChannel = onOpenChannel,
        modifier = modifier,
        videoArea = { areaModifier ->
            VideoArea(
                content = content,
                onPlay = onPlay,
                onTryAgain = onPlay,
                onFullscreen = { onIntent(PlayerIntent.EnterFullscreen) },
                modifier = areaModifier,
            )
        },
    )
}

/**
 * While the screen exists, even with the app in the background, hands [onSave] the position
 * whenever this screen's item pauses or ends. So when Android stops a player that paused in the
 * background, the screen waits at the position where it paused. Like ON_STOP, it never saves from
 * an idle player, whose position after a failure may not be where the video was.
 */
@Composable
private fun FollowPlayback(player: Player?, playbackId: String?, onSave: (Long) -> Unit) {
    val save by rememberUpdatedState(onSave)
    DisposableEffect(player, playbackId) {
        if (player == null || playbackId == null) return@DisposableEffect onDispose {}
        fun follow() {
            if (player.currentMediaItem?.mediaId != playbackId) return
            val state = player.playbackState
            if (
                state != Player.STATE_IDLE && (!player.playWhenReady || state == Player.STATE_ENDED)
            ) {
                save(resumePosition(player))
            }
        }
        val listener =
            object : Player.Listener {
                override fun onEvents(player: Player, events: Player.Events) {
                    follow()
                }
            }
        follow()
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }
}

/**
 * When the screen stops, unless the activity is only changing configurations, hands [onSave] the
 * position to keep in the saved state. An idle player failed or never loaded, so its position may
 * not be where the video was: the position its playback started from stays saved instead. Whether a
 * playback that hasn't played pauses is the connection's rule, which MainActivity's onStop runs.
 */
@Composable
private fun SaveOnStop(player: Player?, playbackId: String?, onSave: (Long) -> Unit) {
    val activity = LocalActivity.current
    val save by rememberUpdatedState(onSave)
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        val changing = activity?.isChangingConfigurations == true
        val current = player?.takeIf { it.currentMediaItem?.mediaId == playbackId }
        if (!changing && current != null && current.playbackState != Player.STATE_IDLE) {
            save(resumePosition(current))
        }
    }
}

/**
 * What the video area shows: the [failure] if there is one, the play button at [waitingAtMs] while
 * [waiting] after the session was gone, or else the [player].
 */
private fun videoAreaContent(
    failure: PlaybackFailure?,
    waiting: Boolean,
    waitingAtMs: Long?,
    player: Player?,
): VideoAreaContent =
    when {
        failure != null -> VideoAreaContent.Failed(failure)
        waiting -> VideoAreaContent.Waiting(waitingAtMs)
        else -> VideoAreaContent.Playing(player)
    }

/** The [player]'s position while it plays this screen's [playbackId], or null. */
private fun playingAt(player: Player?, playbackId: String?): Long? =
    player?.takeIf { it.currentMediaItem?.mediaId == playbackId }?.let(::resumePosition)

/**
 * Where the screen stands while it is [waiting] for play, from the database's stored position,
 * collected from [positions] only while it waits, so its updates never redraw a playing screen, and
 * the screen's own [savedPositionMs], or C.TIME_UNSET, as [waitingPosition] decides. While it
 * doesn't wait, it stands at its own position.
 */
@Composable
private fun waitingPositionWhile(
    waiting: Boolean,
    positions: Flow<StoredPosition>,
    savedPositionMs: Long,
): WaitingPosition {
    val source =
        remember(waiting, positions) {
            if (waiting) positions else flowOf(StoredPosition.Unknown)
        }
    val stored by source.collectAsStateWithLifecycle(StoredPosition.Unknown)
    val screenPositionMs = savedPositionMs.takeIf { it != C.TIME_UNSET }
    return if (waiting) {
        waitingPosition(stored, screenPositionMs)
    } else {
        WaitingPosition(screenPositionMs, screenPositionMs)
    }
}

/** Where playback goes on from: the position, or the live edge for a live stream. */
private fun resumePosition(player: Player): Long =
    if (player.isCurrentMediaItemLive) C.TIME_UNSET else player.currentPosition

/**
 * The ViewModel for [videoId], from the current ViewModelStoreOwner's default factory, which is
 * Hilt's. Hilt's creation callback hands the ID to the ViewModel's assisted factory.
 */
@Composable
private fun playerViewModel(videoId: VideoId): PlayerViewModel {
    val owner = checkNotNull(LocalViewModelStoreOwner.current) { "No ViewModelStoreOwner" }
    val defaults =
        (owner as? HasDefaultViewModelProviderFactory)?.defaultViewModelCreationExtras
            ?: CreationExtras.Empty
    return viewModel(
        viewModelStoreOwner = owner,
        extras =
            defaults.withCreationCallback<PlayerViewModel.Factory> { factory ->
                factory.create(PlayerArgs(videoId))
            },
    )
}
