package io.github.dewfallapp.feature.subtitlesearch.logic

import io.github.dewfallapp.core.model.DownloadStatus
import io.github.dewfallapp.core.model.SubtitleMoment
import io.github.dewfallapp.core.model.SubtitleSearchResults
import io.github.dewfallapp.core.model.SubtitleSearchVideo
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.core.mvi.Next
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

// Made-up videos and lines, never real ones.
private fun video(id: String, lines: Int) =
    SubtitleSearchVideo(
        videoId = VideoId(id),
        title = "Title of $id",
        channelId = null,
        channelName = "A channel",
        duration = 12.minutes,
        thumbnails = emptyList(),
        watchedAt = Instant.parse("2026-12-10T12:00:00Z"),
        moments =
            (1..lines).map { line ->
                SubtitleMoment(
                    lineId = line.toLong(),
                    start = (line * 10).seconds,
                    end = (line * 10 + 4).seconds,
                    text = "the light came in",
                    matches = listOf(4..8),
                )
            },
    )

private val FIRST = video("aqz-KE-bpKQ", lines = 3)
private val SECOND = video("dQw4w9WgXcQ", lines = 1)

private fun found(vararg videos: SubtitleSearchVideo, hasMore: Boolean = false) =
    SubtitleSearchResults(videos.toList(), hasMore)

class SubtitleSearchReducerTest {
    private fun reduce(
        state: SubtitleSearchState,
        intent: SubtitleSearchIntent,
    ): SubtitleSearchState {
        val next = SubtitleSearchReducer.reduce(state, intent)
        assertEquals(Next(next.state), next)
        return next.state
    }

    private fun SubtitleSearchState.after(
        vararg intents: SubtitleSearchIntent,
    ): SubtitleSearchState = intents.fold(this) { state, intent -> reduce(state, intent) }

    private val typedLight =
        SubtitleSearchState().after(SubtitleSearchIntent.QueryChanged(" light "))

    @Test
    fun `a text makes a request for its trimmed query`() {
        assertEquals(" light ", typedLight.text)
        assertEquals(SubtitleSearchRequest("light", 1), typedLight.request)
        assertEquals(1, typedLight.lastRequestNumber)
        assertEquals(SubtitleResultsArea.BeforeSearch, typedLight.results)
    }

    @Test
    fun `the same text again changes nothing`() {
        assertSame(typedLight, reduce(typedLight, SubtitleSearchIntent.QueryChanged(" light ")))
    }

    @Test
    fun `a text with no letter or digit shows the screen as before a search`() {
        val found = typedLight.after(SubtitleSearchIntent.SearchFinished(1, found(FIRST)))

        val punctuation = reduce(found, SubtitleSearchIntent.QueryChanged("?!"))

        assertEquals("?!", punctuation.text)
        assertNull(punctuation.request)
        assertEquals(SubtitleResultsArea.BeforeSearch, punctuation.results)
    }

    @Test
    fun `an empty field shows the screen as before a search`() {
        val cleared = typedLight.after(SubtitleSearchIntent.QueryChanged(""))

        assertNull(cleared.request)
        assertEquals(SubtitleResultsArea.BeforeSearch, cleared.results)
    }

    @Test
    fun `a digit or a letter of any script is something to search`() {
        val digit = SubtitleSearchState().after(SubtitleSearchIntent.QueryChanged("42"))
        val greek = SubtitleSearchState().after(SubtitleSearchIntent.QueryChanged("φως"))
        val superscript = SubtitleSearchState().after(SubtitleSearchIntent.QueryChanged("²"))

        assertEquals("42", digit.request?.query)
        assertEquals("φως", greek.request?.query)
        assertEquals("²", superscript.request?.query)
    }

    @Test
    fun `an answer shows the videos, newest watched first as the search gave them`() {
        val shown = typedLight.after(SubtitleSearchIntent.SearchFinished(1, found(FIRST, SECOND)))

        assertEquals(
            SubtitleResultsArea.Results("light", listOf(FIRST, SECOND), hasMore = false),
            shown.results,
        )
    }

    @Test
    fun `an answer that says more matched keeps that`() {
        val shown =
            typedLight.after(SubtitleSearchIntent.SearchFinished(1, found(FIRST, hasMore = true)))

        assertEquals(true, (shown.results as SubtitleResultsArea.Results).hasMore)
    }

    @Test
    fun `an answer with no video shows no results for the query`() {
        val none = typedLight.after(SubtitleSearchIntent.SearchFinished(1, found()))

        assertEquals(SubtitleResultsArea.NoResults("light"), none.results)
    }

    @Test
    fun `an answer for an older request is dropped`() {
        val typedOn =
            SubtitleSearchState()
                .after(
                    SubtitleSearchIntent.QueryChanged("lig"),
                    SubtitleSearchIntent.QueryChanged("light"),
                )

        val stale = reduce(typedOn, SubtitleSearchIntent.SearchFinished(1, found(SECOND)))
        val staleFailure = reduce(typedOn, SubtitleSearchIntent.SearchFailed(1))

        assertSame(typedOn, stale)
        assertSame(typedOn, staleFailure)
        val latest = reduce(typedOn, SubtitleSearchIntent.SearchFinished(2, found(FIRST)))
        assertEquals("light", (latest.results as SubtitleResultsArea.Results).query)
    }

    @Test
    fun `an answer after the field was cleared is dropped`() {
        val cleared = typedLight.after(SubtitleSearchIntent.QueryChanged(""))

        assertSame(cleared, reduce(cleared, SubtitleSearchIntent.SearchFinished(1, found(FIRST))))
    }

    @Test
    fun `the earlier results stay while the latest search runs`() {
        val shown = typedLight.after(SubtitleSearchIntent.SearchFinished(1, found(FIRST)))

        val typing = reduce(shown, SubtitleSearchIntent.QueryChanged("light house"))

        assertEquals(shown.results, typing.results)
        assertEquals(SubtitleSearchRequest("light house", 2), typing.request)
    }

    @Test
    fun `a failure shows the error, and the next text searches again`() {
        val failed = typedLight.after(SubtitleSearchIntent.SearchFailed(1))
        assertEquals(SubtitleResultsArea.Failed, failed.results)

        val again = reduce(failed, SubtitleSearchIntent.QueryChanged(" light"))

        assertEquals(SubtitleSearchRequest("light", 2), again.request)
    }

    @Test
    fun `the search key and a change of the covered videos make a new request for the query`() {
        val submitted = reduce(typedLight, SubtitleSearchIntent.Submit)
        val again = reduce(submitted, SubtitleSearchIntent.SearchAgain)

        assertEquals(SubtitleSearchRequest("light", 2), submitted.request)
        assertEquals(SubtitleSearchRequest("light", 3), again.request)
    }

    @Test
    fun `with nothing to search, the search key and a covered change do nothing`() {
        val empty = SubtitleSearchState()
        val punctuation = empty.after(SubtitleSearchIntent.QueryChanged("..."))

        assertSame(empty, reduce(empty, SubtitleSearchIntent.Submit))
        assertSame(punctuation, reduce(punctuation, SubtitleSearchIntent.SearchAgain))
    }

    @Test
    fun `the covered count follows its reads, and a read that fails makes it unknown`() {
        val counted = SubtitleSearchState().after(SubtitleSearchIntent.CoveredChanged(24))
        assertEquals(24, counted.coveredCount)

        val unknown = reduce(counted, SubtitleSearchIntent.CoveredUnreadable)
        assertNull(unknown.coveredCount)

        val back = reduce(unknown, SubtitleSearchIntent.CoveredChanged(25))
        assertEquals(25, back.coveredCount)
    }

    @Test
    fun `an unknown count leaves searching as it was`() {
        val unknown =
            SubtitleSearchState()
                .after(
                    SubtitleSearchIntent.CoveredUnreadable,
                    SubtitleSearchIntent.QueryChanged("lighthouse"),
                    SubtitleSearchIntent.SearchFinished(1, found()),
                )

        assertNull(unknown.coveredCount)
        assertEquals(SubtitleResultsArea.NoResults("lighthouse"), unknown.results)
    }

    @Test
    fun `download statuses and kept videos follow their reads, and empty after a failure`() {
        val statuses = mapOf(FIRST.videoId to DownloadStatus.Downloaded(bytes = 1))
        val read =
            SubtitleSearchState()
                .after(
                    SubtitleSearchIntent.DownloadsChanged(statuses),
                    SubtitleSearchIntent.KeptRead(setOf(FIRST.videoId)),
                )
        assertEquals(DownloadStatus.Downloaded(bytes = 1), read.downloadOf(FIRST.videoId))
        assertEquals(DownloadStatus.NotDownloaded, read.downloadOf(SECOND.videoId))
        assertEquals(setOf(FIRST.videoId), read.keptIds)

        val failed =
            read.after(
                SubtitleSearchIntent.DownloadsUnreadable,
                SubtitleSearchIntent.KeptUnreadable,
            )

        assertEquals(DownloadStatus.NotDownloaded, failed.downloadOf(FIRST.videoId))
        assertEquals(emptySet(), failed.keptIds)
    }
}
