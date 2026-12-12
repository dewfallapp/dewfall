package io.github.dewfallapp.core.download

import io.github.dewfallapp.core.data.download.ChosenFormat
import io.github.dewfallapp.core.data.download.ChosenFormats
import io.github.dewfallapp.core.data.download.DownloadFileKind
import io.github.dewfallapp.core.data.download.DownloadFiles
import io.github.dewfallapp.core.data.download.DownloadQueue
import io.github.dewfallapp.core.data.download.DownloadSpace
import io.github.dewfallapp.core.data.download.QueuedDownload
import io.github.dewfallapp.core.data.download.SpaceBudget
import io.github.dewfallapp.core.data.media.ProgressiveMediaCalls
import io.github.dewfallapp.core.data.playback.StreamLinksRepository
import io.github.dewfallapp.core.data.subtitles.SubtitleSaves
import io.github.dewfallapp.core.logging.LogField
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.DownloadFailure
import io.github.dewfallapp.core.model.DownloadProgress
import io.github.dewfallapp.core.model.FormatChoice
import io.github.dewfallapp.core.model.MediaRequestRefused
import io.github.dewfallapp.core.model.StreamLinks
import io.github.dewfallapp.core.model.YouTubeResult
import io.github.dewfallapp.core.model.chooseDownloadFormats
import java.io.IOException
import javax.inject.Inject
import javax.inject.Provider
import kotlin.time.Duration.Companion.seconds
import kotlin.time.TimeSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import okhttp3.Call

/** The first HTTP status of a server error. */
private const val SERVER_ERROR = 500

/** The least free space a download of unknown size starts or goes on with. */
private const val MIN_FREE_BYTES = 1024L * 1024

/** How often, at most, progress is written between the ends of ranges. */
private val PROGRESS_EVERY = 1.seconds

/** One file of a download: what it holds, its format, and the link it comes from now. */
internal data class PlannedFile(
    val kind: DownloadFileKind,
    val format: ChosenFormat,
    val url: String,
)

/**
 * Downloads one video that the runner claimed: it fetches the links, chooses the formats or keeps
 * the chosen ones, writes each file with [FormatWriter] through the YouTube layer's media requests,
 * fetches new links when one expires, handles every failure of the architecture's table through
 * [DownloadOutcomes], saves the thumbnail with [ThumbnailSaver] before the download finishes, and
 * saves the video's subtitles with [SubtitleSaves] after, in the same attempt. For a download the
 * app started by itself, it stops before a file or a range that could take the space past the
 * storage limit, through [DownloadSpace]. See docs/architecture.md#downloads-and-cleanup.
 */
internal class VideoDownloader
@Inject
constructor(
    private val queue: DownloadQueue,
    private val streamLinks: StreamLinksRepository,
    private val files: DownloadFiles,
    @ProgressiveMediaCalls private val mediaCalls: Provider<Call.Factory>,
    private val decoding: FormatDecoding,
    private val freeSpace: FreeSpace,
    private val writer: FormatWriter,
    private val outcomes: DownloadOutcomes,
    private val thumbnails: ThumbnailSaver,
    private val space: DownloadSpace,
    private val subtitles: SubtitleSaves,
    logger: Logger,
    private val time: TimeSource,
) {
    private val log = logger.withTag("Downloads")

    /**
     * Downloads [item], and says what the run does next, whatever goes wrong. [bytes] records
     * whether new bytes arrived, which the runner also reads when a stop cancels the attempt.
     */
    @Suppress("TooGenericExceptionCaught")
    suspend fun attempt(
        item: QueuedDownload,
        report: RunReport,
        bytes: NewBytes = NewBytes(),
    ): Step {
        return try {
            download(item, bytes, report)
        } catch (e: CancellationException) {
            throw e
        } catch (e: MediaRequestRefused) {
            // The YouTube layer refused to send a request, which only an update fixes.
            log.warn("Download request refused", LogField.state("reason", e.reason))
            outcomes.youTubeTrouble(bytes.of(item))
        } catch (e: UnexpectedAnswer) {
            log.warn("Download answer unexpected", LogField.count("status", e.status))
            // A server error passes, like a lost connection. Any other answer means YouTube
            // changed something, which counts as YouTube's trouble.
            if (e.status >= SERVER_ERROR) {
                outcomes.waitForNetwork(bytes.of(item), e)
            } else {
                outcomes.youTubeTrouble(bytes.of(item))
            }
        } catch (e: IOException) {
            if (freeSpace.usableBytes(files.root) < MIN_FREE_BYTES) {
                outcomes.failed(item, DownloadFailure.NO_SPACE, keepBytes = true)
            } else {
                outcomes.waitForNetwork(bytes.of(item), e)
            }
        } catch (e: Exception) {
            // Anything else, such as a database that throws, waits for the next run.
            log.warn("Download failed on the phone", error = e)
            queue.backToWaiting(item.videoId, bytes.of(item).youtubeTries)
            Step.RETRY
        }
    }

    private suspend fun download(item: QueuedDownload, bytes: NewBytes, report: RunReport): Step =
        when (val result = streamLinks.streamLinks(item.videoId)) {
            is YouTubeResult.Failure -> outcomes.youTubeFailure(bytes.of(item), result.error)
            is YouTubeResult.Success -> {
                val links = result.value
                val saved = item.chosen
                val savedPlan = saved?.let { planFor(links, it) }
                when {
                    saved != null && savedPlan != null ->
                        writeAll(item, saved, savedPlan, bytes, report)
                    // A pause came in between, which keeps the row and its files together.
                    saved != null && !queue.clearFormats(item.videoId) -> Step.NEXT
                    else -> {
                        // No formats chosen, or new links without them: the files start
                        // again, from an empty folder, so no old file passes for a new one.
                        if (!files.delete(item.folder)) {
                            throw IOException("A download's old files couldn't be deleted")
                        }
                        val fresh = item.copy(chosen = null, downloadedBytes = 0)
                        val chosen = chooseFrom(links)
                        if (chosen == null) {
                            outcomes.failed(bytes.of(fresh), DownloadFailure.UNAVAILABLE)
                        } else {
                            queue.setFormats(item.videoId, chosen)
                            val plan = checkNotNull(planFor(links, chosen))
                            writeAll(fresh, chosen, plan, bytes, report)
                        }
                    }
                }
            }
        }

    /**
     * Writes every file of [firstPlan], fetching new links once when one expires, and again only
     * after new bytes, and marks the download done.
     */
    private suspend fun writeAll(
        item: QueuedDownload,
        chosen: ChosenFormats,
        firstPlan: List<PlannedFile>,
        bytes: NewBytes,
        report: RunReport,
    ): Step {
        var plan = firstPlan
        var index = 0
        var refreshedAt: Long? = null
        var step: Step? = null
        while (step == null && index < plan.size) {
            val budget = if (item.byApp) budgetFor(item, plan, index) else null
            step = stepBeforeFile(item, plan, index, budget, bytes)
            if (step == null) {
                try {
                    write(item, plan, plan[index], bytes, report, budget)
                    index++
                } catch (_: BudgetReached) {
                    // The stop can come before a progress write, so the row first records the
                    // bytes on the phone, which the other downloads' space is counted from. Only a
                    // download with a budget can reach it.
                    queue.setProgress(item.videoId, files.bytesOnDisk(item.folder, plan))
                    step = outcomes.waitForSpace(bytes.of(item), budget?.limitRead())
                } catch (_: LinkRefused) {
                    val onDisk = files.bytesOnDisk(item.folder, plan)
                    if (refreshedAt == onDisk) {
                        step = outcomes.youTubeTrouble(bytes.of(item))
                    } else {
                        refreshedAt = onDisk
                        val refreshed = refresh(item, chosen, bytes, report)
                        plan = refreshed.first ?: plan
                        step = refreshed.second
                    }
                } catch (e: IOException) {
                    // A write that failed while the storage can't hold the rest of the files
                    // fails for space. Any other error goes on to the attempt's handling.
                    val noSpace =
                        e !is UnexpectedAnswer &&
                            e !is MediaRequestRefused &&
                            freeSpace.usableBytes(files.root) <
                                files.needed(item.folder, plan.drop(index))
                    if (!noSpace) throw e
                    step = outcomes.failed(item, DownloadFailure.NO_SPACE, keepBytes = true)
                }
            }
        }
        return step ?: finishWithinLimit(item, plan, bytes, report)
    }

    /**
     * New links for [chosen]: the new plan, or the step that ends this download, when the links
     * failed or no longer have the chosen formats, after which the files start again.
     */
    private suspend fun refresh(
        item: QueuedDownload,
        chosen: ChosenFormats,
        bytes: NewBytes,
        report: RunReport,
    ): Pair<List<PlannedFile>?, Step?> =
        when (val result = streamLinks.streamLinks(item.videoId)) {
            is YouTubeResult.Failure ->
                null to outcomes.youTubeFailure(bytes.of(item), result.error)
            is YouTubeResult.Success -> {
                val plan = planFor(result.value, chosen)
                // Without the chosen formats, download() starts the files again.
                if (plan != null) plan to null else null to download(item, bytes, report)
            }
        }

    /**
     * Writes [file] to its part, then renames it, unless it is already complete. With a [budget],
     * the writer stops before a range that could pass it.
     */
    private suspend fun write(
        item: QueuedDownload,
        plan: List<PlannedFile>,
        file: PlannedFile,
        bytes: NewBytes,
        report: RunReport,
        budget: SpaceBudget?,
    ) {
        val complete = files.complete(item.folder, file.kind, file.format.mimeType)
        if (complete.exists()) return
        val part = files.part(item.folder, file.kind)
        val before = plan.takeWhile { it != file }.sumOf { files.bytesOf(item.folder, it) }
        val total = totalOf(plan)
        val start = if (part.exists()) part.length() else 0L
        var lastWrite = time.markNow()
        writer.write(file.url, part, file.format.bytes, mediaCalls.get(), budget) {
            written,
            rangeEnded ->
            if (written > start) bytes.arrived = true
            if (rangeEnded || lastWrite.elapsedNow() >= PROGRESS_EVERY) {
                lastWrite = time.markNow()
                val progress = DownloadProgress(before + written, total)
                queue.setProgress(item.videoId, progress.downloadedBytes)
                report.progress(progress)
            }
        }
        if (!part.renameTo(complete)) throw IOException("A download's file couldn't be renamed")
    }

    /**
     * Saves the thumbnail, then marks the download done with its media files' bytes only, because
     * RoomPlayableDownloads checks that those files add up to the recorded bytes, then saves the
     * video's subtitles. A thumbnail or subtitles that can't be saved don't hold the download back.
     */
    @Suppress("TooGenericExceptionCaught")
    private suspend fun finish(
        item: QueuedDownload,
        plan: List<PlannedFile>,
        report: RunReport,
    ): Step {
        thumbnails.save(item)
        val bytes = files.bytesOnDisk(item.folder, plan)
        // A stop that comes while the row turns DOWNLOADED must still leave the subtitle save
        // recorded, so the overnight work tries it. A download that a pause or a removal took
        // before this write isn't finished, so it asks for no save.
        val finished =
            withContext(NonCancellable) {
                queue.finish(item.videoId, bytes).also {
                    if (it) subtitles.recordDownload(item.videoId)
                }
            }
        report.progress(DownloadProgress(bytes, bytes))
        log.info("Download finished")
        // The download is done, so a stop or a removal from here on only stops the save, which
        // then waits for the overnight work. Anything else it throws must not reach `attempt`,
        // which would put a finished download back in the queue.
        if (finished) {
            try {
                subtitles.afterDownload(item.videoId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.warn("Subtitle save failed", error = e)
            }
        }
        return Step.NEXT
    }

    private fun chooseFrom(links: StreamLinks): ChosenFormats? =
        chooseDownloadFormats(links, decoding::videoDecoding, decoding::audioDecodes).toChosen()

    /**
     * Finishes the download, unless the app started it by itself and the storage limit, read again
     * after its last file, no longer leaves room for the thumbnail that `finish` saves, such as
     * when the user lowered the limit during the last range, or it can't be read. The download then
     * keeps its files and waits for space, after the row records the bytes on the phone, as at the
     * other two stops, since a process that ended between the last bytes and their progress write
     * leaves the row behind them. A thumbnail already on the phone needs no room.
     */
    private suspend fun finishWithinLimit(
        item: QueuedDownload,
        plan: List<PlannedFile>,
        bytes: NewBytes,
        report: RunReport,
    ): Step {
        val needsRoom = item.byApp && !files.thumbnail(item.folder).isFile
        val budget = if (needsRoom) budgetFor(item, plan, plan.size) else null
        return if (budget != null && budget.left() < 0) {
            queue.setProgress(item.videoId, files.bytesOnDisk(item.folder, plan))
            outcomes.waitForSpace(bytes.of(item), budget.limitRead())
        } else {
            finish(item, plan, report)
        }
    }

    /**
     * What ends the download before the file at [index] of [plan]: with a [budget], a file that the
     * budget can't let start, or a storage that can't hold the rest of its files. Null when the
     * file may start. The budget comes first, because making room may make Android clear other
     * apps' cache, which a download that the limit stops must not cause.
     */
    private suspend fun stepBeforeFile(
        item: QueuedDownload,
        plan: List<PlannedFile>,
        index: Int,
        budget: SpaceBudget?,
        bytes: NewBytes,
    ): Step? =
        when {
            budget != null &&
                budget.left() < files.startNeeds(item.folder, plan[index], writer.rangeBytes) -> {
                // As at a stop during a file, the row first records the bytes on the phone.
                queue.setProgress(item.videoId, files.bytesOnDisk(item.folder, plan))
                outcomes.waitForSpace(bytes.of(item), budget.limitRead())
            }
            outOfSpace(item, plan.drop(index)) ->
                outcomes.failed(item, DownloadFailure.NO_SPACE, keepBytes = true)
            else -> null
        }

    /**
     * The budget under the storage limit for the file at [index] of [plan], for a download the app
     * started by itself: it reserves the download's files on the phone, as they are, not as last
     * recorded, the known rest of the later files and the thumbnail that finish saves, so the
     * budget left is what the file at [index] may still take.
     */
    private suspend fun budgetFor(
        item: QueuedDownload,
        plan: List<PlannedFile>,
        index: Int,
    ): SpaceBudget {
        val later = plan.drop(index + 1).sumOf { files.knownRest(item.folder, it) }
        val reserve = files.bytesOnDisk(item.folder, plan) + later + MAX_IMAGE_BYTES
        return space.budgetFor(item.videoId, reserve)
    }

    /**
     * Whether the storage can't hold what is still to come of [plan], even after Android cleared
     * the cache it may clear for the app.
     */
    private fun outOfSpace(item: QueuedDownload, plan: List<PlannedFile>): Boolean =
        !freeSpace.makeRoom(files.root, files.needed(item.folder, plan))
}

/** The bytes still to come of [plan] for the download in [folder], and at least a megabyte. */
private fun DownloadFiles.needed(folder: String, plan: List<PlannedFile>): Long {
    val remaining = plan.sumOf { file ->
        val size = file.format.bytes ?: MIN_FREE_BYTES
        (size - bytesOf(folder, file)).coerceAtLeast(0)
    }
    return maxOf(remaining, MIN_FREE_BYTES)
}

/**
 * The bytes still to come of [file] for the download in [folder], or 0 when YouTube didn't give its
 * size. The budget reserves it for the later files, so a later file of unknown size reserves
 * nothing, and is checked when it starts, through startNeeds, and then range by range.
 */
private fun DownloadFiles.knownRest(folder: String, file: PlannedFile): Long =
    file.format.bytes?.let { (it - bytesOf(folder, file)).coerceAtLeast(0) } ?: 0

/**
 * What [file] of the download in [folder] needs of the storage limit's budget to start: its known
 * rest when YouTube gave its size, nothing when it is complete on the phone, as write skips it, and
 * otherwise the writer's first range of [rangeBytes], which the writer stops before when the budget
 * can't hold it.
 */
private fun DownloadFiles.startNeeds(folder: String, file: PlannedFile, rangeBytes: Long): Long =
    when {
        file.format.bytes != null -> knownRest(folder, file)
        complete(folder, file.kind, file.format.mimeType).exists() -> 0
        else -> rangeBytes
    }

/** The bytes of [plan]'s files on the phone, complete or not. */
private fun DownloadFiles.bytesOnDisk(folder: String, plan: List<PlannedFile>): Long = plan.sumOf {
    bytesOf(folder, it)
}

/** The bytes of [file] on the phone, complete or not. */
private fun DownloadFiles.bytesOf(folder: String, file: PlannedFile): Long {
    val complete = complete(folder, file.kind, file.format.mimeType)
    val part = part(folder, file.kind)
    return when {
        complete.exists() -> complete.length()
        part.exists() -> part.length()
        else -> 0
    }
}

/** The formats a download keeps for this choice, or null when it keeps none. */
private fun FormatChoice.toChosen(): ChosenFormats? =
    when (this) {
        is FormatChoice.Separate -> {
            ChosenFormats(
                ChosenFormat(video.itag, video.mimeType, video.contentLength),
                ChosenFormat(audio.itag, audio.mimeType, audio.contentLength, audio.track?.id),
            )
        }
        is FormatChoice.Combined -> {
            ChosenFormats(ChosenFormat(video.itag, video.mimeType, video.contentLength), null)
        }
        is FormatChoice.Live,
        FormatChoice.NotDecodable -> null
    }

/** The files to write for [chosen], from [links], or null when the links lack a chosen format. */
internal fun planFor(links: StreamLinks, chosen: ChosenFormats): List<PlannedFile>? {
    val video = links.videoFormats.firstOrNull { it.itag == chosen.video.itag }
    val audio = chosen.audio
    // Formats of different sound tracks share an itag, so the track finds the chosen one.
    val audioLink = audio?.let { wanted ->
        links.audioFormats.firstOrNull { it.itag == wanted.itag && it.track?.id == wanted.track }
    }
    return when {
        video == null -> null
        audio == null -> listOf(PlannedFile(DownloadFileKind.MEDIA, chosen.video, video.url))
        audioLink == null -> null
        else -> {
            listOf(
                PlannedFile(DownloadFileKind.VIDEO, chosen.video, video.url),
                PlannedFile(DownloadFileKind.AUDIO, audio, audioLink.url),
            )
        }
    }
}

/** The size of every file in [plan], or null if one is unknown. */
private fun totalOf(plan: List<PlannedFile>): Long? =
    if (plan.all { it.format.bytes != null }) plan.sumOf { it.format.bytes ?: 0 } else null

/**
 * Whether new bytes of a download arrived in this attempt. A links call that YouTube answers
 * doesn't show that its files can be read, so only new bytes start the tries in a row that YouTube
 * blocked or broke again from 0.
 */
internal class NewBytes {
    /** Written by the attempt and read by the runner after a stop, on other threads. */
    @Volatile var arrived = false

    /** [item], with its tries from 0 when new bytes arrived. */
    fun of(item: QueuedDownload): QueuedDownload =
        if (arrived) item.copy(youtubeTries = 0) else item
}
