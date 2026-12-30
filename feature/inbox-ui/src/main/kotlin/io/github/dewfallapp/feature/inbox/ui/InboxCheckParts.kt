package io.github.dewfallapp.feature.inbox.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import io.github.dewfallapp.core.designsystem.R as DesignR
import io.github.dewfallapp.core.designsystem.component.Banner
import io.github.dewfallapp.core.model.SpaceRoom
import io.github.dewfallapp.core.model.SpaceWait
import io.github.dewfallapp.core.model.UploadsCheckFailure
import io.github.dewfallapp.core.ui.fileSizeText

// The inbox's parts for the check for new videos, the top bar's button and the banner, the
// banner while the app's own downloads wait for space, and the one while the phone is offline.

/** How long the check button's glyph takes to turn once, as the design system's TopAppBar says. */
private const val TURN_MILLIS = 1_600

/**
 * The "Check for new videos" button. While [checking], it can't be tapped, and its glyph turns once
 * every 1.6 seconds, linear, when [glyphTurns]. The glyph keeps its color, so the turn shows.
 */
@Composable
internal fun CheckButton(
    checking: Boolean,
    glyphTurns: Boolean,
    onCheck: () -> Unit,
    modifier: Modifier = Modifier,
) {
    IconButton(onClick = onCheck, enabled = !checking, modifier = modifier) {
        val glyph = painterResource(DesignR.drawable.ic_sync)
        val description = stringResource(R.string.inbox_check)
        val tint = MaterialTheme.colorScheme.onSurfaceVariant
        if (checking && glyphTurns) {
            val turn = rememberInfiniteTransition(label = "check")
            val angle =
                turn.animateFloat(
                    initialValue = 0f,
                    targetValue = 360f,
                    animationSpec = infiniteRepeatable(tween(TURN_MILLIS, easing = LinearEasing)),
                    label = "turn",
                )
            // The angle is read in the draw phase only, so the turn recomposes nothing.
            Icon(
                painter = glyph,
                contentDescription = description,
                tint = tint,
                modifier = Modifier.graphicsLayer { rotationZ = angle.value },
            )
        } else {
            Icon(painter = glyph, contentDescription = description, tint = tint)
        }
    }
}

/**
 * The banner after a check that stopped early, as the design system's Banner gives its kinds:
 * wifi_off when YouTube couldn't be reached, the error glyph in the error color when it isn't
 * loading, each with "Try again", which calls [onTryAgain].
 */
@Composable
internal fun CheckBanner(
    failure: UploadsCheckFailure,
    onTryAgain: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (failure) {
        UploadsCheckFailure.CANT_REACH_YOUTUBE -> {
            Banner(
                message = stringResource(R.string.inbox_check_failed_network),
                glyph = painterResource(DesignR.drawable.ic_wifi_off),
                glyphDescription = stringResource(R.string.inbox_check_failed_network_icon),
                glyphTint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = modifier,
                actionLabel = stringResource(R.string.inbox_try_again),
                onAction = onTryAgain,
            )
        }
        UploadsCheckFailure.YOUTUBE_NOT_LOADING -> {
            Banner(
                message = stringResource(R.string.inbox_check_failed_youtube),
                glyph = painterResource(DesignR.drawable.ic_error),
                glyphDescription = stringResource(R.string.inbox_check_failed_youtube_icon),
                glyphTint = MaterialTheme.colorScheme.error,
                modifier = modifier,
                actionLabel = stringResource(R.string.inbox_try_again),
                onAction = onTryAgain,
            )
        }
    }
}

/**
 * The banner while the app's own downloads wait for space, as the design system's Banner gives its
 * storage-limit kind: pause_circle in the neutral color, the words for [spaceWait]'s room and
 * count, then "Raise limit", which calls [onRaiseLimit], and "Manage downloads", which calls
 * [onManageDownloads]. While the storage can't be checked, it offers only "Manage downloads", since
 * a higher limit may not help. It has no close button: it goes when the wait ends.
 */
@Composable
internal fun StorageBanner(
    spaceWait: SpaceWait,
    onRaiseLimit: () -> Unit,
    onManageDownloads: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val videos = spaceWait.videos
    val message =
        when (val room = spaceWait.room) {
            is SpaceRoom.AtLimit -> {
                pluralStringResource(
                    R.plurals.inbox_space_at_limit,
                    videos,
                    videos,
                    fileSizeText(room.limit.bytes),
                )
            }
            is SpaceRoom.BelowLimit -> {
                pluralStringResource(
                    R.plurals.inbox_space_near_limit,
                    videos,
                    videos,
                    fileSizeText(room.limit.bytes),
                )
            }
            SpaceRoom.Unreadable -> {
                pluralStringResource(R.plurals.inbox_space_unreadable, videos, videos)
            }
        }
    val raises = spaceWait.room !is SpaceRoom.Unreadable
    Banner(
        message = message,
        glyph = painterResource(DesignR.drawable.ic_pause_circle),
        glyphDescription = stringResource(R.string.inbox_space_icon),
        glyphTint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
        actionLabel = if (raises) stringResource(R.string.inbox_raise_limit) else null,
        onAction = if (raises) onRaiseLimit else null,
        secondActionLabel = stringResource(R.string.inbox_manage_downloads),
        onSecondAction = onManageDownloads,
    )
}

/**
 * The banner while the phone is offline, as the design system's Banner gives its offline kind:
 * wifi_off in the neutral color, and no button. It goes when the phone has a network again.
 *
 * A screen reader reads a banner when it appears. A new count of [offlineChecks], the user's checks
 * that ended offline, puts a new banner in place of the old one, so the screen reader reads it
 * again while nothing changes on the screen. View.announceForAccessibility is deprecated.
 */
@Composable
internal fun OfflineBanner(offlineChecks: Int, modifier: Modifier = Modifier) {
    key(offlineChecks) {
        Banner(
            message = stringResource(R.string.inbox_offline),
            glyph = painterResource(DesignR.drawable.ic_wifi_off),
            glyphDescription = stringResource(R.string.inbox_check_failed_network_icon),
            glyphTint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier,
        )
    }
}

/**
 * The inbox's one banner and its actions: the one that says that the phone is [offline], which is
 * read again with each new count of [offlineChecks], or else the [check]'s banner of a check that
 * stopped early, whose "Try again" calls [onTryAgain], or else the [storage] banner while the app's
 * own downloads wait for space, whose buttons call [onRaiseLimit] and [onManageDownloads], or
 * neither.
 */
internal class InboxBanners(
    val offline: Boolean,
    val offlineChecks: Int,
    val check: UploadsCheckFailure?,
    val storage: SpaceWait?,
    val onTryAgain: () -> Unit,
    val onRaiseLimit: () -> Unit,
    val onManageDownloads: () -> Unit,
)

/** The offline banner when [banners] has it, else its check's, else its storage one, or nothing. */
@Composable
internal fun InboxBanner(banners: InboxBanners, modifier: Modifier = Modifier) {
    val check = banners.check
    val storage = banners.storage
    when {
        banners.offline -> OfflineBanner(banners.offlineChecks, modifier)
        check != null -> {
            CheckBanner(failure = check, onTryAgain = banners.onTryAgain, modifier = modifier)
        }
        storage != null -> {
            StorageBanner(
                spaceWait = storage,
                onRaiseLimit = banners.onRaiseLimit,
                onManageDownloads = banners.onManageDownloads,
                modifier = modifier,
            )
        }
    }
}
