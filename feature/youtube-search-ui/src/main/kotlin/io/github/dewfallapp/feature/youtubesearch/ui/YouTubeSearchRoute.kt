package io.github.dewfallapp.feature.youtubesearch.ui

import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.dewfallapp.core.model.ChannelId
import io.github.dewfallapp.core.model.VideoId
import java.time.ZoneId
import kotlin.time.Clock

/**
 * The Search YouTube screen, with its ViewModel, which opens from the inbox, the Channels screen,
 * the Downloads screen and Search subtitles. [startText] is the field's first text, with the cursor
 * after it, or null for an empty field. It sends nothing: a search runs only when the user sends
 * it. [onOpenVideo] runs when the user taps a video, [onOpenChannel] when they tap a channel, and
 * [onBack] when they tap the back arrow. See openspec/specs/youtube-search/spec.md.
 */
@Composable
fun YouTubeSearch(
    onOpenVideo: (VideoId) -> Unit,
    onOpenChannel: (ChannelId) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    startText: String? = null,
) {
    YouTubeSearchRoute(
        startText = startText,
        onOpenVideo = onOpenVideo,
        onOpenChannel = onOpenChannel,
        onBack = onBack,
        modifier = modifier,
    )
}

/**
 * Connects the screen to its ViewModel. [viewModel] comes from the current ViewModelStoreOwner, the
 * screen's entry on the app's back stack, whose default factory is the activity's, which Hilt
 * provides, so @HiltViewModel works with viewModel(). The field keeps its own text, and saves it
 * across process death as rememberSaveable would. It starts with [startText], whose cursor
 * rememberTextFieldState puts after it, and a saved text wins over it after a configuration change
 * or process death.
 */
@Composable
internal fun YouTubeSearchRoute(
    startText: String?,
    onOpenVideo: (VideoId) -> Unit,
    onOpenChannel: (ChannelId) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: YouTubeSearchViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val textFieldState = rememberTextFieldState(initialText = startText.orEmpty())
    // The clock is read once per answer, so the screen itself stays a function of what it gets.
    val now = remember(state.results) { Clock.System.now() }
    val zone = remember(state.results) { ZoneId.systemDefault() }
    YouTubeSearchScreen(
        state = state,
        textFieldState = textFieldState,
        now = now,
        zone = zone,
        onIntent = viewModel::dispatch,
        onOpenVideo = onOpenVideo,
        onOpenChannel = onOpenChannel,
        onBack = onBack,
        modifier = modifier,
    )
}
