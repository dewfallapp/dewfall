package io.github.dewfallapp.core.data.download

import io.github.dewfallapp.core.database.DownloadDao
import io.github.dewfallapp.core.database.DownloadEntity
import io.github.dewfallapp.core.database.DownloadFolderDao
import io.github.dewfallapp.core.database.DownloadHistoryEntity
import io.github.dewfallapp.core.database.DownloadState
import io.github.dewfallapp.core.model.DownloadFailure
import io.github.dewfallapp.core.model.VideoKind
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

/** A made-up row of the video [videoId], in [state]. */
internal fun row(
    videoId: String = "aaaaaaaaaaa",
    state: DownloadState = DownloadState.WAITING,
    failure: DownloadFailure? = null,
    videoItag: Int? = null,
    videoBytes: Long? = null,
    audioItag: Int? = null,
    audioBytes: Long? = null,
    downloadedBytes: Long = 0,
    folder: String = "folder-1",
) =
    DownloadEntity(
        videoId = videoId,
        folder = folder,
        title = "A video",
        channelId = "UCaaaaaaaaaaaaaaaaaaaaaa",
        channelName = "Kettle and Crumb",
        durationMs = 600_000,
        publishedAt = null,
        publishedApproximate = false,
        kind = VideoKind.VIDEO,
        thumbnails = emptyList(),
        state = state,
        failure = failure,
        requestedAt = Instant.parse("2026-11-26T09:00:00Z"),
        videoItag = videoItag,
        videoMime = videoItag?.let { "video/mp4" },
        videoBytes = videoBytes,
        audioItag = audioItag,
        audioMime = audioItag?.let { "audio/webm" },
        audioBytes = audioBytes,
        audioTrack = null,
        downloadedBytes = downloadedBytes,
        youtubeTries = 0,
        updatedAt = Instant.parse("2026-11-26T09:00:00Z"),
    )

/**
 * Records the repository's calls as text, answers its reads with [rows], or throws [rowError] from
 * `row`, and can hold a write until the test lets it go. [downloadFlow], when given, replaces the
 * one video's Flow of its row, and [finishedFolders] the finished downloads' folders. Cleanup's
 * delete returns [cleanupRows], or throws [cleanupError], and [watchedFinished] is its Flow of
 * watched IDs. The engine's calls aren't used here.
 */
internal class FakeDownloadDao(
    private val rows: List<DownloadEntity> = emptyList(),
    private val requested: Boolean = true,
    private val gate: CompletableDeferred<Unit>? = null,
    private val bytesInUse: Flow<Long> = flowOf(rows.sumOf { it.downloadedBytes }),
    private val rowError: Throwable? = null,
    private val downloadFlow: Flow<DownloadEntity?>? = null,
    private val finishedFolders: Flow<List<String>> =
        flowOf(rows.filter { it.state == DownloadState.DOWNLOADED }.map { it.folder }),
    private val cleanupRows: List<DownloadEntity> = emptyList(),
    private val cleanupError: Throwable? = null,
    private val watchedFinished: Flow<List<String>> = flowOf(emptyList()),
) : DownloadDao(), DownloadFolderDao {
    val calls = mutableListOf<String>()
    var requestedRow: DownloadEntity? = null

    override fun download(videoId: String): Flow<DownloadEntity?> =
        downloadFlow ?: flowOf(rows.firstOrNull { it.videoId == videoId })

    override fun downloads(): Flow<List<DownloadEntity>> = flowOf(rows)

    override fun bytesInUse(): Flow<Long> = bytesInUse

    override fun finishedFolders(): Flow<List<String>> = finishedFolders

    override suspend fun folders(): List<String> = rows.map { it.folder }

    override fun folderOf(videoId: String): Flow<String?> =
        flowOf(rows.firstOrNull { it.videoId == videoId }?.folder)

    override suspend fun isFolderOwned(folder: String): Boolean = rows.any { it.folder == folder }

    override suspend fun request(download: DownloadEntity): Boolean {
        gate?.await()
        requestedRow = download
        calls += "request ${download.videoId}"
        return requested
    }

    override suspend fun pause(videoId: String, now: Instant): Int {
        gate?.await()
        calls += "pause $videoId $now"
        return 1
    }

    override suspend fun remove(videoId: String): DownloadEntity? {
        gate?.await()
        calls += "remove $videoId"
        return rows.firstOrNull { it.videoId == videoId }
    }

    override suspend fun delete(videoId: String) = error("Not used")

    override suspend fun row(videoId: String): DownloadEntity? {
        gate?.await()
        rowError?.let { throw it }
        return rows.firstOrNull { it.videoId == videoId }
    }

    override suspend fun insertIfAbsent(download: DownloadEntity) = error("Not used")

    override suspend fun insertHistory(history: DownloadHistoryEntity) = error("Not used")

    override suspend fun requeue(videoId: String, now: Instant) = error("Not used")

    override suspend fun removeForCleanup(
        watchedBefore: Instant?,
        unwatchedBefore: Instant?,
        held: String?,
    ): List<DownloadEntity> {
        calls += "removeForCleanup $watchedBefore $unwatchedBefore $held"
        gate?.await()
        cleanupError?.let { throw it }
        return cleanupRows
    }

    override suspend fun cleanupCandidates(
        watchedBefore: Instant?,
        unwatchedBefore: Instant?,
        held: String?,
    ) = error("Not used")

    override suspend fun deleteDownloaded(videoIds: List<String>) = error("Not used")

    override fun watchedFinishedIds(): Flow<List<String>> = watchedFinished
}
