package io.github.dewfallapp.core.youtube.newpipe

import io.github.dewfallapp.core.logging.LogField
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.VideoDetails
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.core.model.YouTubeResult
import io.github.dewfallapp.core.youtube.VideoDetailsRemoteDataSource
import kotlin.time.Duration.Companion.seconds
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.StreamExtractor
import org.schabi.newpipe.extractor.stream.StreamType

/**
 * The stream types of a live stream that is on air, or that has just ended and still plays live.
 */
private val LIVE_OR_JUST_ENDED_TYPES =
    LIVE_STREAM_TYPES + setOf(StreamType.POST_LIVE_STREAM, StreamType.POST_LIVE_AUDIO_STREAM)

/** The message of the line that a call logs when it reads a page that another call fetched. */
private const val PAGE_SHARED = "Video page shared"

/**
 * Reads what the video screen shows about one video, from its fetched page, or from the page that
 * [pages] kept for it, if any.
 */
internal class NewPipeVideoDetails(
    private val calls: NewPipeCalls,
    logger: Logger,
    private val pages: SharedPages<StreamExtractor>? = null,
) : VideoDetailsRemoteDataSource {
    private val log = logger.withTag(LOG_AREA)

    override suspend fun videoDetails(videoId: VideoId): YouTubeResult<VideoDetails> =
        calls.run(YouTubeCall.VIDEO_DETAILS) { settings ->
            val extractor = pages.page(videoId, settings, YouTubeCall.VIDEO_DETAILS, log)
            val skipped = SkippedParts(YouTubeCall.VIDEO_DETAILS)
            val details = videoDetailsOf(videoId, extractor, skipped)
            skipped.warnIfAny(log)
            details
        }
}

/**
 * A stream extractor for the video with [videoId], with its page fetched. NewPipeExtractor v0.27.1
 * sends five requests for that: a visitor ID and a player request for each of YouTube's visionOS
 * and web clients, and one for the page's other data. It stops after the visionOS client's two for
 * a video that YouTube says can't be played.
 */
internal fun fetchedStreamExtractor(videoId: VideoId, settings: RequestSettings): StreamExtractor {
    val service = ServiceList.YouTube
    val extractor =
        settings.applyTo(service.getStreamExtractor(service.streamLHFactory.fromId(videoId.value)))
    extractor.fetchPage()
    return extractor
}

/**
 * A fetched stream extractor for the video with [videoId], for [call]: the page that these shared
 * pages kept for the video and the call's country, if [call] hasn't read it yet, or else a page
 * fetched now, which they keep for the other calls. Without shared pages, it always fetches. A
 * fetch that fails keeps nothing. Reading a kept page logs one DEBUG line to [log], with the call.
 */
internal fun SharedPages<StreamExtractor>?.page(
    videoId: VideoId,
    settings: RequestSettings,
    call: YouTubeCall,
    log: Logger,
): StreamExtractor {
    val country = settings.contentCountry.countryCode
    val kept = this?.take(videoId, country, call)
    if (kept != null) log.debug(PAGE_SHARED, LogField.state("call", call))
    return kept
        ?: fetchedStreamExtractor(videoId, settings).also { this?.keep(videoId, country, call, it) }
}

/**
 * The details of the video with [videoId] that [extractor] fetched. A missing title, channel ID or
 * channel name throws, which fails the call with BROKEN. A missing optional part is left empty, and
 * one that NewPipeExtractor can't parse is counted in [skipped].
 */
internal fun videoDetailsOf(
    videoId: VideoId,
    extractor: StreamExtractor,
    skipped: SkippedParts,
): VideoDetails {
    // NewPipeExtractor itself throws ParsingException for a missing title, channel link or channel
    // name. A link without a channel ID, or a blank name, is missing too.
    val channelId = channelIdFromLink(extractor.uploaderUrl) ?: throw MissingFieldException()
    val channelName = extractor.uploaderName.ifBlank { throw MissingFieldException() }
    val isLive = extractor.streamType in LIVE_OR_JUST_ENDED_TYPES
    return VideoDetails(
        id = videoId,
        title = extractor.name,
        channelId = channelId,
        channelName = channelName,
        channelAvatars =
            skipped.orDefault(emptyList()) { extractor.uploaderAvatars.toThumbnails() },
        description = skipped.orDefault("") { extractor.description.toPlainText() },
        // NewPipeExtractor gives 0 for a length that it doesn't know.
        duration =
            if (isLive) {
                null
            } else {
                skipped.orDefault(null) { extractor.length.takeIf { it > 0 }?.seconds }
            },
        published = skipped.orDefault(null) { extractor.uploadDate?.toPublishedTime() },
        thumbnails = skipped.orDefault(emptyList()) { extractor.thumbnails.toThumbnails() },
        isLive = isLive,
    )
}
