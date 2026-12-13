package io.github.dewfallapp.core.data.subtitles

import io.github.dewfallapp.core.model.SubtitleRetention
import kotlinx.coroutines.flow.Flow

/**
 * How long saved subtitles are kept, Settings' "Keep subtitles for", kept on the phone in the
 * settings store. See the transcript-search and settings specs in openspec/ and ADR 0013. The
 * choice is user data under ADR 0007, so never log it.
 */
interface SubtitleRetentionRepository {
    /**
     * The choice, for the screens: the default for a missing key, for a stored value that matches
     * no choice, and while the settings can't be read, so a screen always has a choice to show. It
     * emits again when the user changes it, and when the settings can be read again. Only an
     * IOException, which is how the settings store reports a read it can't do, counts as
     * unreadable: any other exception is thrown to the collector.
     */
    val retention: Flow<SubtitleRetention>

    /**
     * The choice, for the overnight deletion and the export: as [retention], but null while the
     * settings can't be read and while the stored value matches no choice, so nothing is deleted or
     * exported on a guess. It goes on after a failed read, so a later read or change still reaches
     * it. Only an IOException counts as unreadable: any other exception is thrown to the collector.
     */
    val retentionForDeletion: Flow<SubtitleRetention?>

    /**
     * Saves the choice. The write runs in the app-wide scope, so it finishes after its caller is
     * cancelled. A write that fails is logged and not thrown.
     */
    suspend fun setRetention(choice: SubtitleRetention)
}
