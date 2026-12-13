package io.github.dewfallapp.feature.player.logic

import io.github.dewfallapp.core.model.PlaybackFailure
import io.github.dewfallapp.core.model.YouTubeError
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** C.TIME_UNSET, the length that the player reports before it knows one. */
private const val UNKNOWN = Long.MIN_VALUE + 1

class PlaybackTest {
    @Test
    fun `the first opening plays, a configuration change does nothing, and a lost session waits`() {
        assertEquals(
            StartAction.PLAY,
            startAction(started = false, playbackIdKnown = false, playsThisVideo = false),
        )
        assertEquals(
            StartAction.PLAY,
            startAction(started = false, playbackIdKnown = true, playsThisVideo = false),
        )
        assertEquals(
            StartAction.NOTHING,
            startAction(started = true, playbackIdKnown = true, playsThisVideo = false),
        )
        assertEquals(
            StartAction.WAIT_FOR_PLAY,
            startAction(started = true, playbackIdKnown = false, playsThisVideo = false),
        )
    }

    @Test
    fun `a first opening goes on with a playback that already plays the video`() {
        assertEquals(
            StartAction.GO_ON,
            startAction(started = false, playbackIdKnown = false, playsThisVideo = true),
        )
        assertEquals(
            StartAction.GO_ON,
            startAction(started = false, playbackIdKnown = true, playsThisVideo = true),
        )
    }

    @Test
    fun `a screen that started its own playback never goes on with another`() {
        assertEquals(
            StartAction.NOTHING,
            startAction(started = true, playbackIdKnown = true, playsThisVideo = true),
        )
        assertEquals(
            StartAction.WAIT_FOR_PLAY,
            startAction(started = true, playbackIdKnown = false, playsThisVideo = true),
        )
    }

    @Test
    fun `a first opening at a moment seeks the playback that already holds the video`() {
        for (known in listOf(false, true)) {
            assertEquals(
                StartAction.GO_ON_AT_MOMENT,
                startAction(
                    started = false,
                    playbackIdKnown = known,
                    playsThisVideo = true,
                    atMoment = true,
                    playbackFailed = false,
                ),
            )
        }
    }

    @Test
    fun `a first opening at a moment starts anew when that playback failed`() {
        for (known in listOf(false, true)) {
            assertEquals(
                StartAction.PLAY,
                startAction(
                    started = false,
                    playbackIdKnown = known,
                    playsThisVideo = true,
                    atMoment = true,
                    playbackFailed = true,
                ),
            )
        }
    }

    @Test
    fun `a first opening at a moment of a video the player doesn't hold starts it`() {
        for (known in listOf(false, true)) {
            for (failed in listOf(false, true)) {
                assertEquals(
                    StartAction.PLAY,
                    startAction(
                        started = false,
                        playbackIdKnown = known,
                        playsThisVideo = false,
                        atMoment = true,
                        playbackFailed = failed,
                    ),
                )
            }
        }
    }

    @Test
    fun `a first opening without a moment ignores whether the playback failed`() {
        assertEquals(
            StartAction.GO_ON,
            startAction(
                started = false,
                playbackIdKnown = true,
                playsThisVideo = true,
                atMoment = false,
                playbackFailed = true,
            ),
        )
        assertEquals(
            StartAction.PLAY,
            startAction(
                started = false,
                playbackIdKnown = true,
                playsThisVideo = false,
                atMoment = false,
                playbackFailed = true,
            ),
        )
    }

    @Test
    fun `once started the moment never applies again`() {
        for (plays in listOf(false, true)) {
            for (failed in listOf(false, true)) {
                assertEquals(
                    StartAction.NOTHING,
                    startAction(
                        started = true,
                        playbackIdKnown = true,
                        playsThisVideo = plays,
                        atMoment = true,
                        playbackFailed = failed,
                    ),
                )
                assertEquals(
                    StartAction.WAIT_FOR_PLAY,
                    startAction(
                        started = true,
                        playbackIdKnown = false,
                        playsThisVideo = plays,
                        atMoment = true,
                        playbackFailed = failed,
                    ),
                )
            }
        }
    }

    @Test
    fun `a moment seeks an item whose length is known`() {
        assertEquals(MomentSeek.SEEK, momentSeek(live = false, durationMs = 30_000, failed = false))
        assertEquals(MomentSeek.SEEK, momentSeek(live = false, durationMs = 0, failed = false))
    }

    @Test
    fun `a moment never seeks a live item`() {
        assertEquals(MomentSeek.SKIP, momentSeek(live = true, durationMs = UNKNOWN, failed = false))
        assertEquals(MomentSeek.SKIP, momentSeek(live = true, durationMs = 60_000, failed = false))
    }

    @Test
    fun `a moment waits while the item loads or after it failed`() {
        assertEquals(
            MomentSeek.WAIT,
            momentSeek(live = false, durationMs = UNKNOWN, failed = false),
        )
        assertEquals(MomentSeek.WAIT, momentSeek(live = false, durationMs = 30_000, failed = true))
        assertEquals(MomentSeek.WAIT, momentSeek(live = true, durationMs = UNKNOWN, failed = true))
    }

    @Test
    fun `a retry starts from a moment not sought yet`() {
        assertEquals(15_000L, retryFrom(pendingMomentMs = 15_000, playingMs = 2_000))
        assertEquals(15_000L, retryFrom(pendingMomentMs = 15_000, playingMs = null))
        assertEquals(2_000L, retryFrom(pendingMomentMs = null, playingMs = 2_000))
        assertNull(retryFrom(pendingMomentMs = null, playingMs = null))
    }

    @Test
    fun `a moment not reached yet survives a rotation and a failure`() {
        assertTrue(keepsMoment(started = true, playbackIdKnown = true, playbackFailed = false))
        assertTrue(keepsMoment(started = true, playbackIdKnown = false, playbackFailed = true))
        assertTrue(keepsMoment(started = true, playbackIdKnown = true, playbackFailed = true))
    }

    @Test
    fun `a moment not reached yet is dropped after process death`() {
        assertFalse(keepsMoment(started = true, playbackIdKnown = false, playbackFailed = false))
    }

    @Test
    fun `a screen that hasn't started keeps its moment for the start`() {
        assertTrue(keepsMoment(started = false, playbackIdKnown = false, playbackFailed = false))
    }

    @Test
    fun `a failure that the details already say shows once`() {
        val details = DetailsArea.Failed(1, YouTubeError.NETWORK)

        assertTrue(sharesFailure(details, PlaybackFailure.NETWORK))
        assertNull(videoAreaFailure(details, PlaybackFailure.NETWORK))
    }

    @Test
    fun `BROKEN and BLOCKED details share YOUTUBE's words`() {
        assertTrue(
            sharesFailure(DetailsArea.Failed(1, YouTubeError.BROKEN), PlaybackFailure.YOUTUBE),
        )
        assertTrue(
            sharesFailure(DetailsArea.Failed(1, YouTubeError.BLOCKED), PlaybackFailure.YOUTUBE),
        )
    }

    @Test
    fun `different failures, or a failure beside working details, show in the video area`() {
        val failed = DetailsArea.Failed(1, YouTubeError.NETWORK)

        assertFalse(sharesFailure(failed, PlaybackFailure.NOT_DECODABLE))
        assertEquals(
            PlaybackFailure.NOT_DECODABLE,
            videoAreaFailure(failed, PlaybackFailure.NOT_DECODABLE),
        )
        assertEquals(
            PlaybackFailure.OTHER,
            videoAreaFailure(DetailsArea.Loading(1), PlaybackFailure.OTHER),
        )
        assertFalse(sharesFailure(failed, null))
        assertNull(videoAreaFailure(failed, null))
    }

    @Test
    fun `times read like the frames`() {
        assertEquals("0:00", clockText(0))
        assertEquals("0:00", clockText(-5))
        assertEquals("0:59", clockText(59_999))
        assertEquals("18:24", clockText(1_104_000))
        assertEquals("59:59", clockText(3_599_000))
        assertEquals("1:00:00", clockText(3_600_000))
        assertEquals("1:14:02", clockText(4_442_000))
    }
}
