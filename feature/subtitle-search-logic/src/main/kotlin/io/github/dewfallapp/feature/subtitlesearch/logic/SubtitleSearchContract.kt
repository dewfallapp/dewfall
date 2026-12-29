package io.github.dewfallapp.feature.subtitlesearch.logic

import io.github.dewfallapp.core.model.DownloadStatus
import io.github.dewfallapp.core.model.SubtitleMoment
import io.github.dewfallapp.core.model.SubtitleSearchResults
import io.github.dewfallapp.core.model.SubtitleSearchVideo
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.core.mvi.MviEffect
import io.github.dewfallapp.core.mvi.MviIntent
import io.github.dewfallapp.core.mvi.MviState
import kotlin.time.Duration

/**
 * One search of the saved subtitles: the field's text, trimmed of spaces at both ends, and a number
 * that grows with each search, so an answer for an older one is dropped. The text is user data, so
 * never log it.
 */
data class SubtitleSearchRequest(val query: String, val number: Long)

/** What the area under the search field shows. */
sealed interface SubtitleResultsArea {
    /** Nothing to search: an empty field, or a text with no letter or digit. */
    data object BeforeSearch : SubtitleResultsArea

    /**
     * A search found lines in [videos], newest watched first. [hasMore] says that more lines
     * matched than the search returns.
     */
    data class Results(
        val query: String,
        val videos: List<SubtitleSearchVideo>,
        val hasMore: Boolean,
    ) : SubtitleResultsArea

    /** A search of [query] found no line. */
    data class NoResults(val query: String) : SubtitleResultsArea

    /** A search threw, because the phone's database couldn't be read. */
    data object Failed : SubtitleResultsArea
}

/** A tapped [moment] of the video with [videoId]. Both are user data, so never log them. */
data class TappedMoment(val videoId: VideoId, val moment: SubtitleMoment)

/**
 * The Search subtitles screen's state.
 *
 * [text] is the field's last text, as the field sent it, so the same text again changes nothing.
 * [request] is the latest search, or null when the text has nothing to search; [results] shows the
 * answer of an earlier search until the latest one answers, so the list doesn't flash while the
 * user types. [lastRequestNumber] lives outside both, so every search gets a new number.
 *
 * [coveredCount] is how many watched videos have saved subtitles, or null until the phone answers
 * and after a read that fails. [downloads] and [keptIds] hold what the cards show of each video,
 * empty until the phone answers and while they can't be read. [tapped] is the tapped moment while
 * the ViewModel checks whether its video can play, and null otherwise. The text, the results, the
 * moment and the IDs are user data, so never log them.
 */
data class SubtitleSearchState(
    val text: String = "",
    val lastRequestNumber: Long = 0,
    val request: SubtitleSearchRequest? = null,
    val results: SubtitleResultsArea = SubtitleResultsArea.BeforeSearch,
    val coveredCount: Int? = null,
    val downloads: Map<VideoId, DownloadStatus> = emptyMap(),
    val keptIds: Set<VideoId> = emptySet(),
    val tapped: TappedMoment? = null,
) : MviState {
    /** The download status of the video with [id]: not downloaded when the phone has no row. */
    fun downloadOf(id: VideoId): DownloadStatus = downloads[id] ?: DownloadStatus.NotDownloaded
}

/** What happens on the Search subtitles screen. */
sealed interface SubtitleSearchIntent : MviIntent {
    /**
     * The field holds [text], because the user typed, cleared or pasted, or because the screen came
     * back with its saved text. The search waits until the user stops typing.
     */
    data class QueryChanged(val text: String) : SubtitleSearchIntent

    /** The user pressed the keyboard's search key or Enter. The search runs at once. */
    data object Submit : SubtitleSearchIntent

    /**
     * The set of watched videos with saved subtitles has [count] videos. The ViewModel compares the
     * set itself, and sends [SearchAgain] when it changed.
     */
    data class CoveredChanged(val count: Int) : SubtitleSearchIntent

    /** The read of the watched videos with saved subtitles threw. */
    data object CoveredUnreadable : SubtitleSearchIntent

    /**
     * The videos the search covers changed, so the current text is searched again at once, for
     * results that follow watch marks, saves and deletes.
     */
    data object SearchAgain : SubtitleSearchIntent

    /** The search numbered [number] found [results]. */
    data class SearchFinished(val number: Long, val results: SubtitleSearchResults) :
        SubtitleSearchIntent

    /** The search numbered [number] threw. */
    data class SearchFailed(val number: Long) : SubtitleSearchIntent

    /** The phone answered every video's download status. */
    data class DownloadsChanged(val statuses: Map<VideoId, DownloadStatus>) : SubtitleSearchIntent

    /** The read of the download statuses threw, so the cards say "Not downloaded". */
    data object DownloadsUnreadable : SubtitleSearchIntent

    /** The phone answered which videos the user keeps. */
    data class KeptRead(val ids: Set<VideoId>) : SubtitleSearchIntent

    /** The read of the kept videos threw, so the cards show no "Kept". */
    data object KeptUnreadable : SubtitleSearchIntent

    /** What happens to a tapped moment, from the tap until it opens something. */
    sealed interface OfTap : SubtitleSearchIntent

    /** The user tapped a moment. While an earlier tap is checked, this one changes nothing. */
    data class MomentTapped(val tap: TappedMoment) : OfTap

    /**
     * The check of [tap] ended: [canPlay] says whether the phone has confirmed internet access or
     * the video's files.
     */
    data class MomentChecked(val tap: TappedMoment, val canPlay: Boolean) : OfTap

    /**
     * The user opened something else from the screen, so a tap that is still checked opens nothing
     * when they come back.
     */
    data object OpenedElsewhere : OfTap
}

/** What the Search subtitles screen opens once a tapped moment was checked. */
sealed interface SubtitleSearchEffect : MviEffect {
    /** Opens the video with [videoId] at [start]. */
    data class OpenVideo(val videoId: VideoId, val start: Duration) : SubtitleSearchEffect

    /** Opens the saved subtitles around the tapped moment. */
    data class OpenText(val tap: TappedMoment) : SubtitleSearchEffect
}
