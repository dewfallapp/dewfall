package io.github.dewfallapp.core.data.subtitles

import io.github.dewfallapp.core.database.SubtitlesDao
import javax.inject.Inject
import kotlin.time.Instant
import kotlinx.coroutines.flow.first

/**
 * Deletes the saved subtitles, and the records of videos without subtitles, that Settings' "Keep
 * subtitles for" makes old, as the transcript-search spec's "Saved subtitles are kept for the
 * chosen time" says. The overnight work runs it after cleanup. It sends nothing anywhere.
 */
fun interface OldSubtitles {
    /**
     * Deletes what is old for the run that started at [runStart], and returns how many videos'
     * records it deleted: none under "Forever", and none while the choice can't be read. A database
     * failure propagates, and nothing is deleted then.
     */
    suspend fun deleteOld(runStart: Instant): Int
}

/**
 * [OldSubtitles] over the settings store's choice and [SubtitlesDao]'s one delete, which removes a
 * video's lines with its row in one statement. A waiting save keeps its [SAVE_TRIES] tries.
 */
internal class RoomOldSubtitles
@Inject
constructor(
    private val retention: SubtitleRetentionRepository,
    private val subtitlesDao: SubtitlesDao,
) : OldSubtitles {
    override suspend fun deleteOld(runStart: Instant): Int {
        val cutoff = retention.retentionForDeletion.first()?.cutoff(runStart) ?: return 0
        return subtitlesDao.deleteOlderThan(cutoff, SAVE_TRIES)
    }
}
