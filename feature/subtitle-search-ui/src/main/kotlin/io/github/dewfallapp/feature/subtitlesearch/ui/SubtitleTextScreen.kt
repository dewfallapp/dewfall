package io.github.dewfallapp.feature.subtitlesearch.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextDirection
import io.github.dewfallapp.core.designsystem.R as DesignR
import io.github.dewfallapp.core.designsystem.component.MetaBadge
import io.github.dewfallapp.core.designsystem.theme.DewfallSpacing
import io.github.dewfallapp.core.designsystem.theme.ReadableWidth
import io.github.dewfallapp.core.model.SubtitleExcerpt
import io.github.dewfallapp.core.model.SubtitleExcerptLine
import io.github.dewfallapp.core.model.TimeAgo
import io.github.dewfallapp.feature.subtitlesearch.logic.SubtitleTextContent
import io.github.dewfallapp.feature.subtitlesearch.logic.SubtitleTextState
import io.github.dewfallapp.feature.subtitlesearch.logic.clockTime
import io.github.dewfallapp.feature.subtitlesearch.logic.watchedAgo
import java.time.ZoneId
import kotlin.time.Duration
import kotlin.time.Instant

/**
 * The saved subtitles screen, as in the SubOffline frame: the back arrow and the title, with
 * "Offline" while the phone has no network, a card that says why the screen shows, the video's
 * saved details, and the saved lines around the match. It is stateless: it shows [state], and when
 * the video was watched, counted from [now] in [zone]. It reports "Play from", which it adds to the
 * frame while the phone has a network, through [onPlay], and the back arrow through [onBack].
 *
 * Its background fills the window behind the system bars. Its content sits in one centered column
 * at most ReadableWidth wide, inside the safe drawing area, so nothing is under the system bars,
 * the display cutout or the mini player.
 */
@Composable
internal fun SubtitleTextScreen(
    state: SubtitleTextState,
    now: Instant,
    zone: ZoneId,
    onPlay: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(modifier = Modifier.widthIn(max = ReadableWidth).fillMaxWidth()) {
                TopBar(offline = state.hasNetwork == false, onBack = onBack)
                Content(
                    state = state,
                    now = now,
                    zone = zone,
                    onPlay = onPlay,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** The back arrow, then the title and, under it while [offline], "Offline", as one node. */
@Composable
private fun TopBar(offline: Boolean, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .padding(start = DewfallSpacing.xs, end = DewfallSpacing.margin)
                .padding(vertical = DewfallSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(
                painter = painterResource(DesignR.drawable.ic_arrow_back),
                contentDescription = stringResource(R.string.subtitle_search_back),
                tint = MaterialTheme.colorScheme.onSurface,
            )
        }
        Column(
            modifier =
                Modifier.weight(1f).padding(start = DewfallSpacing.xs).semantics(
                    mergeDescendants = true,
                ) {},
        ) {
            Text(
                text = stringResource(R.string.subtitle_text_title),
                style = MaterialTheme.typography.headlineSmall,
            )
            if (offline) {
                Text(
                    text = stringResource(R.string.subtitle_text_offline),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** What the area under the top bar shows: nothing while the phone hasn't answered. */
@Composable
private fun Content(
    state: SubtitleTextState,
    now: Instant,
    zone: ZoneId,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (val content = state.content) {
        SubtitleTextContent.Loading -> Unit
        is SubtitleTextContent.Lines -> {
            Excerpt(
                excerpt = content.excerpt,
                state = state,
                now = now,
                zone = zone,
                onPlay = onPlay,
                modifier = modifier,
            )
        }
        SubtitleTextContent.Gone -> {
            Message(
                glyph = DesignR.drawable.ic_subtitles,
                glyphDescription = stringResource(R.string.subtitle_text_gone_icon),
                title = stringResource(R.string.subtitle_text_gone_title),
                body = stringResource(R.string.subtitle_text_gone_body),
                modifier = modifier,
            ) {
                if (state.hasNetwork == true) PlayButton(state.start, onPlay)
            }
        }
        SubtitleTextContent.Failed -> {
            Message(
                glyph = DesignR.drawable.ic_error,
                glyphDescription = stringResource(R.string.subtitle_text_failed_icon),
                glyphTint = MaterialTheme.colorScheme.error,
                title = stringResource(R.string.subtitle_text_failed_title),
                body = stringResource(R.string.subtitle_search_failed_body),
                modifier = modifier,
            ) {
                if (state.hasNetwork == true) PlayButton(state.start, onPlay)
            }
        }
    }
}

/** The card, the video's details and the lines of [excerpt], which scroll together. */
@Composable
private fun Excerpt(
    excerpt: SubtitleExcerpt,
    state: SubtitleTextState,
    now: Instant,
    zone: ZoneId,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = DewfallSpacing.margin, vertical = DewfallSpacing.sm),
        verticalArrangement = Arrangement.spacedBy(DewfallSpacing.sm),
    ) {
        if (state.hasNetwork != null) {
            ReasonCard(hasNetwork = state.hasNetwork == true, start = state.start, onPlay = onPlay)
        }
        Details(
            excerpt = excerpt,
            now = now,
            zone = zone,
            modifier = Modifier.padding(top = DewfallSpacing.md),
        )
        Lines(lines = excerpt.lines, lineId = state.lineId, matches = state.matches)
    }
}

/**
 * Why the screen shows: the offline words and glyph without a network, or, with one, words that
 * don't say offline and "Play from". A screen reader hears the words again when they change.
 */
@Composable
private fun ReasonCard(
    hasNetwork: Boolean,
    start: Duration,
    onPlay: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val time = clockTime(start).text
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(DewfallSpacing.md),
        verticalArrangement = Arrangement.spacedBy(DewfallSpacing.sm),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(DewfallSpacing.sm)) {
            if (!hasNetwork) {
                // The words next to it say "You're offline", so it has no description of its own.
                Icon(
                    painter = painterResource(DesignR.drawable.ic_wifi_off),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text =
                    if (hasNetwork) {
                        stringResource(R.string.subtitle_text_card, time)
                    } else {
                        stringResource(R.string.subtitle_text_card_offline, time)
                    },
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        if (hasNetwork) PlayButton(start, onPlay, Modifier.align(Alignment.End))
    }
}

/** "Play from 12:30", which a screen reader hears as "Play from 12 minutes 30 seconds". */
@Composable
private fun PlayButton(start: Duration, onPlay: () -> Unit, modifier: Modifier = Modifier) {
    val time = clockTime(start)
    val description = stringResource(R.string.subtitle_text_play_from, spokenTime(time))
    FilledTonalButton(
        onClick = onPlay,
        modifier = modifier,
        contentPadding = ButtonDefaults.ButtonWithIconContentPadding,
    ) {
        // The glyph sits next to its word, so it has no content description of its own.
        Icon(
            painter = painterResource(DesignR.drawable.ic_play_arrow),
            contentDescription = null,
            modifier = Modifier.size(ButtonDefaults.IconSize),
        )
        Text(
            text = stringResource(R.string.subtitle_text_play_from, time.text),
            modifier =
                Modifier.padding(start = ButtonDefaults.IconSpacing).clearAndSetSemantics {
                    contentDescription = description
                },
        )
    }
}

/**
 * The video's title, and under it the "Watched" badge, the channel and when the video was marked
 * watched. What isn't saved is left out, and a video no longer marked watched has no badge.
 */
@Composable
private fun Details(
    excerpt: SubtitleExcerpt,
    now: Instant,
    zone: ZoneId,
    modifier: Modifier = Modifier,
) {
    val ago = excerpt.watchedAt?.let { watchedAgo(it, now, zone) }
    val words = detailWords(excerpt.channelName, ago)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(DewfallSpacing.xs),
    ) {
        Text(
            text = excerpt.title ?: stringResource(R.string.subtitle_search_untitled),
            style = MaterialTheme.typography.titleLarge.inOwnDirection(),
            modifier = Modifier.fillMaxWidth().semantics { heading() },
        )
        if (words != null) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(DewfallSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(DewfallSpacing.xs),
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                if (ago != null) {
                    MetaBadge(
                        text = stringResource(R.string.subtitle_text_watched),
                        icon = painterResource(DesignR.drawable.ic_done_all),
                    )
                }
                Text(
                    text = words,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** "Orbit Hour, watched 4 days ago", either part alone when the other is missing, or null. */
@Composable
private fun detailWords(channelName: String?, ago: TimeAgo?): String? =
    when {
        ago == null -> channelName
        channelName == null -> watchedText(ago)
        else -> channelWatchedText(channelName, ago)
    }

/**
 * The saved lines, each with its start. The line with [lineId] stands out by its background and has
 * the words at [matches] highlighted.
 */
@Composable
private fun Lines(
    lines: List<SubtitleExcerptLine>,
    lineId: Long,
    matches: List<IntRange>,
    modifier: Modifier = Modifier,
) {
    // Tabular figures give every time of one length the same width, so a column as wide as the
    // longest time lines up the text of every line, also across an hour.
    val widest = lines.map { clockTime(it.start).text }.maxByOrNull { it.length }.orEmpty()
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(DewfallSpacing.sm),
    ) {
        for (line in lines) {
            val matching = line.lineId == lineId
            Line(line = line, matches = matches.takeIf { matching }, widestTime = widest)
        }
    }
}

/**
 * One line, which isn't a button. The match has its [matches], and the others null. A screen reader
 * hears it as one item: its time in words, then its text, after "Matching line" for the match.
 */
@Composable
private fun Line(
    line: SubtitleExcerptLine,
    matches: List<IntRange>?,
    widestTime: String,
    modifier: Modifier = Modifier,
) {
    val time = clockTime(line.start)
    val spoken = stringResource(R.string.subtitle_search_moment, spokenTime(time), line.text)
    val matching = stringResource(R.string.subtitle_text_matching_line, spoken)
    val colors = MaterialTheme.colorScheme
    val background =
        if (matches != null) {
            Modifier.clip(MaterialTheme.shapes.medium).background(colors.surfaceContainerHigh)
        } else {
            Modifier
        }
    val color = if (matches != null) colors.onSurface else colors.onSurfaceVariant
    val timeStyle = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum")
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .then(background)
                .padding(horizontal = DewfallSpacing.sm, vertical = DewfallSpacing.md)
                .clearAndSetSemantics {
                    contentDescription = if (matches != null) matching else spoken
                },
        horizontalArrangement = Arrangement.spacedBy(DewfallSpacing.lg),
    ) {
        Box(modifier = Modifier.alignByBaseline()) {
            Text(text = widestTime, style = timeStyle, modifier = Modifier.alpha(0f))
            Text(text = time.text, style = timeStyle, color = color)
        }
        Text(
            text =
                if (matches != null) {
                    highlighted(line.text, matches)
                } else {
                    AnnotatedString(line.text)
                },
            style = MaterialTheme.typography.bodyLarge.inOwnDirection(),
            color = color,
            modifier = Modifier.weight(1f).alignByBaseline(),
        )
    }
}

/**
 * This style with each paragraph in the direction of its own first strong letter, so an Arabic line
 * reads right to left and starts at the right side of its space. Compose's default follows the
 * layout's direction.
 */
private fun TextStyle.inOwnDirection(): TextStyle = copy(textDirection = TextDirection.Content)
