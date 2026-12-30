package io.github.dewfallapp.feature.inbox.ui

import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.dewfallapp.core.model.ChannelId
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.feature.inbox.logic.InboxIntent
import java.time.ZoneId
import kotlin.time.Clock

/**
 * The inbox, the app's home screen, with its ViewModel. [onOpenVideo] runs when the user taps a
 * video, [onOpenChannel] when they tap a card's channel row, [onOpenSearch] when they tap the top
 * bar's search button, [onOpenYouTubeSearch] when they tap "No channels yet"'s "Search YouTube",
 * [onImportFromTakeout] when they tap "Import from Google Takeout", and [onRaiseLimit] and
 * [onManageDownloads] when they tap the storage banner's "Raise limit" and "Manage downloads". See
 * the inbox spec in openspec/.
 */
@Composable
fun Inbox(
    onOpenVideo: (VideoId) -> Unit,
    onOpenChannel: (ChannelId) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenYouTubeSearch: () -> Unit,
    onImportFromTakeout: () -> Unit,
    onRaiseLimit: () -> Unit,
    onManageDownloads: () -> Unit,
    modifier: Modifier = Modifier,
) {
    InboxRoute(
        onOpenVideo = onOpenVideo,
        onOpenChannel = onOpenChannel,
        onOpenSearch = onOpenSearch,
        onOpenYouTubeSearch = onOpenYouTubeSearch,
        onImportFromTakeout = onImportFromTakeout,
        onRaiseLimit = onRaiseLimit,
        onManageDownloads = onManageDownloads,
        modifier = modifier,
    )
}

/**
 * Connects the screen to its ViewModel. [viewModel] comes from the current ViewModelStoreOwner, the
 * inbox's entry on the app's back stack, whose default factory is Hilt's. The state is collected
 * with the lifecycle, so the ViewModel stops reading while the inbox doesn't show.
 */
@Composable
internal fun InboxRoute(
    onOpenVideo: (VideoId) -> Unit,
    onOpenChannel: (ChannelId) -> Unit,
    onOpenSearch: () -> Unit,
    onOpenYouTubeSearch: () -> Unit,
    onImportFromTakeout: () -> Unit,
    onRaiseLimit: () -> Unit,
    onManageDownloads: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: InboxViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // The clock is read once per answer, so the screen itself stays a function of what it gets.
    val now = remember(state.content) { Clock.System.now() }
    val zone = remember(state.content) { ZoneId.systemDefault() }
    // Read once per check, so turning animations off takes effect at the next check.
    val contentResolver = LocalContext.current.contentResolver
    val glyphTurns =
        remember(state.check.running) {
            Settings.Global.getFloat(
                contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f,
            ) != 0f
        }
    InboxScreen(
        state = state,
        now = now,
        zone = zone,
        onOpenVideo = onOpenVideo,
        onOpenChannel = onOpenChannel,
        onOpenSearch = onOpenSearch,
        onOpenYouTubeSearch = onOpenYouTubeSearch,
        onImportFromTakeout = onImportFromTakeout,
        onCheck = { viewModel.dispatch(InboxIntent.CheckForNewVideos) },
        onRaiseLimit = onRaiseLimit,
        onManageDownloads = onManageDownloads,
        downloads =
            RowDownloads(
                statusOf = state::downloadOf,
                cantStream = state::cantStream,
                onDownload = { viewModel.dispatch(InboxIntent.Download(it)) },
                onPause = { viewModel.dispatch(InboxIntent.PauseDownload(it)) },
            ),
        glyphTurns = glyphTurns,
        modifier = modifier,
    )
}
