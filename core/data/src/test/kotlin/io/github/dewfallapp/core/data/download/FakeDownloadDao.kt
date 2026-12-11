package io.github.dewfallapp.core.data.download

import io.github.dewfallapp.core.data.database.FixedClock
import io.github.dewfallapp.core.data.storage.StorageLimitRepository
import io.github.dewfallapp.core.database.DownloadDao
import io.github.dewfallapp.core.database.DownloadEntity
import io.github.dewfallapp.core.database.DownloadFolderDao
import io.github.dewfallapp.core.database.DownloadHistoryEntity
import io.github.dewfallapp.core.database.DownloadState
import io.github.dewfallapp.core.database.SpaceWaitRow
import io.github.dewfallapp.core.logging.LogLevel
import io.github.dewfallapp.core.logging.LogWriter
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.DownloadFailure
import io.github.dewfallapp.core.model.VideoKind
import java.io.File
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.UnconfinedTestDispatcher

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
 * The record of the wait for space over [dao] and [limits], as the app builds it, with the
 * repository's files in [root], for the tests that follow a wait from a raise to its end.
 */
// UnconfinedTestDispatcher is still marked experimental.
@OptIn(ExperimentalCoroutinesApi::class)
internal fun spaceWaitRecord(
    dao: FakeDownloadDao,
    limits: StorageLimitRepository,
    scope: CoroutineScope,
    root: File,
): RoomSpaceWaitRecord {
    val repository =
        RoomDownloadsRepository(
            dao,
            dao,
            object : DownloadScheduler {
                override fun start() = Unit
            },
            FixedClock(Instant.parse("2026-12-11T12:00:00Z")),
            { "folder-1" },
            DownloadFiles(root),
            scope,
            UnconfinedTestDispatcher(),
            limits,
            Logger(LogWriter { _, _, _ -> }, LogLevel.DEBUG),
        )
    return RoomSpaceWaitRecord(repository, dao, limits, scope)
}

/** No wait for space, and no app's download. */
internal val NO_SPACE_WAIT = SpaceWaitRow(exists = false, holds = false, notified = false, 0)

/**
 * Records the repository's calls as text, answers its reads with [rows], or throws [rowError] from
 * `row`, and can hold a write until the test lets it go. [downloadFlow], when given, replaces the
 * one video's Flow of its row, [finishedFolders] the finished downloads' folders, and [spaceWait]
 * the wait for space. [endError], when given, is what ending the wait throws, each time, and the
 * next [failedEnds] ends of the wait throw too. With [waitRow], the wait is a row that the ends and
 * the mark change, as the database's transactions would. The engine's calls aren't used here.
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
    private val spaceWait: Flow<SpaceWaitRow> = flowOf(NO_SPACE_WAIT),
    private val endError: Throwable? = null,
    private val waitRow: MutableStateFlow<SpaceWaitRow>? = null,
    var failedEnds: Int = 0,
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

    override fun spaceWait(): Flow<SpaceWaitRow> = waitRow ?: spaceWait

    override suspend fun endSpaceWait() {
        calls += "endSpaceWait"
        failIfAsked()
        waitRow?.value = NO_SPACE_WAIT
    }

    override suspend fun endSpaceWaitIfOver(limitBytes: Long?) {
        calls += "endSpaceWaitIfOver $limitBytes"
        failIfAsked()
        waitRow?.update { it.endedIfOver(limitBytes) }
    }

    override suspend fun spaceWaitIs(id: Long) = error("Not used")

    override suspend fun endSpaceWaitIfOver(id: Long, limitBytes: Long?) {
        calls += "endSpaceWaitIfOver $id $limitBytes"
        failIfAsked()
        waitRow?.update { if (it.id == id) it.endedIfOver(limitBytes) else it }
    }

    private fun SpaceWaitRow.endedIfOver(limitBytes: Long?): SpaceWaitRow {
        val met = this.limitBytes
        val raised = limitBytes != null && met != null && limitBytes > met
        return if (exists && (!holds || raised)) NO_SPACE_WAIT else this
    }

    override suspend fun endSpaceWaitUnder(limitBytes: Long) {
        calls += "endSpaceWaitUnder $limitBytes"
        failIfAsked()
        waitRow?.update {
            val met = it.limitBytes
            if (it.exists && (met == null || met < limitBytes)) NO_SPACE_WAIT else it
        }
    }

    override suspend fun markSpaceWaitNotified(id: Long): Int {
        calls += "markSpaceWaitNotified $id"
        waitRow?.update { if (it.id == id) it.copy(notified = true) else it }
        return 1
    }

    private fun failIfAsked() {
        endError?.let { throw it }
        if (failedEnds > 0) {
            failedEnds--
            throw IllegalStateException("The database can't be written")
        }
    }

    override suspend fun spaceWaitUnderLimit(limitBytes: Long?) = error("Not used")

    override suspend fun spaceWaitBelow(limitBytes: Long) = error("Not used")

    override suspend fun deleteSpaceWait() = error("Not used")

    override suspend fun clearSpaceWaitBytes() = error("Not used")

    override suspend fun spaceWaitHolds() = error("Not used")
}
