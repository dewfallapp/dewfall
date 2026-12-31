package io.github.dewfallapp.navigation

import androidx.navigation3.runtime.NavKey
import io.github.dewfallapp.core.model.ChannelId
import io.github.dewfallapp.core.model.SubtitleMoment
import io.github.dewfallapp.core.model.VideoId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds

private val VIDEO = VideoId("aqz-KE-bpKQ")
private val OTHER = VideoId("dQw4w9WgXcQ")

// Made-up IDs in a channel ID's form, never real channels'.
private val CHANNEL = ChannelId("UC" + "0".repeat(21) + "1")
private val OTHER_CHANNEL = ChannelId("UC" + "0".repeat(21) + "2")

/** A made-up line at 12:30, with "light" matched. */
private val MOMENT =
    SubtitleMoment(7, 750.seconds, 754.seconds, "The light from a star", listOf(4..8))

class BackStackTest {
    private val backStack = mutableListOf<NavKey>(InboxKey)

    @Test
    fun `opening a video from the inbox adds its screen`() {
        backStack.openVideo(VIDEO)

        assertEquals(2, backStack.size)
        assertEquals(VIDEO, assertIs<PlayerKey>(backStack.last()).videoId)
    }

    @Test
    fun `opening a video at a moment puts the moment in its key`() {
        backStack.openVideo(VIDEO, startAt = 15.seconds)

        val key = assertIs<PlayerKey>(backStack.last())
        assertEquals(VIDEO, key.videoId)
        assertEquals(15_000L, key.startAtMs)
    }

    @Test
    fun `opening a video without a moment leaves its key's start empty`() {
        backStack.openVideo(VIDEO)

        assertNull(assertIs<PlayerKey>(backStack.last()).startAtMs)
    }

    @Test
    fun `a second tap on a moment while the video screen opens adds nothing`() {
        backStack.openVideo(VIDEO, startAt = 15.seconds)
        backStack.openVideo(VIDEO, startAt = 40.seconds)
        backStack.openVideo(OTHER)

        assertEquals(2, backStack.size)
        assertEquals(15_000L, assertIs<PlayerKey>(backStack.last()).startAtMs)
    }

    @Test
    fun `a second tap while the video screen opens adds nothing`() {
        backStack.openVideo(VIDEO)
        backStack.openVideo(VIDEO)
        backStack.openVideo(OTHER)

        assertEquals(2, backStack.size)
        assertEquals(VIDEO, assertIs<PlayerKey>(backStack.last()).videoId)
    }

    @Test
    fun `closing the same screen twice removes it once and keeps the inbox`() {
        backStack.openVideo(VIDEO)
        val player = backStack.last() as PlayerKey

        backStack.close(player)
        backStack.close(player)

        assertEquals(listOf<NavKey>(InboxKey), backStack)
    }

    @Test
    fun `closing after a back gesture already went back keeps the inbox`() {
        backStack.openVideo(VIDEO)
        val player = backStack.last() as PlayerKey

        backStack.goBack()
        backStack.close(player)

        assertEquals(listOf<NavKey>(InboxKey), backStack)
    }

    @Test
    fun `going back never removes the first screen`() {
        backStack.openVideo(VIDEO)

        backStack.goBack()
        backStack.goBack()

        assertEquals(listOf<NavKey>(InboxKey), backStack)
    }

    @Test
    fun `the mini player shows on search, and not over a video screen`() {
        assertTrue(backStack.showsMiniPlayer())

        backStack.openVideo(VIDEO)
        assertFalse(backStack.showsMiniPlayer())

        backStack.goBack()
        assertTrue(backStack.showsMiniPlayer())
    }

    private fun openedVideo(): PlayerKey {
        backStack.openVideo(VIDEO)
        return backStack.last() as PlayerKey
    }

    @Test
    fun `opening the channel from a video screen replaces it with the channel page`() {
        val player = openedVideo()

        backStack.openChannel(player, CHANNEL)

        assertEquals(2, backStack.size)
        assertEquals(InboxKey, backStack.first())
        assertEquals(CHANNEL, assertIs<ChannelKey>(backStack.last()).channelId)
        assertTrue(backStack.showsMiniPlayer())
    }

    @Test
    fun `a second tap on the channel opens nothing more`() {
        val player = openedVideo()

        backStack.openChannel(player, CHANNEL)
        backStack.openChannel(player, CHANNEL)

        assertEquals(2, backStack.size)
    }

    @Test
    fun `a video opened from a channel page returns to that page for the same channel`() {
        backStack.openChannel(openedVideo(), CHANNEL)
        val page = backStack.last()
        backStack.openVideo(OTHER)

        backStack.openChannel(backStack.last() as PlayerKey, CHANNEL)

        assertEquals(listOf(InboxKey, page), backStack)
    }

    @Test
    fun `a video opened from a channel page opens another channel's page on top`() {
        backStack.openChannel(openedVideo(), CHANNEL)
        backStack.openVideo(OTHER)

        backStack.openChannel(backStack.last() as PlayerKey, OTHER_CHANNEL)

        assertEquals(3, backStack.size)
        assertEquals(OTHER_CHANNEL, assertIs<ChannelKey>(backStack.last()).channelId)
    }

    @Test
    fun `opening a channel from a video screen that isn't on top opens nothing`() {
        val player = openedVideo()
        backStack.goBack()

        backStack.openChannel(player, CHANNEL)

        assertEquals(listOf<NavKey>(InboxKey), backStack)
    }

    @Test
    fun `an upload or the mini player on a channel page opens its video on top`() {
        backStack.openChannel(openedVideo(), CHANNEL)

        backStack.openVideo(OTHER)

        assertEquals(3, backStack.size)
        assertEquals(OTHER, assertIs<PlayerKey>(backStack.last()).videoId)
        assertFalse(backStack.showsMiniPlayer())
    }

    @Test
    fun `the channel page's back arrow twice goes back once`() {
        backStack.openChannel(openedVideo(), CHANNEL)
        val page = backStack.last()

        backStack.close(page)
        backStack.close(page)

        assertEquals(listOf<NavKey>(InboxKey), backStack)
    }

    @Test
    fun `a channel opened from search sits on search, and back returns to it`() {
        backStack.openSearch(InboxKey)
        val search = assertIs<SearchKey>(backStack.last())
        backStack.openChannel(search, CHANNEL)

        assertEquals(3, backStack.size)
        val page = assertIs<ChannelKey>(backStack.last())
        assertEquals(CHANNEL, page.channelId)
        assertTrue(backStack.showsMiniPlayer())

        backStack.close(page)
        assertEquals(listOf(InboxKey, search), backStack)
    }

    @Test
    fun `a second tap on a channel in search opens nothing more`() {
        backStack.openSearch(InboxKey)
        val search = assertIs<SearchKey>(backStack.last())
        backStack.openChannel(search, CHANNEL)
        backStack.openChannel(search, CHANNEL)
        backStack.openChannel(search, OTHER_CHANNEL)

        assertEquals(3, backStack.size)
        assertEquals(CHANNEL, assertIs<ChannelKey>(backStack.last()).channelId)
    }

    @Test
    fun `closing the inbox does nothing`() {
        backStack.close(InboxKey)

        assertEquals(listOf<NavKey>(InboxKey), backStack)
    }

    @Test
    fun `search opens from the inbox once, and its back arrow stops at the inbox`() {
        backStack.openSearch(InboxKey)
        backStack.openSearch(InboxKey)
        val search = assertIs<SearchKey>(backStack.last())
        assertEquals(2, backStack.size)

        backStack.close(search)
        backStack.close(search)

        assertEquals(listOf<NavKey>(InboxKey), backStack)
    }

    @Test
    fun `search opens only while the inbox is on top`() {
        backStack.openVideo(VIDEO)

        backStack.openSearch(InboxKey)

        assertIs<PlayerKey>(backStack.last())
    }

    @Test
    fun `search opened again gets a new entry`() {
        backStack.openSearch(InboxKey)
        val first = backStack.last() as SearchKey
        backStack.close(first)
        backStack.openSearch(InboxKey)

        assertTrue(first.entryId != (backStack.last() as SearchKey).entryId)
    }

    @Test
    fun `the import opens from the inbox once, and back and Done return to the inbox`() {
        backStack.openTakeoutImport(InboxKey)
        backStack.openTakeoutImport(InboxKey)
        val takeout = assertIs<TakeoutImportKey>(backStack.last())
        assertEquals(2, backStack.size)

        backStack.close(takeout)
        backStack.close(takeout)

        assertEquals(listOf<NavKey>(InboxKey), backStack)
    }

    @Test
    fun `the import opens only while the screen it opens from is on top`() {
        backStack.openSearch(InboxKey)

        backStack.openTakeoutImport(InboxKey)

        assertIs<SearchKey>(backStack.last())
    }

    @Test
    fun `the import opened again gets a new entry`() {
        backStack.openTakeoutImport(InboxKey)
        val first = backStack.last() as TakeoutImportKey
        backStack.close(first)
        backStack.openTakeoutImport(InboxKey)

        assertTrue(first.entryId != (backStack.last() as TakeoutImportKey).entryId)
    }

    @Test
    fun `the licenses open once from Settings, a project once from the list, and close in turn`() {
        val settings = mutableListOf<NavKey>(SettingsKey)
        settings.openLicenses(SettingsKey)
        settings.openLicenses(SettingsKey)
        val list = assertIs<LicensesKey>(settings.last())
        assertEquals(null, list.id)
        assertEquals(2, settings.size)

        settings.openLicenses(list, "rhino")
        settings.openLicenses(list, "okhttp")
        val project = assertIs<LicensesKey>(settings.last())
        assertEquals("rhino", project.id)
        assertEquals(3, settings.size)

        settings.close(project)
        assertEquals(listOf(SettingsKey, list), settings)
        settings.close(list)
        assertEquals(listOf<NavKey>(SettingsKey), settings)
    }

    @Test
    fun `a project opened again gets a new entry`() {
        val list = LicensesKey("list")
        val settings = mutableListOf<NavKey>(SettingsKey, list)
        settings.openLicenses(list, "rhino")
        val first = settings.last()
        settings.close(first)
        settings.openLicenses(list, "rhino")

        assertTrue(first != settings.last())
    }

    @Test
    fun `a card opens its channel page once, only while the inbox is on top`() {
        backStack.openChannel(InboxKey, CHANNEL)
        backStack.openChannel(InboxKey, OTHER_CHANNEL)

        assertEquals(2, backStack.size)
        assertEquals(CHANNEL, assertIs<ChannelKey>(backStack.last()).channelId)
    }

    @Test
    fun `a video opens from search and from a channel page`() {
        backStack.openSearch(InboxKey)
        backStack.openVideo(VIDEO)
        assertIs<PlayerKey>(backStack.last())
        backStack.close(backStack.last())
        backStack.close(backStack.last())

        backStack.openChannel(InboxKey, CHANNEL)
        backStack.openVideo(OTHER)

        assertEquals(OTHER, assertIs<PlayerKey>(backStack.last()).videoId)
    }

    @Test
    fun `search opens from the Channels screen, and close keeps the Channels screen`() {
        val channels = mutableListOf<NavKey>(ChannelsKey)
        channels.openSearch(InboxKey)
        assertEquals(listOf<NavKey>(ChannelsKey), channels)

        channels.openSearch(ChannelsKey)
        val search = assertIs<SearchKey>(channels.last())
        channels.close(search)
        channels.close(ChannelsKey)

        assertEquals(listOf<NavKey>(ChannelsKey), channels)
    }

    @Test
    fun `search opens with no start text from the sheet`() {
        backStack.openSearch(InboxKey)

        assertNull(assertIs<SearchKey>(backStack.last()).startText)
    }

    @Test
    fun `subtitle search opens from the Downloads screen once, and close keeps it`() {
        val downloads = mutableListOf<NavKey>(DownloadsKey)
        downloads.openSubtitleSearch(DownloadsKey)
        downloads.openSubtitleSearch(DownloadsKey)
        val subtitles = assertIs<SubtitleSearchKey>(downloads.last())
        assertEquals(2, downloads.size)

        downloads.close(subtitles)
        downloads.close(subtitles)

        assertEquals(listOf<NavKey>(DownloadsKey), downloads)
    }

    @Test
    fun `subtitle search opens only while the screen it opens from is on top`() {
        backStack.openVideo(VIDEO)

        backStack.openSubtitleSearch(InboxKey)

        assertIs<PlayerKey>(backStack.last())
    }

    @Test
    fun `subtitle search opened again gets a new entry`() {
        backStack.openSubtitleSearch(InboxKey)
        val first = assertIs<SubtitleSearchKey>(backStack.last())
        backStack.close(first)
        backStack.openSubtitleSearch(InboxKey)

        assertNotEquals(first.entryId, assertIs<SubtitleSearchKey>(backStack.last()).entryId)
    }

    @Test
    fun `search YouTube opens from subtitle search with its text, and back returns to it`() {
        backStack.openSubtitleSearch(InboxKey)
        val subtitles = assertIs<SubtitleSearchKey>(backStack.last())

        backStack.openSearch(subtitles, startText = "light")
        backStack.openSearch(subtitles, startText = "light")
        val search = assertIs<SearchKey>(backStack.last())
        assertEquals("light", search.startText)
        assertEquals(3, backStack.size)

        backStack.close(search)
        assertEquals(listOf(InboxKey, subtitles), backStack)
    }

    @Test
    fun `the navigation bar shows on the first screens and channel pages only`() {
        assertTrue(backStack.showsNavigationBar())
        assertTrue(listOf<NavKey>(ChannelsKey).showsNavigationBar())
        assertTrue(listOf<NavKey>(DownloadsKey).showsNavigationBar())

        backStack.openChannel(InboxKey, CHANNEL)
        assertTrue(backStack.showsNavigationBar())

        backStack.openVideo(VIDEO)
        assertFalse(backStack.showsNavigationBar())

        val search = listOf(InboxKey, SearchKey(entryId = "e"))
        assertFalse(search.showsNavigationBar())

        val subtitles = listOf(InboxKey, SubtitleSearchKey(entryId = "e"))
        assertFalse(subtitles.showsNavigationBar())
        assertTrue(subtitles.showsMiniPlayer())
    }

    @Test
    fun `a moment opens only while the screen it opens from is on top`() {
        backStack.openSubtitleSearch(InboxKey)
        val search = backStack.last()
        backStack.openMoment(search, VIDEO, 15.seconds)
        backStack.openMoment(search, OTHER, 40.seconds)
        backStack.openSubtitleText(search, OTHER, MOMENT)

        assertEquals(3, backStack.size)
        val key = assertIs<PlayerKey>(backStack.last())
        assertEquals(VIDEO, key.videoId)
        assertEquals(15_000L, key.startAtMs)

        // A check that ends after the user went back opens nothing.
        backStack.goBack()
        backStack.goBack()
        backStack.openMoment(search, VIDEO, 15.seconds)
        backStack.openSubtitleText(search, VIDEO, MOMENT)
        assertEquals(listOf<NavKey>(InboxKey), backStack)
    }

    @Test
    fun `the saved subtitles open once, play on top of themselves, and go back to the search`() {
        backStack.openSubtitleSearch(InboxKey)
        val search = backStack.last()
        backStack.openSubtitleText(search, VIDEO, MOMENT)
        backStack.openSubtitleText(search, OTHER, MOMENT)
        backStack.openMoment(search, OTHER, 40.seconds)

        assertEquals(3, backStack.size)
        val text = assertIs<SubtitleTextKey>(backStack.last())
        assertEquals(VIDEO, text.videoId)
        assertEquals(7L, text.lineId)
        assertEquals(750_000L, text.startAtMs)
        assertEquals(MOMENT.matches, text.matchRanges)
        assertFalse(backStack.showsNavigationBar())
        assertTrue(backStack.showsMiniPlayer())

        backStack.openMoment(text, text.videoId, 750.seconds)
        backStack.openMoment(text, text.videoId, 750.seconds)
        assertEquals(4, backStack.size)
        assertEquals(750_000L, assertIs<PlayerKey>(backStack.last()).startAtMs)

        backStack.goBack()
        assertEquals(text, backStack.last())
        backStack.close(text)
        backStack.close(text)
        assertEquals(listOf(InboxKey, search), backStack)
    }
}
