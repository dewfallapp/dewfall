package io.github.dewfallapp.core.download

import io.github.dewfallapp.core.data.download.DownloadFileKind
import io.github.dewfallapp.core.data.download.DownloadFiles
import io.github.dewfallapp.core.data.download.DownloadSpace
import io.github.dewfallapp.core.data.download.SpaceBudget
import io.github.dewfallapp.core.data.playback.StreamLinksRepository
import io.github.dewfallapp.core.data.subtitles.SubtitleSaves
import io.github.dewfallapp.core.logging.LogLevel
import io.github.dewfallapp.core.logging.LogWriter
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.AudioFormat
import io.github.dewfallapp.core.model.Decoding
import io.github.dewfallapp.core.model.DownloadProgress
import io.github.dewfallapp.core.model.StorageLimit
import io.github.dewfallapp.core.model.StreamLinks
import io.github.dewfallapp.core.model.Thumbnail
import io.github.dewfallapp.core.model.VideoFormat
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.core.model.YouTubeResult
import java.nio.file.Files
import java.util.Collections
import javax.inject.Provider
import kotlin.time.TestTimeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

internal val FIRST = VideoId("aaaaaaaaaaa")
internal val SECOND = VideoId("bbbbbbbbbbb")

/** A made-up link of [itag], at [version] of the video's links. */
internal fun link(itag: Int, version: Int = 1) =
    "https://rr1---sn-masked.googlevideo.com/videoplayback?itag=$itag&v=$version"

internal fun videoFormat(itag: Int, height: Int, size: Long?, version: Int = 1) =
    VideoFormat(
        url = link(itag, version),
        itag = itag,
        mimeType = "video/mp4",
        codec = "avc1.640028",
        bitrate = 1_000_000,
        contentLength = size,
        width = height * 16 / 9,
        height = height,
        frameRate = 30,
        includesAudio = false,
    )

internal fun audioFormat(itag: Int, size: Long?, version: Int = 1) =
    AudioFormat(
        url = link(itag, version),
        itag = itag,
        mimeType = "audio/webm",
        codec = "opus",
        bitrate = 160_000,
        contentLength = size,
        track = null,
    )

/**
 * Free space that is always [bytes], with no cache to clear. Each [makeRoom] call adds the bytes it
 * asked for to [asked], so a test can tell whether Android would have been asked to clear cache.
 */
internal class SpaceOf(
    private val bytes: () -> Long,
    private val asked: MutableList<Long> = mutableListOf(),
) : FreeSpace {
    override fun makeRoom(folder: java.io.File, bytes: Long): Boolean {
        asked += bytes
        return this.bytes() >= bytes
    }

    override fun usableBytes(folder: java.io.File) = bytes()
}

/** The phone decodes every format. */
internal object AllDecode : FormatDecoding {
    override fun videoDecoding(format: VideoFormat) = Decoding.HARDWARE

    override fun audioDecodes(format: AudioFormat) = true
}

/**
 * A budget that leaves what [left] gives, and names [limit] as the limit it compared, as
 * LimitedDownloadSpace's does once its `left()` ran.
 */
internal fun budgetOf(limit: StorageLimit? = StorageLimit.DEFAULT, left: () -> Long) =
    object : SpaceBudget {
        override fun left() = left()

        override fun limitRead() = limit
    }

/** The runner with fakes for everything it uses, which the runner tests share. */
internal abstract class RunnerFixture {
    protected val video = fileOf(250 * 1024)
    protected val audio = fileOf(60 * 1024)
    protected val root = Files.createTempDirectory("downloads").toFile()
    protected val files = DownloadFiles(root)
    protected val queue = FakeQueue()
    protected val runState = DownloadRunState()
    protected val lines = mutableListOf<String>()
    protected var free = Long.MAX_VALUE

    /** The bytes of each request for room, in order, each of which may clear cache on a phone. */
    protected val roomAsked = mutableListOf<Long>()
    protected val clock = TestTimeSource()

    /**
     * The room that the storage limit leaves beside the other downloads, read at each check, so a
     * test can lower it during a download, as a user who lowers the limit does.
     */
    protected var room = Long.MAX_VALUE

    /**
     * Whether the limit can't be read, when every budget leaves less than nothing, as
     * DownloadSpace's does.
     */
    protected var unreadable = false

    /** The limit that each budget names, unless [unreadable], when it names none. */
    protected var limit = StorageLimit.DEFAULT

    /** The reserves that each budget was asked with, in order. */
    protected val reserves = mutableListOf<Long>()

    /**
     * Called as each budget is asked for, with how many were asked for so far, this one included,
     * so a test can change [room] at a given check, as a user who lowers the limit then does.
     */
    protected var onBudget: (Int) -> Unit = {}

    private val space =
        object : DownloadSpace {
            override suspend fun budgetFor(videoId: VideoId, reserve: Long): SpaceBudget {
                reserves += reserve
                onBudget(reserves.size)
                return object : SpaceBudget {
                    override fun left() = if (unreadable) -1 else room - reserve

                    override fun limitRead() = if (unreadable) null else limit
                }
            }
        }

    /** Whether YouTube gives the formats' sizes. */
    protected var sizesKnown = true

    /** Each video's links, version 1 by default, as YouTube gives them now. */
    protected var version = 1
    protected var videoItags = listOf(136, 137)
    protected val linkAnswers = ArrayDeque<YouTubeResult<StreamLinks>>()
    protected var linkCalls = 0

    protected fun links(id: VideoId): StreamLinks =
        StreamLinks(
            id,
            audioFormats = listOf(audioFormat(251, audio.size.toLong(), version)),
            videoFormats =
                videoItags.map {
                    val size = video.size.toLong().takeIf { sizesKnown }
                    videoFormat(it, if (it == 137) 1080 else 720, size, version)
                },
            hlsManifestUrl = null,
            expiresAt = null,
        )

    protected val streamLinks = StreamLinksRepository { id ->
        linkCalls++
        linkAnswers.removeFirstOrNull() ?: YouTubeResult.Success(links(id))
    }

    protected fun media(vararg versions: Int, video: FakeMedia = FakeMedia(this.video)) =
        RoutedMedia(
            versions
                .flatMap { v ->
                    listOf(
                        link(136, v) to video,
                        link(137, v) to FakeMedia(fileOf(1)),
                        link(140, v) to video,
                        link(251, v) to FakeMedia(audio),
                    )
                }
                .toMap(),
        )

    protected var routed = media(1)

    /** The image host, which answers the thumbnail saver's requests. */
    protected var images = FakeImages()

    /**
     * Each subtitle save that a finished download asked for, as the video's ID and its download's
     * state at that moment, in order.
     */
    protected val subtitleCalls: MutableList<String> = Collections.synchronizedList(mutableListOf())

    /**
     * Each subtitle save that a finished download recorded as waiting, as the video's ID and its
     * download's state at that moment, in order. Like a database write, the record fails once the
     * caller is cancelled.
     */
    protected val recordCalls: MutableList<String> = Collections.synchronizedList(mutableListOf())

    /** What each subtitle save does after it is recorded in [subtitleCalls]. */
    protected var onSave: suspend (VideoId) -> Unit = {}

    /**
     * The subtitle saves that failed because nothing from YouTube loads, as [onSave] counts them.
     */
    protected var saveFailures = 0

    /** How often the waiting saves were tried, less the times when a failure held them back. */
    protected var savesRetried = 0

    protected val subtitles =
        object : SubtitleSaves {
            override suspend fun afterWatched(videoId: VideoId) = error("Not used")

            override suspend fun recordDownload(videoId: VideoId) {
                currentCoroutineContext().ensureActive()
                recordCalls += "${videoId.value} ${queue.row(videoId).state}"
            }

            override suspend fun afterDownload(videoId: VideoId) {
                subtitleCalls += "${videoId.value} ${queue.row(videoId).state}"
                onSave(videoId)
            }

            override fun youTubeFailures() = saveFailures

            override suspend fun retryWaiting(failuresAtStart: Int) {
                if (saveFailures == failuresAtStart) savesRetried++
            }
        }

    /** The run record that every runner from [runner] writes. */
    protected val record = FakeRunRecord()

    protected fun runner(
        stopCheck: StopCheck = StopCheck {},
        links: StreamLinksRepository = streamLinks,
    ): DownloadRunner {
        val logger = Logger(LogWriter { _, _, text -> lines += text }, LogLevel.DEBUG)
        val downloader =
            VideoDownloader(
                queue = queue,
                streamLinks = links,
                files = files,
                mediaCalls = Provider { routed.calls },
                decoding = AllDecode,
                freeSpace = SpaceOf({ free }, roomAsked),
                writer = FormatWriter(Dispatchers.IO, rangeBytes = 100L * 1024),
                outcomes = DownloadOutcomes(queue, files, logger),
                thumbnails =
                    ThumbnailSaver(files, images.calls, { 2.625f }, Dispatchers.IO, logger),
                space = space,
                subtitles = subtitles,
                logger = logger,
                time = clock,
            )
        return DownloadRunner(
            queue,
            queue,
            downloader,
            files,
            queue,
            runState,
            stopCheck,
            record,
            logger,
            Dispatchers.IO,
        )
    }

    protected val reports = mutableListOf<DownloadProgress>()

    protected suspend fun run(stopCheck: StopCheck = StopCheck {}) =
        runner(stopCheck).run { reports += it }

    /** What the app's run told its report, in order: "next 1/3" and "paused". */
    protected val events: MutableList<String> = Collections.synchronizedList(mutableListOf())

    /**
     * A report for the app's run that records its progress in [reports], then calls [onProgress],
     * and its places and turn ends in [events].
     */
    protected fun appReport(onProgress: suspend (DownloadProgress) -> Unit = {}): AppRunReport =
        object : AppRunReport {
            override suspend fun progress(progress: DownloadProgress) {
                reports += progress
                onProgress(progress)
            }

            override suspend fun next(place: Int, of: Int) {
                events += "next $place/$of"
            }

            override suspend fun paused() {
                events += "paused"
            }
        }

    /** Runs the app's own downloads, as the overnight work does, recording what it reports. */
    protected suspend fun runApp(onProgress: suspend (DownloadProgress) -> Unit = {}) =
        runner().runForApp(appReport(onProgress))

    protected fun waiting(
        id: VideoId,
        folder: String = id.value + "-folder",
        thumbnails: List<Thumbnail> = emptyList(),
        byApp: Boolean = false,
    ) = queue.add(FakeRow(id, folder, thumbnails = thumbnails, byApp = byApp))

    protected fun thumbnail(id: VideoId) = files.thumbnail(id.value + "-folder")

    protected fun complete(id: VideoId, kind: DownloadFileKind, mime: String) =
        files.complete(id.value + "-folder", kind, mime)

    protected fun part(id: VideoId, kind: DownloadFileKind) = files.part(id.value + "-folder", kind)
}

/** A run record in memory. [onEnd] runs as the run's end deletes the record. */
internal class FakeRunRecord(var active: Boolean = false) : RunRecord {
    var onEnd: () -> Unit = {}

    override fun begin() {
        active = true
    }

    override fun end() {
        onEnd()
        active = false
    }

    override fun wasActive() = active
}
