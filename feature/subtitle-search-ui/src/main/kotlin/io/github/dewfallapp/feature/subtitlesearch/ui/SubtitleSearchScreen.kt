package io.github.dewfallapp.feature.subtitlesearch.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.dewfallapp.core.designsystem.R as DesignR
import io.github.dewfallapp.core.designsystem.theme.DewfallSpacing
import io.github.dewfallapp.core.designsystem.theme.ReadableWidth
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.feature.subtitlesearch.logic.SubtitleResultsArea
import io.github.dewfallapp.feature.subtitlesearch.logic.SubtitleSearchIntent
import io.github.dewfallapp.feature.subtitlesearch.logic.SubtitleSearchState
import java.time.ZoneId
import kotlin.time.Duration
import kotlin.time.Instant

/** The round badge behind a message's glyph, as in the SubSearch frame. */
private val MessageBadgeSize = 64.dp

/**
 * The Search subtitles screen: the back arrow, the title and how many watched videos the search
 * covers, the search field, and what the search found. It is stateless: it shows [state], the
 * field's [textFieldState], and when each video was watched, counted from [now] in [zone]. It
 * reports the search key through [onIntent], a tap on a card's video through [onOpenVideo], a tap
 * on a moment through [onOpenMoment] with its video and its start, "Search YouTube instead" through
 * [onSearchYouTube] with the query, and the back arrow through [onBack].
 *
 * Its background fills the window behind the system bars. Its content sits in one centered column
 * at most ReadableWidth wide, inside the safe drawing area, so nothing is under the system bars,
 * the display cutout, the keyboard or the mini player.
 */
@Composable
internal fun SubtitleSearchScreen(
    state: SubtitleSearchState,
    textFieldState: TextFieldState,
    now: Instant,
    zone: ZoneId,
    onIntent: (SubtitleSearchIntent) -> Unit,
    onOpenVideo: (VideoId) -> Unit,
    onOpenMoment: (VideoId, Duration) -> Unit,
    onSearchYouTube: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(modifier = Modifier.widthIn(max = ReadableWidth).fillMaxWidth()) {
                TopBar(coveredCount = state.coveredCount, onBack = onBack)
                SubtitleSearchField(
                    textFieldState = textFieldState,
                    onSubmit = { onIntent(SubtitleSearchIntent.Submit) },
                    modifier =
                        Modifier.padding(
                            horizontal = DewfallSpacing.margin,
                            vertical = DewfallSpacing.sm,
                        ),
                )
                ResultsArea(
                    state = state,
                    now = now,
                    zone = zone,
                    onOpenVideo = onOpenVideo,
                    onOpenMoment = onOpenMoment,
                    onSearchYouTube = onSearchYouTube,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/**
 * The back arrow, then the title and, under it, how many watched videos have saved subtitles, as in
 * the SubSearch frame. The line hides while [coveredCount] is unknown. The title and the line read
 * as one node.
 */
@Composable
private fun TopBar(coveredCount: Int?, onBack: () -> Unit, modifier: Modifier = Modifier) {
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
                text = stringResource(R.string.subtitle_search_title),
                style = MaterialTheme.typography.headlineSmall,
            )
            if (coveredCount != null) {
                Text(
                    text = coveredText(coveredCount),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun coveredText(count: Int): String =
    if (count == 0) {
        stringResource(R.string.subtitle_search_covered_none)
    } else {
        pluralStringResource(R.plurals.subtitle_search_covered, count, count)
    }

/** What the area under the search field shows for [state]'s results. */
@Composable
private fun ResultsArea(
    state: SubtitleSearchState,
    now: Instant,
    zone: ZoneId,
    onOpenVideo: (VideoId) -> Unit,
    onOpenMoment: (VideoId, Duration) -> Unit,
    onSearchYouTube: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (val results = state.results) {
        SubtitleResultsArea.BeforeSearch -> {
            Message(
                glyph = DesignR.drawable.ic_subtitles,
                glyphDescription = stringResource(R.string.subtitle_search_intro_icon),
                title = stringResource(R.string.subtitle_search_intro_title),
                body = stringResource(R.string.subtitle_search_intro_body),
                modifier = modifier,
            ) {
                Text(
                    text = stringResource(R.string.subtitle_search_intro_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
        is SubtitleResultsArea.Results -> {
            ResultList(
                results = results,
                state = state,
                now = now,
                zone = zone,
                onOpenVideo = onOpenVideo,
                onOpenMoment = onOpenMoment,
                modifier = modifier,
            )
        }
        is SubtitleResultsArea.NoResults -> {
            NoResults(
                query = results.query,
                coveredCount = state.coveredCount,
                onSearchYouTube = onSearchYouTube,
                modifier = modifier,
            )
        }
        SubtitleResultsArea.Failed -> {
            Message(
                glyph = DesignR.drawable.ic_error,
                glyphDescription = stringResource(R.string.subtitle_search_failed_icon),
                glyphTint = MaterialTheme.colorScheme.error,
                title = stringResource(R.string.subtitle_search_failed_title),
                body = stringResource(R.string.subtitle_search_failed_body),
                modifier = modifier,
            )
        }
    }
}

/**
 * "No moments found", with words that name [coveredCount] when it is known, and "Search YouTube
 * instead", which hands [query] to [onSearchYouTube].
 */
@Composable
private fun NoResults(
    query: String,
    coveredCount: Int?,
    onSearchYouTube: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Message(
        glyph = DesignR.drawable.ic_subtitles,
        glyphDescription = stringResource(R.string.subtitle_search_intro_icon),
        title = stringResource(R.string.subtitle_search_no_results_title),
        body = noResultsText(coveredCount, query),
        modifier = modifier,
    ) {
        TextButton(
            onClick = { onSearchYouTube(query) },
            contentPadding = ButtonDefaults.TextButtonWithIconContentPadding,
        ) {
            // The glyph sits next to its word, so it has no content description of its
            // own, as AGENTS.md allows.
            Icon(
                painter = painterResource(DesignR.drawable.ic_search),
                contentDescription = null,
                modifier = Modifier.size(ButtonDefaults.IconSize),
            )
            Text(
                text = stringResource(R.string.subtitle_search_youtube_instead),
                modifier = Modifier.padding(start = ButtonDefaults.IconSpacing),
            )
        }
    }
}

/** "No moments found"'s body, with the number of covered videos when it is known. */
@Composable
private fun noResultsText(coveredCount: Int?, query: String): String =
    when (coveredCount) {
        null -> stringResource(R.string.subtitle_search_no_results_body_unknown, query)
        0 -> stringResource(R.string.subtitle_search_no_results_body_none)
        else -> {
            pluralStringResource(
                R.plurals.subtitle_search_no_results_body,
                coveredCount,
                coveredCount,
                query,
            )
        }
    }

/**
 * A message in the middle of the area, under its glyph in a round badge, then [extra], such as a
 * note or a button. It scrolls, so a large font or a short window never cuts it off.
 */
@Composable
private fun Message(
    @DrawableRes glyph: Int,
    glyphDescription: String,
    title: String,
    body: String,
    modifier: Modifier = Modifier,
    glyphTint: Color = MaterialTheme.colorScheme.onSurfaceVariant,
    extra: @Composable () -> Unit = {},
) {
    Column(
        modifier =
            modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(DewfallSpacing.xl),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(DewfallSpacing.md),
    ) {
        Box(
            modifier =
                Modifier.size(MessageBadgeSize)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(glyph),
                contentDescription = glyphDescription,
                tint = glyphTint,
            )
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            textAlign = TextAlign.Center,
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        extra()
    }
}
