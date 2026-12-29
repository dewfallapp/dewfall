package io.github.dewfallapp.feature.subtitlesearch.ui

import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.feature.subtitlesearch.logic.SubtitleSearchIntent
import java.time.ZoneId
import kotlin.time.Clock
import kotlin.time.Duration

/**
 * The Search subtitles screen, with its ViewModel, which opens from the "Choosing a search" sheet.
 * [onOpenVideo] runs when the user taps a card's video, [onOpenMoment] when they tap a moment, with
 * its video and its start, [onSearchYouTube] when they tap "Search YouTube instead", with the
 * query, and [onBack] when they tap the back arrow. See openspec/specs/transcript-search/spec.md.
 */
@Composable
fun SubtitleSearch(
    onOpenVideo: (VideoId) -> Unit,
    onOpenMoment: (VideoId, Duration) -> Unit,
    onSearchYouTube: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SubtitleSearchRoute(
        onOpenVideo = onOpenVideo,
        onOpenMoment = onOpenMoment,
        onSearchYouTube = onSearchYouTube,
        onBack = onBack,
        modifier = modifier,
    )
}

/**
 * Connects the screen to its ViewModel. [viewModel] comes from the current ViewModelStoreOwner, the
 * screen's entry on the app's back stack, whose default factory is the activity's, which Hilt
 * provides. The field keeps its own text, and saves it across process death as rememberSaveable
 * would. Each text it holds goes to the ViewModel, so a text restored after the process ended is
 * searched again by the same path as typing, and the same text after a configuration change changes
 * nothing.
 */
@Composable
internal fun SubtitleSearchRoute(
    onOpenVideo: (VideoId) -> Unit,
    onOpenMoment: (VideoId, Duration) -> Unit,
    onSearchYouTube: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: SubtitleSearchViewModel = viewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val textFieldState = rememberTextFieldState()
    LaunchedEffect(textFieldState, viewModel) {
        snapshotFlow { textFieldState.text.toString() }
            .collect { text -> viewModel.dispatch(SubtitleSearchIntent.QueryChanged(text)) }
    }
    // The clock is read once per answer, so the screen itself stays a function of what it gets.
    val now = remember(state.results) { Clock.System.now() }
    val zone = remember(state.results) { ZoneId.systemDefault() }
    SubtitleSearchScreen(
        state = state,
        textFieldState = textFieldState,
        now = now,
        zone = zone,
        onIntent = viewModel::dispatch,
        onOpenVideo = onOpenVideo,
        onOpenMoment = onOpenMoment,
        onSearchYouTube = onSearchYouTube,
        onBack = onBack,
        modifier = modifier,
    )
}
