package io.github.dewfallapp.core.data.cleanup

import io.github.dewfallapp.core.database.CleanupDao
import io.github.dewfallapp.core.database.DownloadEntity
import io.github.dewfallapp.core.model.CleanupSettings
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.core.model.WatchedCleanup
import java.io.IOException
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf

/** Cleanup settings that the test sets: [forCleanup] for cleanup, and the screens get the same. */
internal class FakeCleanupSettings(initial: CleanupSettings? = CleanupSettings.DEFAULT) :
    CleanupSettingsRepository {
    val forCleanup = MutableStateFlow(initial)

    override val settings: Flow<CleanupSettings> = MutableStateFlow(CleanupSettings.DEFAULT)

    override val settingsForCleanup: Flow<CleanupSettings?> = forCleanup

    override suspend fun setWatched(choice: WatchedCleanup) = error("Not used")

    override suspend fun setClearUnwatched(on: Boolean) = error("Not used")
}

/** The player's held video, which the test sets. */
internal class FakeHeldVideo(initial: VideoId? = null) : HeldVideo {
    override val video = MutableStateFlow(initial)
}

/** A night record in memory, whose read or write can fail. */
internal class FakeCleanupNight(
    var stored: Instant? = null,
    var failReads: Boolean = false,
    var failWrites: Boolean = false,
) : CleanupNight {
    val writes = mutableListOf<Instant>()
    var reads = 0

    override suspend fun read(): Instant? {
        reads++
        if (failReads) throw IOException("unreadable")
        return stored
    }

    override suspend fun write(start: Instant) {
        if (failWrites) throw IOException("full disk")
        writes += start
        stored = start
    }
}

/**
 * Records cleanup's deletes as text, which return [rows] or throw [failure], once the test lets
 * [gate] go, and gives [watchedFinished] as the watched IDs.
 */
internal class FakeCleanupDao(
    private val rows: List<DownloadEntity> = emptyList(),
    private val failure: Throwable? = null,
    private val gate: CompletableDeferred<Unit>? = null,
    private val watchedFinished: Flow<List<String>> = flowOf(emptyList()),
) : CleanupDao() {
    val calls = mutableListOf<String>()

    override suspend fun removeForCleanup(
        watchedBefore: Instant?,
        unwatchedBefore: Instant?,
        held: String?,
    ): List<DownloadEntity> {
        calls += "removeForCleanup $watchedBefore $unwatchedBefore $held"
        gate?.await()
        failure?.let { throw it }
        return rows
    }

    override suspend fun cleanupCandidates(
        watchedBefore: Instant?,
        unwatchedBefore: Instant?,
        held: String?,
    ) = error("Not used")

    override suspend fun deleteDownloaded(videoIds: List<String>) = error("Not used")

    override suspend fun deleteSpaceWait() = error("Not used")

    override suspend fun clearSpaceWaitBytes() = error("Not used")

    override fun watchedFinishedIds(): Flow<List<String>> = watchedFinished
}
