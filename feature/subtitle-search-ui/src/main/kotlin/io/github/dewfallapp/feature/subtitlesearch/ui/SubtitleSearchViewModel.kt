package io.github.dewfallapp.feature.subtitlesearch.ui

import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.dewfallapp.core.data.connection.ConnectionState
import io.github.dewfallapp.core.data.connection.PhoneConnection
import io.github.dewfallapp.core.data.download.DownloadsRepository
import io.github.dewfallapp.core.data.download.PlayableDownload
import io.github.dewfallapp.core.data.download.PlayableDownloads
import io.github.dewfallapp.core.data.keep.KeptVideosRepository
import io.github.dewfallapp.core.data.subtitles.SubtitleSearch
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.core.mvi.MviViewModel
import io.github.dewfallapp.feature.subtitlesearch.logic.SubtitleSearchEffect
import io.github.dewfallapp.feature.subtitlesearch.logic.SubtitleSearchIntent
import io.github.dewfallapp.feature.subtitlesearch.logic.SubtitleSearchReducer
import io.github.dewfallapp.feature.subtitlesearch.logic.SubtitleSearchRequest
import io.github.dewfallapp.feature.subtitlesearch.logic.SubtitleSearchState
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingCommand
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.launch

/** How long the search waits after the user stops typing. */
internal const val TYPING_PAUSE_MS = 300L

/**
 * How long the screen goes on reading after it stops collecting its state, so a configuration
 * change doesn't start the reads again, as Android's state production guide does.
 */
internal const val STOP_TIMEOUT_MS = 5_000L

/**
 * Runs the Search subtitles screen's searches and reads, on the phone only.
 *
 * Each new request from the reducer goes into one Flow, which runs the latest with mapLatest, so a
 * newer request cancels an older one, and an empty field cancels the running one. A request from
 * typing waits [TYPING_PAUSE_MS] first, so it runs once the user stops; one from the search key or
 * from a change of the covered videos runs at once. The reducer drops any answer that isn't for the
 * latest request.
 *
 * While the screen shows, and for [STOP_TIMEOUT_MS] after, it reads the watched videos with saved
 * subtitles, every download status and the kept videos. It keeps the last set of watched videos it
 * saw for its whole life, across reads that stop while another screen covers it, and searches the
 * current text again when a new set differs from it, so the results follow watch marks, saves and
 * deletes. The first set, with nothing to compare, and an unchanged set search nothing. A read that
 * throws makes the count unknown and keeps that set, so a later set is still compared with it.
 *
 * A tapped moment asks Android for the connection and, unless Android confirmed internet access,
 * whether the video can play from its files, by the player's own check. One check runs at a time,
 * and it always ends in one result: a connection that can't be read counts as not confirmed, and
 * files that can't be checked as not there. It logs nothing, because whether a tap found the phone
 * offline is user data.
 *
 * A search that throws shows the error. The log line holds a constant message and the error's class
 * names, never its message, which may hold the query. See ADR 0007. It takes no dispatcher, because
 * the repositories' calls are main-safe.
 */
@HiltViewModel
internal class SubtitleSearchViewModel
@Inject
constructor(
    private val subtitles: SubtitleSearch,
    private val downloads: DownloadsRepository,
    private val keptVideos: KeptVideosRepository,
    private val connection: PhoneConnection,
    private val playableDownloads: PlayableDownloads,
    logger: Logger,
) :
    MviViewModel<SubtitleSearchState, SubtitleSearchIntent, SubtitleSearchEffect>(
        SubtitleSearchState(),
        SubtitleSearchReducer,
    ) {
    private val log = logger.withTag("SubtitleSearch")

    /** The latest request to run, or null for none. Only the main thread touches it. */
    private val requests = MutableStateFlow<Pending?>(null)

    /** The number of the latest request put into [requests]. */
    private var pushedNumber = 0L

    /** The last set of watched videos with saved subtitles that a read gave, or null before one. */
    private var lastCovered: Set<VideoId>? = null

    /** The running check of a tapped moment, or null. Only the main thread touches it. */
    private var check: Job? = null

    init {
        runRequests()
        readWhileShown()
    }

    override fun runSideEffects(intent: SubtitleSearchIntent) {
        when (intent) {
            is SubtitleSearchIntent.QueryChanged -> follow(immediate = false)
            SubtitleSearchIntent.Submit,
            SubtitleSearchIntent.SearchAgain -> follow(immediate = true)
            is SubtitleSearchIntent.MomentTapped -> check()
            SubtitleSearchIntent.OpenedElsewhere -> check?.cancel()
            is SubtitleSearchIntent.MomentChecked,
            is SubtitleSearchIntent.CoveredChanged,
            SubtitleSearchIntent.CoveredUnreadable,
            is SubtitleSearchIntent.SearchFinished,
            is SubtitleSearchIntent.SearchFailed,
            is SubtitleSearchIntent.DownloadsChanged,
            SubtitleSearchIntent.DownloadsUnreadable,
            is SubtitleSearchIntent.KeptRead,
            SubtitleSearchIntent.KeptUnreadable -> Unit
        }
    }

    /**
     * Puts the state's request into [requests] if the reducer just made it, or cancels the running
     * search when the field has nothing to search. The same text again makes no new request, so it
     * runs nothing.
     */
    private fun follow(immediate: Boolean) {
        val request = state.value.request
        if (request == null) {
            requests.value = null
        } else if (request.number != pushedNumber) {
            pushedNumber = request.number
            requests.value = Pending(request, immediate)
        }
    }

    /** Checks the state's tapped moment, unless a check already runs. */
    private fun check() {
        val tap = state.value.tapped
        if (tap == null || check?.isActive == true) return
        check = viewModelScope.launch {
            dispatch(SubtitleSearchIntent.MomentChecked(tap, canPlay(tap.videoId)))
        }
    }

    /**
     * Whether the video with [videoId] can play: Android confirmed internet access, or the phone
     * has the video's files. It throws only when its own coroutine is cancelled, so a cancellation
     * from inside the check, such as a timeout, still ends the tap.
     */
    private suspend fun canPlay(videoId: VideoId): Boolean =
        isConfirmed() ||
            try {
                playableDownloads.playable(videoId) is PlayableDownload.Files
            } catch (
                // The tap must open something whatever the check throws.
                @Suppress("TooGenericExceptionCaught", "SwallowedException") failure: Exception,) {
                currentCoroutineContext().ensureActive()
                false
            }

    /** Whether Android confirmed internet access. A read that throws counts as not confirmed. */
    private fun isConfirmed(): Boolean =
        try {
            connection.current() == ConnectionState.CONFIRMED
        } catch (
            // The tap must open something whatever the system call throws.
            @Suppress("TooGenericExceptionCaught", "SwallowedException") failure: Exception,) {
            false
        }

    /** Runs the latest request of [requests], and cancels an older one that still runs. */
    // mapLatest is still marked experimental.
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun runRequests() {
        viewModelScope.launch {
            requests
                .mapLatest { pending -> pending?.let { run(it) } }
                .filterNotNull()
                .collect(::dispatch)
        }
    }

    private suspend fun run(pending: Pending): SubtitleSearchIntent {
        if (!pending.immediate) delay(TYPING_PAUSE_MS)
        val number = pending.request.number
        return try {
            SubtitleSearchIntent.SearchFinished(number, subtitles.search(pending.request.query))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (
            // The search throws whatever the database throws, and the screen must not crash.
            @Suppress("TooGenericExceptionCaught") failure: Exception,) {
            log.warn("Search of saved subtitles failed", error = failure)
            SubtitleSearchIntent.SearchFailed(number)
        }
    }

    /** Reads while the screen shows, and for [STOP_TIMEOUT_MS] after. */
    // flatMapLatest is still marked experimental.
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun readWhileShown() {
        viewModelScope.launch {
            SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS)
                .command(stateSubscriptionCount)
                .map { it == SharingCommand.START }
                .distinctUntilChanged()
                .flatMapLatest { read ->
                    if (read) merge(covered(), downloadStatuses(), kept()) else emptyFlow()
                }
                .collect(::dispatch)
        }
    }

    /**
     * The count of the watched videos with saved subtitles, and a search again when their set
     * differs from the last one seen.
     */
    private fun covered(): Flow<SubtitleSearchIntent> =
        subtitles
            .coveredVideoIds()
            .transform { ids ->
                val changed = lastCovered != null && lastCovered != ids
                lastCovered = ids
                emit(SubtitleSearchIntent.CoveredChanged(ids.size))
                if (changed) emit(SubtitleSearchIntent.SearchAgain)
            }
            .catch { emit(SubtitleSearchIntent.CoveredUnreadable) }

    /** Every video's download status. A read that throws makes the cards say "Not downloaded". */
    private fun downloadStatuses(): Flow<SubtitleSearchIntent> =
        downloads
            .statuses()
            .map<_, SubtitleSearchIntent>(SubtitleSearchIntent::DownloadsChanged)
            .catch { emit(SubtitleSearchIntent.DownloadsUnreadable) }

    /** The kept videos. A read that throws shows no "Kept". */
    private fun kept(): Flow<SubtitleSearchIntent> =
        keptVideos.keptIds().map<_, SubtitleSearchIntent>(SubtitleSearchIntent::KeptRead).catch {
            emit(SubtitleSearchIntent.KeptUnreadable)
        }
}

/** A request to run, at once or after the typing pause. */
private data class Pending(val request: SubtitleSearchRequest, val immediate: Boolean)
