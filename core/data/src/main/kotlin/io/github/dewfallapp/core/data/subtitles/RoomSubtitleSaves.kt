package io.github.dewfallapp.core.data.subtitles

import io.github.dewfallapp.core.data.database.ApplicationScope
import io.github.dewfallapp.core.database.SubtitleLineEntity
import io.github.dewfallapp.core.database.SubtitlesDao
import io.github.dewfallapp.core.database.SubtitlesState
import io.github.dewfallapp.core.database.VideoSubtitlesEntity
import io.github.dewfallapp.core.logging.LogField
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.SubtitleLine
import io.github.dewfallapp.core.model.SubtitleTrack
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.core.model.YouTubeResult
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Clock
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** How one try of a save ended. Only its name is logged. */
internal enum class SaveOutcome {
    /** The subtitles were saved. */
    SAVED,

    /** They were already saved, so the try sent nothing. */
    ALREADY_SAVED,

    /** The video has no track, or its track has no line. */
    NONE,

    /** YouTube says the video is private, removed, restricted, or its channel closed. */
    UNAVAILABLE,

    /**
     * Nothing from YouTube can load right now: no connection, its bot check, or a broken answer.
     */
    YOUTUBE_FAILED,

    /** A failure about this video that may pass, such as a track link that expired twice. */
    VIDEO_FAILED,

    /** The database failed. */
    PHONE_FAILED,

    /**
     * An overnight retry found that the save no longer waits, or had its tries, because another try
     * ended first, so it sent nothing and wrote nothing.
     */
    SKIPPED,
}

/**
 * A save's tries in all, counting the first, after which the overnight work stops trying it, as the
 * transcript-search spec's "A save that fails tries again in the overnight work" says.
 */
internal const val SAVE_TRIES = 6

/**
 * Saves subtitles into the database's `video_subtitles` and `subtitle_lines` tables, through
 * [SubtitlesDao]. A try reads the video's details and lines with [SubtitleReader], and saves them,
 * or records why it couldn't. One [Mutex] runs the tries one at a time in the process, and a try
 * skips a video whose subtitles are already saved, so a watch mark and a finished download of the
 * same video save once. See docs/architecture.md#saving-subtitles.
 */
@Singleton
internal class RoomSubtitleSaves
@Inject
constructor(
    private val subtitlesDao: SubtitlesDao,
    private val reader: SubtitleReader,
    private val clock: Clock,
    @ApplicationScope private val scope: CoroutineScope,
    logger: Logger,
) : SubtitleSaves {
    private val log = logger.withTag("Subtitles")
    private val lock = Mutex()

    override suspend fun afterWatched(videoId: VideoId) {
        if (wantCaught(videoId)) scope.launch { tryCaught(videoId) }
    }

    override suspend fun recordDownload(videoId: VideoId) {
        wantCaught(videoId)
    }

    override suspend fun afterDownload(videoId: VideoId) {
        if (wantCaught(videoId)) tryCaught(videoId)
    }

    override suspend fun retryWaiting() {
        val waiting = subtitlesDao.waiting(SAVE_TRIES)
        var tried = 0
        for (id in waiting) {
            val outcome = trySave(VideoId(id), retry = true)
            if (outcome != SaveOutcome.SKIPPED) tried++
            // Nothing from YouTube loads now, so the rest would fail too, and each try sends.
            if (outcome == SaveOutcome.YOUTUBE_FAILED) break
        }
        log.info(
            "Waiting subtitle saves tried",
            LogField.count("tried", tried),
            LogField.count("waiting", waiting.size),
        )
    }

    /**
     * Records the save of the video with [videoId] as waiting, and says whether it needs a try.
     * Room and SQLite throw several unrelated types when the database fails. The mark or the
     * download that asked for the save has already landed, and must not fail because of it.
     */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun wantCaught(videoId: VideoId): Boolean =
        try {
            subtitlesDao.want(videoId.value)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.warn("Subtitle save not recorded", error = e)
            false
        }

    /**
     * Runs one try, and logs anything it throws but a cancellation, because the app-wide scope has
     * no handler for it.
     */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun tryCaught(videoId: VideoId) {
        try {
            trySave(videoId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.warn("Subtitle save failed", error = e)
        }
    }

    /**
     * Tries to save the subtitles of the video with [videoId] once, and records how it ended.
     * Throws when recording the outcome fails. A [retry] first checks, inside the lock, that the
     * save still waits with fewer than [SAVE_TRIES] tries, because a try that held the lock when
     * the overnight work read the waiting saves may have ended it, and returns SKIPPED otherwise.
     */
    internal suspend fun trySave(videoId: VideoId, retry: Boolean = false): SaveOutcome =
        lock.withLock {
            val row = if (retry) subtitlesDao.state(videoId.value) else null
            val skip = retry && (row?.state != SubtitlesState.WAITING || row.tries >= SAVE_TRIES)
            val outcome = if (skip) SaveOutcome.SKIPPED else attemptOrPhoneFailure(videoId)
            val now = clock.now()
            when (outcome) {
                SaveOutcome.SAVED,
                SaveOutcome.ALREADY_SAVED,
                SaveOutcome.SKIPPED -> Unit
                SaveOutcome.NONE -> subtitlesDao.setNone(videoId.value, now)
                SaveOutcome.UNAVAILABLE -> subtitlesDao.setUnavailable(videoId.value, now)
                SaveOutcome.YOUTUBE_FAILED,
                SaveOutcome.VIDEO_FAILED,
                SaveOutcome.PHONE_FAILED -> subtitlesDao.failed(videoId.value, now)
            }
            if (outcome != SaveOutcome.SKIPPED) {
                log.info("Subtitle save tried", LogField.state("outcome", outcome))
            }
            outcome
        }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun attemptOrPhoneFailure(videoId: VideoId): SaveOutcome =
        try {
            attempt(videoId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.warn("Subtitle save failed on the phone", error = e)
            SaveOutcome.PHONE_FAILED
        }

    private suspend fun attempt(videoId: VideoId): SaveOutcome =
        if (subtitlesDao.state(videoId.value)?.state == SubtitlesState.SAVED) {
            SaveOutcome.ALREADY_SAVED
        } else {
            when (val details = reader.details(videoId)) {
                is YouTubeResult.Failure -> outcomeOf(details.error)
                is YouTubeResult.Success -> readAndSave(videoId, details.value)
            }
        }

    private suspend fun readAndSave(videoId: VideoId, details: Details): SaveOutcome =
        when (val read = reader.read(videoId)) {
            is Read.Lines -> {
                save(videoId, read.track, details, read.lines)
                log.info("Subtitles saved", LogField.count("lines", read.lines.size))
                SaveOutcome.SAVED
            }
            is Read.Ended -> read.outcome
            Read.Expired -> SaveOutcome.VIDEO_FAILED
        }

    private suspend fun save(
        videoId: VideoId,
        track: SubtitleTrack,
        details: Details,
        lines: List<SubtitleLine>,
    ) {
        val now = clock.now()
        val row =
            VideoSubtitlesEntity(
                videoId = videoId.value,
                state = SubtitlesState.SAVED,
                languageTag = track.languageTag,
                autoGenerated = track.isAutoGenerated,
                title = details.title,
                channelId = details.channelId,
                channelName = details.channelName,
                durationMs = details.durationMs,
                thumbnails = details.thumbnails,
                savedAt = now,
                tries = subtitlesDao.state(videoId.value)?.tries ?: 0,
                triedAt = now,
            )
        subtitlesDao.save(
            row,
            lines.map {
                SubtitleLineEntity(
                    videoId = videoId.value,
                    startMs = it.start.inWholeMilliseconds,
                    endMs = it.end.inWholeMilliseconds,
                    text = it.text,
                )
            },
        )
    }
}
