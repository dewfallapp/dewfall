package io.github.dewfallapp.feature.inbox.ui

import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.dewfallapp.core.data.connection.ConnectionState
import io.github.dewfallapp.core.data.connection.PhoneConnection
import io.github.dewfallapp.core.data.download.DownloadsRepository
import io.github.dewfallapp.core.data.subscriptions.SubscriptionsRepository
import io.github.dewfallapp.core.data.subscriptions.UploadsChecker
import io.github.dewfallapp.core.data.subtitles.SubtitleSearch
import io.github.dewfallapp.core.data.video.StoredVideosRepository
import io.github.dewfallapp.core.model.ChannelId
import io.github.dewfallapp.core.model.Thumbnail
import io.github.dewfallapp.core.model.VideoSummary
import io.github.dewfallapp.core.mvi.MviViewModel
import io.github.dewfallapp.feature.inbox.logic.InboxContent
import io.github.dewfallapp.feature.inbox.logic.InboxIntent
import io.github.dewfallapp.feature.inbox.logic.InboxReducer
import io.github.dewfallapp.feature.inbox.logic.InboxState
import javax.inject.Inject
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingCommand
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.launch

/**
 * How long the inbox goes on reading after the screen stops collecting its state, so a
 * configuration change doesn't start the reads again, as Android's state production guide does.
 */
private const val STOP_TIMEOUT_MS = 5_000L

/**
 * How long the phone must be without a network, after it had one, before the inbox says that it is
 * offline, so a switch from Wi-Fi to mobile data doesn't flash the banner. See the inbox spec.
 */
internal const val OFFLINE_AFTER_MS = 1_000L

/**
 * Reads the inbox from the phone: the number of subscribed channels and the inbox's videos, and
 * dispatches each pair as [InboxIntent.Loaded]. It also reads the app's check for new videos, as
 * [InboxIntent.CheckChanged], and starts a check for [InboxIntent.CheckForNewVideos]. The check
 * runs in the app, not here, so it goes on when the inbox doesn't show. It reads only while the
 * screen collects its state, and for [STOP_TIMEOUT_MS] after, so the query doesn't run again for
 * every change while another screen covers the inbox. The state keeps the last answer for the way
 * back.
 *
 * A read that throws, such as on a damaged database, shows Unreadable instead of crashing the app,
 * which opens on the inbox. The reads start again the next time the inbox shows after they stopped,
 * and also when it shows again within [STOP_TIMEOUT_MS] while it is Unreadable, because the failed
 * read has ended by then. It never collects its own state, which would keep its collector count
 * above 0.
 *
 * It reads every video's download status with the rest, as [InboxIntent.DownloadsChanged], and
 * starts or pauses a download for a row's taps. A read of the statuses that throws leaves the rows
 * without a control, and the inbox as it is. A write that throws leaves the row as it was. It reads
 * the app's own downloads' wait for space too, as [InboxIntent.SpaceWaitRead], and a read of it
 * that throws shows no storage banner. It reads which videos have saved subtitles, as
 * [InboxIntent.SavedSubtitlesRead], for the rows' searchable mark, and a read of them that throws
 * shows no mark. It reads whether the phone is offline, as [InboxIntent.ConnectionChanged], from
 * Android alone, with no request, and a connection that can't be read counts as online.
 *
 * It takes no dispatcher, because the repositories' Flows are main-safe. It has no Logger, as
 * PlayerViewModel has none, and logs nothing.
 */
@HiltViewModel
internal class InboxViewModel
@Inject
constructor(
    private val subscriptions: SubscriptionsRepository,
    private val storedVideos: StoredVideosRepository,
    private val checker: UploadsChecker,
    private val downloads: DownloadsRepository,
    private val subtitles: SubtitleSearch,
    private val connection: PhoneConnection,
) : MviViewModel<InboxState, InboxIntent, Nothing>(InboxState(), InboxReducer) {

    /**
     * A download write that throws leaves the row as it was: its status shows what the phone holds.
     */
    private val writeFailed = CoroutineExceptionHandler { _, _ -> }

    init {
        readWhileShown()
    }

    override fun runSideEffects(intent: InboxIntent) {
        when (intent) {
            InboxIntent.CheckForNewVideos -> checkForUser()
            is InboxIntent.Download -> {
                viewModelScope.launch(writeFailed) { downloads.download(intent.video) }
            }
            is InboxIntent.PauseDownload -> {
                viewModelScope.launch(writeFailed) { downloads.pause(intent.videoId) }
            }
            else -> Unit
        }
    }

    /**
     * Starts the check, and says when it ended. The checker's state says that a check runs before
     * [UploadsChecker.start] returns, so this misses no end, however short the check is. The reads
     * in [readWhileShown] can miss one, because a StateFlow skips values.
     */
    private fun checkForUser() {
        checker.start()
        viewModelScope.launch {
            checker.state.first { !it.running }
            dispatch(InboxIntent.UserCheckEnded)
        }
    }

    /**
     * Reads while the screen shows, and for [STOP_TIMEOUT_MS] after. A read that failed has ended,
     * and a collector that comes back within [STOP_TIMEOUT_MS] doesn't change the sharing command,
     * so each return of a collector while the inbox is Unreadable starts new reads too. A read that
     * works keeps its grace period.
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
                    .filter { shown -> shown && state.value.content == InboxContent.Unreadable }
            merge(command, returnAfterFailure)
                .flatMapLatest { read ->
                    if (read) {
                        merge(
                            inbox(),
                            check(),
                            downloadStatuses(),
                            spaceWait(),
                            savedSubtitles(),
                            offline(),
                        )
                    } else {
                        emptyFlow()
                    }
                }
                .collect(::dispatch)
        }
    }

    private fun inbox(): Flow<InboxIntent> =
        combine<Subscribed, List<VideoSummary>, InboxIntent>(
                subscriptions
                    .subscribedChannels()
                    .map { channels ->
                        Subscribed(
                            count = channels.size,
                            avatars = channels.associate { it.channel.id to it.channel.avatars },
                            savedPictures =
                                channels
                                    .mapNotNull { channel ->
                                        channel.savedPicture?.let { channel.channel.id to it }
                                    }
                                    .toMap(),
                        )
                    }
                    .distinctUntilChanged(),
                storedVideos.inboxVideos(),
            ) { subscribed, videos ->
                InboxIntent.Loaded(
                    subscribed.count,
                    subscribed.avatars,
                    videos,
                    subscribed.savedPictures,
                )
            }
            // The inbox is the first screen, so a read that throws must not crash the app.
            .catch { emit(InboxIntent.ReadFailed) }

    /** Every video's download status. A read that throws leaves the rows without a control. */
    private fun downloadStatuses(): Flow<InboxIntent> =
        downloads.statuses().map<_, InboxIntent>(InboxIntent::DownloadsChanged).catch {
            emit(InboxIntent.DownloadsUnreadable)
        }

    /**
     * The app's own downloads' wait for space. A read that throws shows no storage banner, and the
     * inbox works as before.
     */
    private fun spaceWait(): Flow<InboxIntent> =
        downloads.spaceWait().map<_, InboxIntent>(InboxIntent::SpaceWaitRead).catch {
            emit(InboxIntent.SpaceWaitRead(null))
        }

    /**
     * The videos whose subtitles are saved, for the rows' searchable mark. A read that throws shows
     * no mark, and the inbox works as before.
     */
    private fun savedSubtitles(): Flow<InboxIntent> =
        subtitles.savedVideoIds().map<_, InboxIntent>(InboxIntent::SavedSubtitlesRead).catch {
            emit(InboxIntent.SavedSubtitlesRead(emptySet()))
        }

    /**
     * Whether the phone has no network at all. One that Android hasn't confirmed counts as online.
     * The first answer counts at once, and a network lost after it once that has lasted
     * [OFFLINE_AFTER_MS]. A read that throws counts as online, and the inbox works as before.
     */
    // transformLatest is still marked experimental.
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun offline(): Flow<InboxIntent> = flow {
        var answered = false
        emitAll(
            connection
                .changes()
                .map { it == ConnectionState.NONE }
                .distinctUntilChanged()
                .transformLatest { offline ->
                    if (offline && answered) delay(OFFLINE_AFTER_MS)
                    answered = true
                    emit(offline)
                },
        )
    }
        .catch { emit(false) }
        .map(InboxIntent::ConnectionChanged)

    /** The check's state, which is a StateFlow, so it never throws and starts with its value. */
    private fun check(): Flow<InboxIntent> = checker.state.map(InboxIntent::CheckChanged)
}

/**
 * What the inbox reads of the subscriptions: how many there are, and each channel's saved avatars
 * and the path of its saved picture, for its card. A change of anything else, such as a
 * description, reads nothing again.
 */
private data class Subscribed(
    val count: Int,
    val avatars: Map<ChannelId, List<Thumbnail>>,
    val savedPictures: Map<ChannelId, String>,
)
