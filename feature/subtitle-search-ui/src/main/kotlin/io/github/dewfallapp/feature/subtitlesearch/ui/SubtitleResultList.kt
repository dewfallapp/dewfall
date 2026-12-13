package io.github.dewfallapp.feature.subtitlesearch.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import io.github.dewfallapp.core.designsystem.R as DesignR
import io.github.dewfallapp.core.designsystem.theme.DewfallSpacing
import io.github.dewfallapp.core.model.DownloadStatus
import io.github.dewfallapp.core.model.SubtitleMoment
import io.github.dewfallapp.core.model.SubtitleSearchVideo
import io.github.dewfallapp.core.model.TimeAgo
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.core.model.VideoKind
import io.github.dewfallapp.core.ui.DownloadStatusControl
import io.github.dewfallapp.core.ui.KeptBadge
import io.github.dewfallapp.core.ui.VideoRowItem
import io.github.dewfallapp.feature.subtitlesearch.logic.ClockTime
import io.github.dewfallapp.feature.subtitlesearch.logic.SubtitleResultsArea
import io.github.dewfallapp.feature.subtitlesearch.logic.SubtitleSearchState
import io.github.dewfallapp.feature.subtitlesearch.logic.clockTime
import io.github.dewfallapp.feature.subtitlesearch.logic.highlights
import io.github.dewfallapp.feature.subtitlesearch.logic.momentCount
import io.github.dewfallapp.feature.subtitlesearch.logic.watchedAgo
import java.time.ZoneId
import kotlin.time.Duration
import kotlin.time.Instant

/** The lazy list's key for the count lines. A card's key is its video's ID. */
private const val COUNT_KEY = "count"

/** The smallest height of something to tap, as the design system asks. */
private val MinTouchTarget = 48.dp

/**
 * What a search found: the count line, and the "more matched" line when the search says so, then
 * one card per video, in the search's order. The count lines come first, so a screen reader hears
 * them before the first card. A card's row calls [onOpenVideo], and a moment calls [onOpenMoment]
 * with its video and its start.
 */
@Composable
internal fun ResultList(
    results: SubtitleResultsArea.Results,
    state: SubtitleSearchState,
    now: Instant,
    zone: ZoneId,
    onOpenVideo: (VideoId) -> Unit,
    onOpenMoment: (VideoId, Duration) -> Unit,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding =
            PaddingValues(horizontal = DewfallSpacing.margin, vertical = DewfallSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(DewfallSpacing.md),
    ) {
        item(key = COUNT_KEY) { CountLines(results) }
        items(items = results.videos, key = { it.videoId.value }) { video ->
            VideoCard(
                video = video,
                status = state.downloadOf(video.videoId),
                kept = video.videoId in state.keptIds,
                now = now,
                zone = zone,
                onOpen = { onOpenVideo(video.videoId) },
                onOpenMoment = { onOpenMoment(video.videoId, it) },
            )
        }
    }
}

/** "6 moments in 3 videos", and under it the "more matched" line when [results] has more. */
@Composable
private fun CountLines(results: SubtitleResultsArea.Results, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(horizontal = DewfallSpacing.md),
        verticalArrangement = Arrangement.spacedBy(DewfallSpacing.xs),
    ) {
        val moments = results.momentCount
        val videos = results.videos.size
        Text(
            text =
                stringResource(
                    R.string.subtitle_search_count,
                    pluralStringResource(R.plurals.subtitle_search_moments, moments, moments),
                    pluralStringResource(R.plurals.subtitle_search_videos, videos, videos),
                ),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (results.hasMore) {
            Text(
                text = stringResource(R.string.subtitle_search_more),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * One video's card, as in the SubResults frame: the video's row, which opens the video, then its
 * moments. The row shows the saved thumbnail of a finished download before the links, so the card
 * shows its thumbnail offline, and "Kept", when the video was watched, and the downloaded glyph, or
 * "Not downloaded". A moment calls [onOpenMoment] with its start.
 */
@Composable
private fun VideoCard(
    video: SubtitleSearchVideo,
    status: DownloadStatus,
    kept: Boolean,
    now: Instant,
    zone: ZoneId,
    onOpen: () -> Unit,
    onOpenMoment: (Duration) -> Unit,
    modifier: Modifier = Modifier,
) {
    val openLabel = stringResource(R.string.subtitle_search_open_video)
    val downloaded = status as? DownloadStatus.Downloaded
    val watched = watchedText(watchedAgo(video.watchedAt, now, zone))
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(bottom = DewfallSpacing.sm),
    ) {
        VideoRowItem(
            title = video.title ?: stringResource(R.string.subtitle_search_untitled),
            channelName = video.channelName,
            duration = video.duration,
            kind = VideoKind.VIDEO,
            thumbnails = video.thumbnails,
            published = null,
            now = now,
            zone = zone,
            modifier =
                Modifier.clickable(onClickLabel = openLabel, onClick = onOpen)
                    .padding(horizontal = DewfallSpacing.sm),
            savedThumbnail = downloaded?.savedThumbnail,
            badges = if (kept) ({ KeptBadge() }) else null,
            statusWords = {
                MetaText(watched)
                if (downloaded == null) {
                    MetaText(stringResource(R.string.subtitle_search_not_downloaded))
                }
            },
            statusControl =
                if (downloaded != null) {
                    // A finished download's control is the check mark, which isn't a button.
                    { DownloadStatusControl(status = downloaded, onDownload = {}, onPause = {}) }
                } else {
                    null
                },
        )
        for (moment in video.moments) {
            MomentRow(moment, onOpen = { onOpenMoment(moment.start) })
        }
    }
}

/** A word of the meta line, as the video row writes its own. */
@Composable
private fun MetaText(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

/** "Watched today", "Watched yesterday", "Watched 4 days ago" and so on, by the calendar. */
@Composable
private fun watchedText(ago: TimeAgo): String =
    when (ago) {
        // A watched time counts as approximate, so it never comes in minutes or hours.
        is TimeAgo.Minutes,
        is TimeAgo.Hours,
        TimeAgo.Today -> stringResource(R.string.subtitle_search_watched_today)
        TimeAgo.Yesterday -> stringResource(R.string.subtitle_search_watched_yesterday)
        is TimeAgo.Days -> plural(R.plurals.subtitle_search_watched_days, ago.count)
        is TimeAgo.Weeks -> plural(R.plurals.subtitle_search_watched_weeks, ago.count)
        is TimeAgo.Months -> plural(R.plurals.subtitle_search_watched_months, ago.count)
        is TimeAgo.Years -> plural(R.plurals.subtitle_search_watched_years, ago.count)
    }

@Composable
private fun plural(id: Int, count: Long): String = pluralStringResource(id, count.toInt(), count)

/**
 * One moment: the play glyph and its start in a chip, as "03:12" or "1:02:03", and its whole line,
 * with the words that matched highlighted in `secondaryContainer`, `onSecondaryContainer` and
 * semibold, as in the SubResults frame. Its digits are tabular, so the lines of a card line up.
 * Tapping it calls [onOpen]. A screen reader hears it as one button: its time in words, then its
 * line, with the action "Play from here", and nothing for the glyph.
 */
@Composable
private fun MomentRow(moment: SubtitleMoment, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val time = clockTime(moment.start)
    val description = stringResource(R.string.subtitle_search_moment, spokenTime(time), moment.text)
    val playLabel = stringResource(R.string.subtitle_search_play_from_here)
    val timeStyle = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum")
    // The glyph is as tall as the time's line, so it scales with the font size.
    val glyphSize = with(LocalDensity.current) { timeStyle.lineHeight.toDp() }
    val highlight =
        SpanStyle(
            background = MaterialTheme.colorScheme.secondaryContainer,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            fontWeight = FontWeight.SemiBold,
        )
    val line = remember(moment, highlight) { highlighted(moment, highlight) }
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = MinTouchTarget)
                .clickable(onClickLabel = playLabel, role = Role.Button, onClick = onOpen)
                // A one-line moment sits in the middle of its touch target.
                .wrapContentHeight()
                .padding(horizontal = DewfallSpacing.md, vertical = DewfallSpacing.xs)
                .clearAndSetSemantics {
                    contentDescription = description
                    role = Role.Button
                    onClick(label = playLabel) {
                        onOpen()
                        true
                    }
                },
        horizontalArrangement = Arrangement.spacedBy(DewfallSpacing.md),
        verticalAlignment = Alignment.Top,
    ) {
        Row(
            modifier =
                Modifier.clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(horizontal = DewfallSpacing.sm, vertical = DewfallSpacing.xs),
            horizontalArrangement = Arrangement.spacedBy(DewfallSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // The row's cleared semantics hold its words, so the glyph needs none of its own.
            Icon(
                painter = painterResource(DesignR.drawable.ic_play_arrow),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(glyphSize),
            )
            // Tabular figures give every time of one length the same width, so the lines of a
            // card start in one column.
            Text(text = time.text, style = timeStyle, color = MaterialTheme.colorScheme.onSurface)
        }
        Text(
            text = line,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
    }
}

/** [moment]'s line with its matches in [style]. */
private fun highlighted(moment: SubtitleMoment, style: SpanStyle): AnnotatedString =
    buildAnnotatedString {
        append(moment.text)
        for (range in highlights(moment.text, moment.matches)) {
            addStyle(style, range.first, range.last + 1)
        }
    }

/** A moment's start in words, such as "3 minutes 12 seconds", each part left out when zero. */
@Composable
private fun spokenTime(time: ClockTime): String {
    val parts = buildList {
        if (time.hours > 0) {
            add(
                pluralStringResource(
                    R.plurals.subtitle_search_spoken_hours,
                    time.hours.toInt(),
                    time.hours,
                ),
            )
        }
        if (time.minutes > 0) {
            add(
                pluralStringResource(
                    R.plurals.subtitle_search_spoken_minutes,
                    time.minutes,
                    time.minutes,
                ),
            )
        }
        if (time.seconds > 0 || isEmpty()) {
            add(
                pluralStringResource(
                    R.plurals.subtitle_search_spoken_seconds,
                    time.seconds,
                    time.seconds,
                ),
            )
        }
    }
    return when (parts.size) {
        1 -> parts[0]
        2 -> stringResource(R.string.subtitle_search_spoken_two, parts[0], parts[1])
        else -> stringResource(R.string.subtitle_search_spoken_three, parts[0], parts[1], parts[2])
    }
}
