package io.github.dewfallapp.feature.subtitlesearch.ui

import androidx.lifecycle.viewModelScope
import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.dewfallapp.core.data.connection.ConnectionState
import io.github.dewfallapp.core.data.connection.PhoneConnection
import io.github.dewfallapp.core.data.subtitles.SubtitleExcerpts
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.core.mvi.MviViewModel
import io.github.dewfallapp.feature.subtitlesearch.logic.SubtitleTextIntent
import io.github.dewfallapp.feature.subtitlesearch.logic.SubtitleTextReducer
import io.github.dewfallapp.feature.subtitlesearch.logic.SubtitleTextState
import kotlin.time.Duration
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingCommand
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

/**
 * What the saved subtitles screen's ViewModel needs from the screen that opens it: the matching
 * line's video, ID and start, and the places in the line where the words matched. It is an ordinary
 * class, so its text shows none of them.
 */
internal class SubtitleTextArgs(
    val videoId: VideoId,
    val lineId: Long,
    val start: Duration,
    val matches: List<IntRange>,
)

/**
 * Reads the saved lines around a match and the phone's connection, on the phone only, while the
 * screen shows and for [STOP_TIMEOUT_MS] after.
 *
 * A read of the lines that throws shows the error, and the screen reads again when it shows again.
 * As ADR 0007 asks, the log line holds a constant message and the error's class names, never its
 * message. A connection that can't be read counts as one that Android hasn't confirmed, so the
 * screen offers to play. It takes no dispatcher, because the repositories' calls are main-safe.
 */
@HiltViewModel(assistedFactory = SubtitleTextViewModel.Factory::class)
internal class SubtitleTextViewModel
@AssistedInject
constructor(
    @Assisted private val args: SubtitleTextArgs,
    private val excerpts: SubtitleExcerpts,
    private val connection: PhoneConnection,
    logger: Logger,
) :
    MviViewModel<SubtitleTextState, SubtitleTextIntent, Nothing>(
        SubtitleTextState(lineId = args.lineId, start = args.start, matches = args.matches),
        SubtitleTextReducer,
    ) {
    private val log = logger.withTag("SubtitleText")

    init {
        readWhileShown()
    }

    override fun runSideEffects(intent: SubtitleTextIntent) = Unit

    // flatMapLatest is still marked experimental.
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun readWhileShown() {
        viewModelScope.launch {
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS)
                .command(stateSubscriptionCount)
                .map { it == SharingCommand.START }
                .distinctUntilChanged()
                .flatMapLatest { read -> if (read) merge(lines(), network()) else emptyFlow() }
                .collect(::dispatch)
        }
    }

    /**
     * The lines around the match. After a read that throws, it waits until the screen stopped and
     * shows again, and reads again, also when that takes less than [STOP_TIMEOUT_MS].
     */
    private fun lines(): Flow<SubtitleTextIntent> = flow {
        var failed: Boolean
        do {
            failed = false
            emitAll(
                excerpts
                    .around(args.videoId, args.lineId)
                    .map<_, SubtitleTextIntent>(SubtitleTextIntent::ExcerptRead)
                    .catch { failure ->
                        failed = true
                        log.warn("Read of saved subtitles failed", error = failure)
                        emit(SubtitleTextIntent.ExcerptUnreadable)
                    },
            )
            if (failed) {
                stateSubscriptionCount.first { it == 0 }
                stateSubscriptionCount.first { it > 0 }
            }
        } while (failed)
    }

    /** Whether the phone has a network, confirmed or not. */
    private fun network(): Flow<SubtitleTextIntent> =
        connection
            .changes()
            .map { it != ConnectionState.NONE }
            .catch { emit(true) }
            .map(SubtitleTextIntent::NetworkChanged)

    @AssistedFactory
    interface Factory {
        fun create(args: SubtitleTextArgs): SubtitleTextViewModel
    }
}
