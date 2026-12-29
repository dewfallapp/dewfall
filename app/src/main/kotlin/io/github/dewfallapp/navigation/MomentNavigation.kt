package io.github.dewfallapp.navigation

import androidx.navigation3.runtime.NavKey
import io.github.dewfallapp.core.model.SubtitleMoment
import io.github.dewfallapp.core.model.VideoId
import java.util.UUID
import kotlin.time.Duration

// What a subtitle search result opens, next to BackStack.kt's other functions.

/**
 * Opens the video screen for [videoId] at [startAt] from the screen of [from], Search subtitles or
 * the saved subtitles screen, only while that screen is on top. Search subtitles opens a moment
 * after a check, so the user may have left by then, and a second tap opens nothing.
 */
internal fun MutableList<NavKey>.openMoment(from: NavKey, videoId: VideoId, startAt: Duration) {
    if (lastOrNull() == from) openVideo(videoId, startAt)
}

/**
 * Opens the saved subtitles around [moment] of the video with [videoId] from the screen of [from],
 * Search subtitles, only while that screen is on top. The key takes the moment's ID, start and
 * matched places, and none of its text.
 */
internal fun MutableList<NavKey>.openSubtitleText(
    from: NavKey,
    videoId: VideoId,
    moment: SubtitleMoment,
) {
    if (lastOrNull() != from) return
    add(
        SubtitleTextKey(
            videoId = videoId,
            lineId = moment.lineId,
            startAtMs = moment.start.inWholeMilliseconds,
            matches = moment.matches.flatMap { listOf(it.first, it.last) },
            entryId = UUID.randomUUID().toString(),
        ),
    )
}
