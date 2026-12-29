package io.github.dewfallapp.feature.player.ui

import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

private const val MOMENT_MS = 15_000L
private const val LENGTH_MS = 30_000L

/** The playback that the mini player already holds. */
private const val HELD = "held"

/** The playback that the screen starts by itself. */
private const val OWN = "own"

/** Records the play and seek commands that a [ScreenPlayback] sends to the [player]. */
private class RecordingPlayer(
    private val playbackId: String,
    var lengthMs: Long = LENGTH_MS,
    private val live: Boolean = false,
) {
    val commands = mutableListOf<String>()

    /** Answers only what [ScreenPlayback] asks for, and fails on every other call. */
    val player =
        Proxy.newProxyInstance(Player::class.java.classLoader, arrayOf(Player::class.java)) {
            _,
            method,
            arguments ->
            when (method.name) {
                "getCurrentMediaItem" -> MediaItem.Builder().setMediaId(playbackId).build()
                "isCurrentMediaItemLive" -> live
                "getDuration" -> lengthMs
                "play" -> {
                    commands += "play"
                    null
                }
                "seekTo" -> {
                    commands += "seekTo ${arguments.single()}"
                    null
                }
                else -> error("Unexpected call: ${method.name}")
            }
        } as Player
}

class ScreenPlaybackTest {
    private val starts = mutableListOf<Long>()

    private fun screen(startAtMs: Long? = MOMENT_MS) =
        ScreenPlayback(
            startAtMs = startAtMs,
            startPlayback = {
                starts += it
                OWN
            },
            startedState = mutableStateOf(false),
            playbackIdState = mutableStateOf(null),
            positionState = mutableLongStateOf(C.TIME_UNSET),
            moment = PendingMoment(mutableStateOf(false), mutableStateOf(false)),
        )

    @Test
    fun `a first opening starts at the moment and needs no seek`() {
        val screen = screen()
        val own = RecordingPlayer(OWN)

        screen.open()
        screen.reachMoment(own.player, failed = false)

        assertEquals(listOf(MOMENT_MS), starts)
        assertEquals(emptyList(), own.commands)
        assertNull(screen.momentMs)
    }

    @Test
    fun `an opening without a moment starts where the service resumes the video`() {
        val screen = screen(startAtMs = null)

        screen.open()

        assertEquals(listOf(C.TIME_UNSET), starts)
        assertNull(screen.momentMs)
    }

    @Test
    fun `a held playback plays before it seeks and seeks once`() {
        val screen = screen()
        val held = RecordingPlayer(HELD)

        screen.goOnAtMoment(HELD, held.player)
        screen.reachMoment(held.player, failed = false)

        assertEquals(listOf("play", "seekTo $MOMENT_MS"), held.commands)
        assertEquals(emptyList(), starts)
        assertNull(screen.momentMs)
    }

    @Test
    fun `a held playback that still loads seeks once its length is known`() {
        val screen = screen()
        val held = RecordingPlayer(HELD, lengthMs = C.TIME_UNSET)

        screen.goOnAtMoment(HELD, held.player)
        assertEquals(listOf("play"), held.commands)
        assertEquals(MOMENT_MS, screen.momentMs)

        held.lengthMs = LENGTH_MS
        screen.reachMoment(held.player, failed = false)

        assertEquals(listOf("play", "seekTo $MOMENT_MS"), held.commands)
    }

    @Test
    fun `a held live stream plays on without a seek`() {
        val screen = screen()
        val held = RecordingPlayer(HELD, live = true)

        screen.goOnAtMoment(HELD, held.player)

        assertEquals(listOf("play"), held.commands)
        assertNull(screen.momentMs)
    }

    @Test
    fun `another playback in the player leaves the moment pending`() {
        val screen = screen()
        val other = RecordingPlayer(HELD)

        screen.open()
        screen.reachMoment(other.player, failed = false)

        assertEquals(emptyList(), other.commands)
        assertEquals(MOMENT_MS, screen.momentMs)
    }

    @Test
    fun `a failure keeps the moment and a new start there needs no seek`() {
        val screen = screen()
        val held = RecordingPlayer(HELD, lengthMs = C.TIME_UNSET)
        screen.goOnAtMoment(HELD, held.player)
        screen.reachMoment(held.player, failed = true)
        assertEquals(MOMENT_MS, screen.momentMs)

        screen.start(MOMENT_MS)
        val own = RecordingPlayer(OWN)
        screen.reachMoment(own.player, failed = false)

        assertEquals(emptyList(), own.commands)
        assertNull(screen.momentMs)
    }

    @Test
    fun `the details' try again records a new playback that needs no seek`() {
        val screen = screen()
        val held = RecordingPlayer(HELD, lengthMs = C.TIME_UNSET)
        screen.goOnAtMoment(HELD, held.player)

        screen.record(OWN, MOMENT_MS)
        val own = RecordingPlayer(OWN)
        screen.reachMoment(own.player, failed = false)

        assertEquals(emptyList(), own.commands)
        assertNull(screen.momentMs)
    }
}
