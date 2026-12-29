package io.github.dewfallapp.feature.subtitlesearch.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.lifecycle.HasDefaultViewModelProviderFactory
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.lifecycle.viewmodel.compose.LocalViewModelStoreOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import dagger.hilt.android.lifecycle.withCreationCallback
import io.github.dewfallapp.core.model.VideoId
import java.time.ZoneId
import kotlin.time.Clock
import kotlin.time.Duration

/**
 * The saved subtitles screen, with its ViewModel, which Search subtitles opens for a moment of a
 * video that can't play now. It shows the saved lines around the line with [lineId] of the video
 * with [videoId], which starts at [start] and whose words matched at [matches]. [onPlay] runs when
 * the user taps "Play from", and [onBack] when they tap the back arrow. See
 * openspec/specs/transcript-search/spec.md.
 */
@Composable
fun SubtitleText(
    videoId: VideoId,
    lineId: Long,
    start: Duration,
    matches: List<IntRange>,
    onPlay: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel = subtitleTextViewModel(SubtitleTextArgs(videoId, lineId, start, matches))
    val state by viewModel.state.collectAsStateWithLifecycle()
    // The clock is read once per answer, so the screen itself stays a function of what it gets.
    val now = remember(state.content) { Clock.System.now() }
    val zone = remember(state.content) { ZoneId.systemDefault() }
    SubtitleTextScreen(
        state = state,
        now = now,
        zone = zone,
        onPlay = onPlay,
        onBack = onBack,
        modifier = modifier,
    )
}

/**
 * The ViewModel for [args], from the current ViewModelStoreOwner, the screen's entry on the app's
 * back stack. Its default creation extras lead to the activity's factory, which Hilt provides.
 */
@Composable
private fun subtitleTextViewModel(args: SubtitleTextArgs): SubtitleTextViewModel {
    val owner = checkNotNull(LocalViewModelStoreOwner.current) { "No ViewModelStoreOwner" }
    val defaults =
        (owner as? HasDefaultViewModelProviderFactory)?.defaultViewModelCreationExtras
            ?: CreationExtras.Empty
    return viewModel(
        viewModelStoreOwner = owner,
        extras =
            defaults.withCreationCallback<SubtitleTextViewModel.Factory> { factory ->
                factory.create(args)
            },
    )
}
