package io.github.dewfallapp.feature.player.logic

import io.github.dewfallapp.core.model.ChannelId
import io.github.dewfallapp.core.model.PublishedTime
import io.github.dewfallapp.core.model.Thumbnail
import io.github.dewfallapp.core.model.VideoDetails
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.core.model.YouTubeError
import io.github.dewfallapp.core.model.YouTubeResult
import io.github.dewfallapp.core.mvi.Next
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

private val PUBLISHED = PublishedTime(Instant.parse("2026-11-19T08:00:00Z"), isApproximate = false)

/** Every size of the channel's picture, made up. The page keeps all of them for the row. */
private val AVATARS =
    listOf(
        Thumbnail("https://images.example.invalid/larkspur-88.jpg", width = 88, height = 88),
        Thumbnail("https://images.example.invalid/larkspur-176.jpg", width = 176, height = 176),
    )

private fun details(isLive: Boolean = false) =
    VideoDetails(
        id = VideoId("aqz-KE-bpKQ"),
        title = "How reading rooms were lit before electric lamps",
        channelId = ChannelId("UCLA_DiR1FfKNvjuUpBHmylQ"),
        channelName = "Larkspur Lectures",
        channelAvatars = AVATARS,
        description = "A walk through four reading rooms.\nRecorded on location.",
        duration = 74.minutes,
        published = PUBLISHED,
        thumbnails = emptyList(),
        isLive = isLive,
    )

private val PAGE =
    VideoPage(
        title = "How reading rooms were lit before electric lamps",
        channelId = ChannelId("UCLA_DiR1FfKNvjuUpBHmylQ"),
        channelName = "Larkspur Lectures",
        channelAvatars = AVATARS,
        description = "A walk through four reading rooms.\nRecorded on location.",
        published = PUBLISHED,
        isLive = false,
    )

class PlayerReducerTest {
    private fun reduce(state: PlayerState, intent: PlayerIntent): PlayerState {
        val next = PlayerReducer.reduce(state, intent)
        assertEquals(Next(next.state), next)
        return next.state
    }

    private fun PlayerState.after(vararg intents: PlayerIntent): PlayerState =
        intents.fold(this) { state, intent -> reduce(state, intent) }

    private fun finished(number: Long, result: YouTubeResult<VideoDetails>) =
        PlayerIntent.DetailsFinished(number, result)

    private fun failedWith(error: YouTubeError) =
        PlayerState().after(PlayerIntent.Load, finished(1, YouTubeResult.Failure(error)))

    @Test
    fun `the screen starts loading, before any request`() {
        assertEquals(DetailsArea.Loading(number = 0), PlayerState().details)
    }

    @Test
    fun `Load starts request 1, once`() {
        assertEquals(DetailsArea.Loading(1), PlayerState().after(PlayerIntent.Load).details)
        assertEquals(
            DetailsArea.Loading(1),
            PlayerState().after(PlayerIntent.Load, PlayerIntent.Load).details,
        )
    }

    @Test
    fun `the answer to the running request shows the page`() {
        val state =
            PlayerState().after(PlayerIntent.Load, finished(1, YouTubeResult.Success(details())))

        assertEquals(DetailsArea.Shown(PAGE), state.details)
    }

    @Test
    fun `a live stream's page says it is live`() {
        val state =
            PlayerState()
                .after(
                    PlayerIntent.Load,
                    finished(1, YouTubeResult.Success(details(isLive = true))),
                )

        assertEquals(DetailsArea.Shown(PAGE.copy(isLive = true)), state.details)
    }

    @Test
    fun `a failure keeps its error`() {
        assertEquals(
            DetailsArea.Failed(1, YouTubeError.PRIVATE),
            failedWith(YouTubeError.PRIVATE).details,
        )
    }

    @Test
    fun `an answer before Load, or for another request, changes nothing`() {
        val success = YouTubeResult.Success(details())

        assertEquals(PlayerState(), PlayerState().after(finished(0, success)))
        assertEquals(PlayerState(), PlayerState().after(finished(1, success)))
        assertEquals(
            DetailsArea.Loading(1),
            PlayerState().after(PlayerIntent.Load, finished(2, success)).details,
        )
    }

    @Test
    fun `Try again after a failure that offers it starts the next request`() {
        for (error in listOf(YouTubeError.NETWORK, YouTubeError.BLOCKED, YouTubeError.BROKEN)) {
            assertEquals(
                DetailsArea.Loading(2),
                failedWith(error).after(PlayerIntent.TryAgain).details,
                error.name,
            )
        }
    }

    @Test
    fun `Try again after a failure that doesn't offer it changes nothing`() {
        val failed = failedWith(YouTubeError.PRIVATE)

        assertEquals(failed, failed.after(PlayerIntent.TryAgain))
    }

    @Test
    fun `Try again while loading or showing the page changes nothing`() {
        val loading = PlayerState().after(PlayerIntent.Load)
        val shown = loading.after(finished(1, YouTubeResult.Success(details())))

        assertEquals(loading, loading.after(PlayerIntent.TryAgain))
        assertEquals(shown, shown.after(PlayerIntent.TryAgain))
    }

    @Test
    fun `the failed request's late answer is dropped after Try again`() {
        val retrying = failedWith(YouTubeError.NETWORK).after(PlayerIntent.TryAgain)

        val state = retrying.after(finished(1, YouTubeResult.Success(details())))

        assertEquals(DetailsArea.Loading(2), state.details)
        assertEquals(
            DetailsArea.Shown(PAGE),
            state.after(finished(2, YouTubeResult.Success(details()))).details,
        )
    }

    @Test
    fun `a second failure keeps the new request's number`() {
        val state =
            failedWith(YouTubeError.NETWORK)
                .after(
                    PlayerIntent.TryAgain,
                    finished(2, YouTubeResult.Failure(YouTubeError.BLOCKED)),
                )

        assertEquals(DetailsArea.Failed(2, YouTubeError.BLOCKED), state.details)
    }

    @Test
    fun `the screen starts out of fullscreen`() {
        assertEquals(false, PlayerState().fullscreen)
    }

    @Test
    fun `the fullscreen intents turn fullscreen on and off`() {
        val entered = PlayerReducer.reduce(PlayerState(), PlayerIntent.EnterFullscreen)
        assertEquals(Next(PlayerState(fullscreen = true)), entered)

        val left = PlayerReducer.reduce(entered.state, PlayerIntent.ExitFullscreen)
        assertEquals(Next(PlayerState(fullscreen = false)), left)
    }

    @Test
    fun `the fullscreen intents leave the details alone`() {
        val shown = PlayerState(details = DetailsArea.Shown(PAGE))

        val entered = PlayerReducer.reduce(shown, PlayerIntent.EnterFullscreen).state
        assertEquals(shown.details, entered.details)
        assertEquals(
            shown.details,
            PlayerReducer.reduce(entered, PlayerIntent.ExitFullscreen).state.details,
        )
    }

    @Test
    fun `the database's answer sets whether the video is watched`() {
        val shown = PlayerState(details = DetailsArea.Shown(PAGE))

        assertEquals(
            Next(shown.copy(saved = SavedWatch.Known(watched = false))),
            PlayerReducer.reduce(shown, PlayerIntent.WatchStateChanged(watched = false)),
        )
        assertEquals(
            Next(shown.copy(saved = SavedWatch.Known(watched = true))),
            PlayerReducer.reduce(shown, PlayerIntent.WatchStateChanged(watched = true)),
        )
    }

    @Test
    fun `a later answer replaces the earlier one`() {
        val known = PlayerState(saved = SavedWatch.Known(watched = true))

        assertEquals(
            SavedWatch.Known(watched = false),
            PlayerReducer.reduce(known, PlayerIntent.WatchStateChanged(watched = false))
                .state
                .saved,
        )
    }

    @Test
    fun `a database that can't be read is unreadable`() {
        assertEquals(
            Next(PlayerState(saved = SavedWatch.Unreadable)),
            PlayerReducer.reduce(PlayerState(), PlayerIntent.WatchStateUnreadable),
        )
    }

    @Test
    fun `the chip's taps change nothing until the database answers`() {
        val known = PlayerState(saved = SavedWatch.Known(watched = false))

        assertEquals(Next(known), PlayerReducer.reduce(known, PlayerIntent.MarkWatched))
        assertEquals(Next(known), PlayerReducer.reduce(known, PlayerIntent.MarkUnwatched))
    }

    @Test
    fun `the database's answer sets whether the video is kept, and leaves the rest`() {
        val shown =
            PlayerState(
                details = DetailsArea.Shown(PAGE),
                saved = SavedWatch.Known(watched = true),
                download = DownloadChip.Waiting(downloadNow = false),
            )

        val kept = reduce(shown, PlayerIntent.KeptChanged(kept = true))
        assertEquals(shown.copy(kept = SavedKeep.Known(kept = true)), kept)
        assertEquals(
            shown.copy(kept = SavedKeep.Known(kept = false)),
            reduce(kept, PlayerIntent.KeptChanged(kept = false)),
        )
    }

    @Test
    fun `a Keep mark that can't be read is unreadable, and leaves the rest`() {
        val state =
            PlayerState(
                details = DetailsArea.Shown(PAGE),
                saved = SavedWatch.Known(watched = false),
                kept = SavedKeep.Known(kept = true),
                download = DownloadChip.Waiting(downloadNow = false),
            )

        assertEquals(
            state.copy(kept = SavedKeep.Unreadable),
            reduce(state, PlayerIntent.KeptUnreadable),
        )
    }

    @Test
    fun `the Keep chip's taps change nothing until the database answers`() {
        val notKept =
            PlayerState(details = DetailsArea.Shown(PAGE), kept = SavedKeep.Known(kept = false))
        val kept = notKept.copy(kept = SavedKeep.Known(kept = true))

        assertEquals(Next(notKept), PlayerReducer.reduce(notKept, PlayerIntent.Keep))
        assertEquals(Next(kept), PlayerReducer.reduce(kept, PlayerIntent.ClearKeep))
    }

    @Test
    fun `the database's answer sets the download chip, and a later one replaces it`() {
        val shown = PlayerState(details = DetailsArea.Shown(PAGE))

        val waiting =
            reduce(shown, PlayerIntent.DownloadChanged(DownloadChip.Waiting(downloadNow = false)))
        assertEquals(shown.copy(download = DownloadChip.Waiting(downloadNow = false)), waiting)
        assertEquals(
            DownloadChip.Downloading(percent = 42),
            reduce(waiting, PlayerIntent.DownloadChanged(DownloadChip.Downloading(42))).download,
        )
    }

    @Test
    fun `a download that can't be read hides the chip and leaves the rest`() {
        val state =
            PlayerState(
                details = DetailsArea.Shown(PAGE),
                saved = SavedWatch.Known(watched = true),
                download = DownloadChip.Waiting(downloadNow = false),
            )

        assertEquals(state.copy(download = null), reduce(state, PlayerIntent.DownloadUnreadable))
    }

    @Test
    fun `the download chip's taps change nothing until the database answers`() {
        val state =
            PlayerState(
                details = DetailsArea.Shown(PAGE),
                download = DownloadChip.Downloading(percent = 10),
            )

        assertEquals(state, reduce(state, PlayerIntent.Download))
        assertEquals(state, reduce(state, PlayerIntent.PauseDownload))
    }
}
