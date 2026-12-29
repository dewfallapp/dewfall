package io.github.dewfallapp.feature.player.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.github.dewfallapp.core.designsystem.R as DesignR
import io.github.dewfallapp.core.designsystem.component.Banner
import io.github.dewfallapp.core.designsystem.theme.DewfallSpacing
import io.github.dewfallapp.core.designsystem.theme.ReadableWidth
import io.github.dewfallapp.core.model.ChannelId
import io.github.dewfallapp.core.model.Thumbnail
import io.github.dewfallapp.core.model.YouTubeError
import io.github.dewfallapp.core.model.timeAgo
import io.github.dewfallapp.core.ui.ChannelAvatar
import io.github.dewfallapp.core.ui.SubtitlesBadge
import io.github.dewfallapp.feature.player.logic.DetailsArea
import io.github.dewfallapp.feature.player.logic.PlayerIntent
import io.github.dewfallapp.feature.player.logic.PlayerState
import io.github.dewfallapp.feature.player.logic.SavedKeep
import io.github.dewfallapp.feature.player.logic.SavedWatch
import io.github.dewfallapp.feature.player.logic.VideoPage
import io.github.dewfallapp.feature.player.logic.shownDownload
import java.time.ZoneId
import kotlin.time.Instant

/**
 * The channel's emblem at the default font size, as in the "Player" frames and the design system's
 * ChannelHeader. It grows with the font size, so the initial always fits.
 */
private val EmblemSize = 36.dp

/** A chip's glyph, as the design system's Chip component sets it. */
private val ChipGlyphSize = 18.dp

/** The width of an unselected chip's border, as the design system's Chip component sets it. */
private val ChipBorderWidth: Dp = 1.dp

/**
 * The video screen: a minimize button, then [videoArea], then the video's details, or loading, or a
 * failure, or the details saved with the video's download with the failure below them. It is
 * stateless: it shows [state], with the time ago counted from [now] in [zone], and reports what the
 * user does through [onIntent], [onMinimize] and [onOpenChannel]. The video area reads the player
 * itself, so playback state never enters [state].
 *
 * Its background fills the window behind the system bars. Its content sits inside the safe drawing
 * area, in one column at most [ReadableWidth] wide, so nothing is under the system bars or the
 * display cutout.
 */
@Composable
internal fun PlayerScreen(
    state: PlayerState,
    now: Instant,
    zone: ZoneId,
    onIntent: (PlayerIntent) -> Unit,
    onMinimize: () -> Unit,
    onOpenChannel: (ChannelId) -> Unit,
    modifier: Modifier = Modifier,
    videoArea: @Composable (Modifier) -> Unit = {},
) {
    Surface(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(modifier = Modifier.widthIn(max = ReadableWidth).fillMaxWidth()) {
                IconButton(
                    onClick = onMinimize,
                    modifier = Modifier.padding(horizontal = DewfallSpacing.xs),
                ) {
                    Icon(
                        painter = painterResource(DesignR.drawable.ic_keyboard_arrow_down),
                        contentDescription = stringResource(R.string.player_minimize),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                videoArea(Modifier.padding(horizontal = DewfallSpacing.margin))
                val areaModifier = Modifier.weight(1f)
                when (val details = state.details) {
                    is DetailsArea.Loading -> Loading(modifier = areaModifier)
                    is DetailsArea.Shown -> {
                        Details(
                            page = details.page,
                            state = state,
                            now = now,
                            zone = zone,
                            onOpenChannel = { onOpenChannel(details.page.channelId) },
                            onIntent = onIntent,
                            modifier = areaModifier,
                        )
                    }
                    is DetailsArea.Saved -> {
                        Details(
                            page = details.page,
                            state = state,
                            now = now,
                            zone = zone,
                            onOpenChannel = { onOpenChannel(details.page.channelId) },
                            onIntent = onIntent,
                            modifier = areaModifier,
                            failure = details.error,
                        )
                    }
                    is DetailsArea.Failed -> {
                        Failure(
                            error = details.error,
                            onTryAgain = { onIntent(PlayerIntent.TryAgain) },
                            modifier = areaModifier,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Loading(modifier: Modifier = Modifier) {
    val description = stringResource(R.string.player_loading)
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        CircularProgressIndicator(
            modifier =
                Modifier.padding(top = DewfallSpacing.xl).semantics {
                    contentDescription = description
                },
        )
    }
}

/**
 * The details of the video in [page], after the "Player" frames: the title, the publish line, with
 * the "CC" badge before it while the phone keeps the video's subtitles, the download chip, if it
 * shows, the Keep chip and the watched chip once the database has answered with what it holds, as
 * [state] says, the channel and the description, which the user can select and copy. For the
 * details saved with a download, [failure] is the request's failure, whose Banner goes in the
 * description's place. They scroll, so a long description, a large font or the Banner never cuts
 * anything off.
 */
@Composable
private fun Details(
    page: VideoPage,
    state: PlayerState,
    now: Instant,
    zone: ZoneId,
    onOpenChannel: () -> Unit,
    onIntent: (PlayerIntent) -> Unit,
    modifier: Modifier = Modifier,
    failure: YouTubeError? = null,
) {
    val saved = state.saved
    val kept = state.kept
    val download = state.shownDownload
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = DewfallSpacing.margin)
                .padding(top = DewfallSpacing.sm, bottom = DewfallSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(DewfallSpacing.md),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(DewfallSpacing.xs)) {
            Text(
                text = page.title,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() },
            )
            PublishLine(publishLine(page, now, zone), subtitlesSaved = state.subtitlesSaved)
        }
        if (saved is SavedWatch.Known || kept is SavedKeep.Known || download != null) {
            // A row of chips, in the "Player" frames' order. Each shows once the database has
            // answered, and on its own when the others can't be read.
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(DewfallSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(DewfallSpacing.sm),
                // The clickable chips keep a 48dp touch target around their 32dp shape, which
                // the chips that aren't buttons don't, so the row centers them.
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                if (download != null) {
                    DownloadChipView(
                        chip = download,
                        onDownload = { onIntent(PlayerIntent.Download) },
                        onPause = { onIntent(PlayerIntent.PauseDownload) },
                    )
                }
                if (kept is SavedKeep.Known) {
                    val tap = if (kept.kept) PlayerIntent.ClearKeep else PlayerIntent.Keep
                    KeepChip(kept = kept.kept, onClick = { onIntent(tap) })
                }
                if (saved is SavedWatch.Known) {
                    val tap =
                        if (saved.watched) PlayerIntent.MarkUnwatched else PlayerIntent.MarkWatched
                    WatchedChip(watched = saved.watched, onClick = { onIntent(tap) })
                }
            }
        }
        Channel(name = page.channelName, avatars = page.channelAvatars, onOpen = onOpenChannel)
        if (failure != null) {
            FailureBanner(error = failure, onTryAgain = { onIntent(PlayerIntent.TryAgain) })
        } else if (page.description.isNotEmpty()) {
            SelectionContainer {
                Text(text = page.description, style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

/**
 * The design system's toggle chip for whether the video is [watched]: "Mark as watched" with the
 * done_all glyph while it isn't, and "Watched", selected, with the check glyph while it is.
 */
@Composable
private fun WatchedChip(watched: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    ToggleChip(
        selected = watched,
        label =
            stringResource(if (watched) R.string.player_watched else R.string.player_mark_watched),
        glyph = DesignR.drawable.ic_done_all,
        onClick = onClick,
        modifier = modifier,
    )
}

/**
 * The design system's toggle chip for whether the video is [kept] from cleanup: "Keep" with the
 * keep glyph while it isn't, and "Kept", selected, with the check glyph while it is.
 */
@Composable
private fun KeepChip(kept: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    ToggleChip(
        selected = kept,
        label = stringResource(if (kept) R.string.player_kept else R.string.player_keep),
        glyph = DesignR.drawable.ic_keep,
        onClick = onClick,
        modifier = modifier,
    )
}

/**
 * The design system's toggle chip, which turns a setting of the video on or off: [label] with the
 * [glyph] while it isn't [selected], and with the check glyph, which replaces any other, on
 * `secondary-container` while it is. The glyph sits next to its word, so it has no content
 * description of its own, and FilterChip tells screen readers whether it is selected. See the Chip
 * component's README in docs/design/.
 */
@Composable
private fun ToggleChip(
    selected: Boolean,
    label: String,
    @DrawableRes glyph: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(text = label) },
        modifier = modifier,
        leadingIcon = {
            Icon(
                painter = painterResource(if (selected) DesignR.drawable.ic_check else glyph),
                contentDescription = null,
                modifier = Modifier.size(ChipGlyphSize),
            )
        },
        shape = MaterialTheme.shapes.medium,
        colors =
            FilterChipDefaults.filterChipColors(
                labelColor = colors.onSurfaceVariant,
                iconColor = colors.onSurfaceVariant,
                selectedContainerColor = colors.secondaryContainer,
                selectedLabelColor = colors.onSecondaryContainer,
                selectedLeadingIconColor = colors.onSecondaryContainer,
            ),
        border =
            FilterChipDefaults.filterChipBorder(
                enabled = true,
                selected = selected,
                borderColor = colors.outline,
                borderWidth = ChipBorderWidth,
            ),
    )
}

/**
 * The publish [line], if there is one, with the "CC" badge before it while the video's subtitles
 * are saved, [subtitlesSaved], or the badge alone. The line goes under the badge when both don't
 * fit. A screen reader reads them as one item. While there is a [line], the item is the same one
 * with and without the badge, so its focus stays there when the badge comes or goes.
 */
@Composable
private fun PublishLine(line: String?, subtitlesSaved: Boolean, modifier: Modifier = Modifier) {
    if (line == null && !subtitlesSaved) return
    FlowRow(
        modifier = modifier.semantics(mergeDescendants = true) {},
        horizontalArrangement = Arrangement.spacedBy(DewfallSpacing.sm),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) {
        if (subtitlesSaved) SubtitlesBadge()
        if (line != null) {
            Text(
                text = line,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** "Live now", how long ago the video was published, or null when YouTube gave no past time. */
@Composable
private fun publishLine(page: VideoPage, now: Instant, zone: ZoneId): String? =
    if (page.isLive) {
        stringResource(R.string.player_live_now)
    } else {
        timeAgo(page.published, now, zone)?.let { publishedText(it) }
    }

/**
 * The channel, in a rounded box: its picture from [avatars] over its emblem with the initial, its
 * name, and a chevron that shows that the box opens the channel's page through [onOpen], as in the
 * "Player" frames. The picture, the emblem and the chevron are hidden from screen readers, which
 * read the name and hear that a tap opens it.
 */
@Composable
private fun Channel(
    name: String,
    avatars: List<Thumbnail>,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val openLabel = stringResource(R.string.player_open_channel, name)
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .clickable(onClickLabel = openLabel, onClick = onOpen)
                .padding(DewfallSpacing.md),
        horizontalArrangement = Arrangement.spacedBy(DewfallSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ChannelAvatar(name = name, avatars = avatars, size = EmblemSize)
        Text(
            text = name,
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.weight(1f),
        )
        // The box's click label says what the chevron shows, so screen readers skip it.
        Icon(
            painter = painterResource(DesignR.drawable.ic_chevron_right),
            contentDescription = openLabel,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.clearAndSetSemantics {},
        )
    }
}

/**
 * A failure, in the design system's neutral Banner, with "Try again" only when trying again can
 * help. It scrolls, so a large font never cuts it off.
 */
@Composable
private fun Failure(error: YouTubeError, onTryAgain: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        FailureBanner(
            error = error,
            onTryAgain = onTryAgain,
            modifier =
                Modifier.padding(horizontal = DewfallSpacing.margin, vertical = DewfallSpacing.sm),
        )
    }
}

/** The design system's neutral Banner for [error], with "Try again" only when it can help. */
@Composable
private fun FailureBanner(
    error: YouTubeError,
    onTryAgain: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val offers = error.offersTryAgain
    Banner(
        message = stringResource(failureText(error)),
        glyph = painterResource(DesignR.drawable.ic_error),
        glyphDescription = stringResource(R.string.player_failed_icon),
        glyphTint = MaterialTheme.colorScheme.error,
        actionLabel = if (offers) stringResource(R.string.player_try_again) else null,
        onAction = if (offers) onTryAgain else null,
        modifier = modifier,
    )
}
