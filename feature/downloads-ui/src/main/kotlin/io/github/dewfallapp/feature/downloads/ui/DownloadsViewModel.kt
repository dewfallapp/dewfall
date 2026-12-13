package io.github.dewfallapp.feature.downloads.ui

import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.dewfallapp.core.data.download.DownloadsRepository
import io.github.dewfallapp.core.data.keep.KeptVideosRepository
import io.github.dewfallapp.core.data.storage.StorageLimitRepository
import io.github.dewfallapp.core.data.subtitles.SubtitleSearch
import io.github.dewfallapp.core.mvi.MviViewModel
import io.github.dewfallapp.feature.downloads.logic.BytesInUse
import io.github.dewfallapp.feature.downloads.logic.DownloadsEffect
import io.github.dewfallapp.feature.downloads.logic.DownloadsIntent
import io.github.dewfallapp.feature.downloads.logic.DownloadsList
import io.github.dewfallapp.feature.downloads.logic.DownloadsReducer
import io.github.dewfallapp.feature.downloads.logic.DownloadsState
import io.github.dewfallapp.feature.downloads.logic.KeptMarks
import javax.inject.Inject
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingCommand
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

/**
 * How long the screen goes on reading after it stops collecting its state, so a configuration
 * change doesn't start the read again, as Android's state production guide does.
 */
private const val STOP_TIMEOUT_MS = 5_000L

/**
 * Reads every download from the phone, and dispatches each answer as
 * [DownloadsIntent.DownloadsRead], the space they take, as [DownloadsIntent.BytesInUseRead], and
 * which videos are kept, for the rows' badges, as [DownloadsIntent.KeptRead], and the storage limit
 * and the app's own downloads' wait for space, for the storage card, as [DownloadsIntent.LimitRead]
 * and [DownloadsIntent.SpaceWaitRead], and which videos have saved subtitles, for the rows'
 * searchable mark, as [DownloadsIntent.SavedSubtitlesRead]. It reads only while the screen collects
 * its state, and for [STOP_TIMEOUT_MS] after, so the queries don't run for every progress write
 * while another screen covers a hidden Downloads screen. A read that fails shows that the downloads
 * or the space can't be shown, and the next time the screen shows, it reads again.
 *
 * It pauses, resumes, cancels and removes downloads through the repository. A write that throws
 * leaves the row as it was, so it shows what the phone holds, and a finished download's removal
 * says "Download removed" only once the remove returned.
 *
 * It takes no dispatcher, because the repository is main-safe. The downloads are user data, so it
 * never logs them, and it has no Logger, as InboxViewModel has none.
 */
@HiltViewModel
internal class DownloadsViewModel
@Inject
constructor(
    private val downloads: DownloadsRepository,
    private val keptVideos: KeptVideosRepository,
    private val limits: StorageLimitRepository,
    private val subtitles: SubtitleSearch,
) :
    MviViewModel<DownloadsState, DownloadsIntent, DownloadsEffect>(
        DownloadsState(),
        DownloadsReducer,
    ) {

    /** A write that throws leaves the row as it was: its status shows what the phone holds. */
    private val writeFailed = CoroutineExceptionHandler { _, _ -> }

    init {
        readWhileShown()
    }

    override fun runSideEffects(intent: DownloadsIntent) {
        when (intent) {
            is DownloadsIntent.Pause -> {
                viewModelScope.launch(writeFailed) { downloads.pause(intent.videoId) }
            }
            is DownloadsIntent.Resume -> {
                viewModelScope.launch(writeFailed) { downloads.download(intent.video) }
            }
            is DownloadsIntent.Remove -> {
                viewModelScope.launch(writeFailed) {
                    downloads.remove(intent.videoId)
                    if (intent.finished) dispatch(DownloadsIntent.Removed)
                }
            }
            else -> Unit
        }
    }

    /**
     * Reads while the screen shows, and for [STOP_TIMEOUT_MS] after. A read that failed has ended,
     * and a collector that comes back within [STOP_TIMEOUT_MS] doesn't change the sharing command,
     * so each return of a collector while the list, the space or the marks are Unreadable, or after
     * the wait for space's read failed, starts new reads too.
     */
    // flatMapLatest is still marked experimental.
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun readWhileShown() {
        viewModelScope.launch {
            val command =
                SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS)
                    .command(stateSubscriptionCount)
                    .distinctUntilChanged()
                    .map { it == SharingCommand.START }
            val returnAfterFailure =
                stateSubscriptionCount
                    .map { it > 0 }
                    .distinctUntilChanged()
                    .filter { shown -> shown && aReadFailed() }
            merge(command, returnAfterFailure)
                .flatMapLatest { read ->
                    if (read) {
                        merge(
                            downloadsRead(),
                            bytesInUseRead(),
                            keptRead(),
                            limitRead(),
                            spaceWaitRead(),
                            savedSubtitlesRead(),
                        )
                    } else {
                        emptyFlow()
                    }
                }
                .collect(::dispatch)
        }
    }

    private fun downloadsRead(): Flow<DownloadsIntent> =
        downloads
            .downloads()
            .map<_, DownloadsIntent> { DownloadsIntent.DownloadsRead(it) }
            // A read that throws, as from a damaged database, must not crash the app, so the
            // screen says it can't show the downloads.
            .catch { emit(DownloadsIntent.ReadFailed) }

    private fun bytesInUseRead(): Flow<DownloadsIntent> =
        downloads
            .bytesInUse()
            .map<_, DownloadsIntent> { DownloadsIntent.BytesInUseRead(it) }
            // A read that throws must not crash the app, so the card shows no amount.
            .catch { emit(DownloadsIntent.BytesInUseUnreadable) }

    // The repository's Flow never throws: it gives the default while the settings can't be read.
    private fun limitRead(): Flow<DownloadsIntent> =
        limits.limit.map<_, DownloadsIntent> { DownloadsIntent.LimitRead(it) }

    private fun spaceWaitRead(): Flow<DownloadsIntent> =
        downloads
            .spaceWait()
            .map<_, DownloadsIntent> { DownloadsIntent.SpaceWaitRead(it) }
            // A read that throws must not crash the app, so the card says what the space says.
            .catch { emit(DownloadsIntent.SpaceWaitUnreadable) }

    private fun keptRead(): Flow<DownloadsIntent> =
        keptVideos
            .keptIds()
            .map<_, DownloadsIntent> { DownloadsIntent.KeptRead(it) }
            // A read that throws must not crash the app, so the rows show no badge.
            .catch { emit(DownloadsIntent.KeptUnreadable) }

    private fun savedSubtitlesRead(): Flow<DownloadsIntent> =
        subtitles
            .savedVideoIds()
            .map<_, DownloadsIntent> { DownloadsIntent.SavedSubtitlesRead(it) }
            // A read that throws must not crash the app, so the rows show no mark.
            .catch { emit(DownloadsIntent.SavedSubtitlesRead(emptySet())) }

    private fun aReadFailed(): Boolean =
        state.value.list == DownloadsList.Unreadable ||
            state.value.bytesInUse == BytesInUse.Unreadable ||
            state.value.kept == KeptMarks.Unreadable ||
            state.value.spaceWaitUnreadable
}
