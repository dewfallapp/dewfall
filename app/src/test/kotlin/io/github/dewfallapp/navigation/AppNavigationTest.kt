package io.github.dewfallapp.navigation

import androidx.compose.runtime.mutableStateOf
import androidx.navigation3.runtime.NavKey
import io.github.dewfallapp.core.model.ChannelId
import io.github.dewfallapp.core.model.VideoId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

private val VIDEO = VideoId("aqz-KE-bpKQ")

// Made-up IDs in a channel ID's form, never real channels'.
private val CHANNEL = ChannelId("UC" + "0".repeat(21) + "1")
private val OTHER_CHANNEL = ChannelId("UC" + "0".repeat(21) + "2")

/** The rules of the navigation bar's back stacks, in the inbox spec's navigation bar part. */
class AppNavigationTest {
    private val inbox = mutableListOf<NavKey>(InboxKey)
    private val channels = mutableListOf<NavKey>(ChannelsKey)
    private val downloads = mutableListOf<NavKey>(DownloadsKey)
    private val settings = mutableListOf<NavKey>(SettingsKey)
    private val navigation =
        AppNavigation(inbox, channels, downloads, settings, mutableStateOf(Destination.INBOX))

    private fun shown() = navigation.shown(inbox, channels, downloads, settings)

    @Test
    fun `the app starts on the inbox, with only the inbox shown`() {
        assertEquals(Destination.INBOX, navigation.selected)
        assertEquals(listOf<NavKey>(InboxKey), shown())
        assertTrue(navigation.showsNavigationBar())
    }

    @Test
    fun `selecting Channels shows it over the inbox`() {
        navigation.select(Destination.CHANNELS)

        assertEquals(Destination.CHANNELS, navigation.selected)
        assertEquals(listOf<NavKey>(InboxKey, ChannelsKey), shown())
    }

    @Test
    fun `a row opens its channel page once, on the Channels stack`() {
        navigation.select(Destination.CHANNELS)

        navigation.openChannel(ChannelsKey, CHANNEL)
        navigation.openChannel(ChannelsKey, OTHER_CHANNEL)

        assertEquals(2, channels.size)
        assertEquals(CHANNEL, assertIs<ChannelKey>(channels.last()).channelId)
        assertEquals(listOf<NavKey>(InboxKey), inbox)
        assertTrue(navigation.showsNavigationBar())
    }

    @Test
    fun `an inbox card opens its channel page once, on the inbox stack`() {
        navigation.openChannel(InboxKey, CHANNEL)
        navigation.openChannel(InboxKey, OTHER_CHANNEL)

        assertEquals(2, inbox.size)
        assertEquals(CHANNEL, assertIs<ChannelKey>(inbox.last()).channelId)
        assertEquals(listOf<NavKey>(ChannelsKey), channels)
    }

    @Test
    fun `switching keeps each destination's history`() {
        navigation.select(Destination.CHANNELS)
        navigation.openChannel(ChannelsKey, CHANNEL)
        val page = channels.last()

        navigation.select(Destination.INBOX)
        assertEquals(listOf<NavKey>(InboxKey), shown())
        navigation.select(Destination.CHANNELS)

        assertEquals(listOf(InboxKey, ChannelsKey, page), shown())
        navigation.goBack()
        assertEquals(listOf<NavKey>(ChannelsKey), channels)
    }

    @Test
    fun `back on the Channels screen shows the inbox destination as it was`() {
        navigation.openChannel(InboxKey, CHANNEL)
        navigation.select(Destination.CHANNELS)

        navigation.goBack()

        assertEquals(Destination.INBOX, navigation.selected)
        assertEquals(2, inbox.size)
        assertEquals(listOf<NavKey>(ChannelsKey), channels)
    }

    @Test
    fun `back on the inbox changes nothing, so Android leaves the app`() {
        navigation.goBack()

        assertEquals(Destination.INBOX, navigation.selected)
        assertEquals(listOf<NavKey>(InboxKey), inbox)
    }

    @Test
    fun `reselecting a destination returns to its first screen, and on it changes nothing`() {
        navigation.select(Destination.CHANNELS)
        navigation.openChannel(ChannelsKey, CHANNEL)
        navigation.openVideo(VIDEO)
        navigation.close(channels.last())

        navigation.select(Destination.CHANNELS)
        assertEquals(listOf<NavKey>(ChannelsKey), channels)

        navigation.select(Destination.CHANNELS)
        assertEquals(listOf<NavKey>(ChannelsKey), channels)
        assertEquals(Destination.CHANNELS, navigation.selected)
    }

    @Test
    fun `the storage banner's buttons show Settings and Downloads at their first screens`() {
        navigation.select(Destination.SETTINGS)
        navigation.current.openBatterySetting()
        navigation.select(Destination.DOWNLOADS)
        navigation.openVideo(VIDEO)
        navigation.select(Destination.INBOX)

        navigation.select(Destination.SETTINGS, firstScreen = true)
        assertEquals(Destination.SETTINGS, navigation.selected)
        assertEquals(listOf<NavKey>(InboxKey, SettingsKey), shown())
        assertTrue(navigation.showsNavigationBar())

        navigation.select(Destination.INBOX)
        navigation.select(Destination.DOWNLOADS, firstScreen = true)
        assertEquals(Destination.DOWNLOADS, navigation.selected)
        assertEquals(listOf<NavKey>(InboxKey, DownloadsKey), shown())
        assertTrue(navigation.showsNavigationBar())
    }

    @Test
    fun `search opens from either destination once, and hides the bar`() {
        navigation.select(Destination.CHANNELS)

        navigation.openSearch(ChannelsKey)
        navigation.openSearch(ChannelsKey)

        assertEquals(2, channels.size)
        assertIs<SearchKey>(channels.last())
        assertFalse(navigation.showsNavigationBar())
        assertTrue(navigation.showsMiniPlayer())
    }

    @Test
    fun `the import opens from either destination once, hides the bar, and closes back`() {
        navigation.openTakeoutImport(InboxKey)
        navigation.openTakeoutImport(InboxKey)
        val fromInbox = assertIs<TakeoutImportKey>(inbox.last())
        assertEquals(2, inbox.size)
        assertFalse(navigation.showsNavigationBar())
        navigation.close(fromInbox)
        assertEquals(listOf<NavKey>(InboxKey), inbox)

        navigation.select(Destination.CHANNELS)
        navigation.openTakeoutImport(ChannelsKey)
        val fromChannels = assertIs<TakeoutImportKey>(channels.last())
        assertFalse(navigation.showsNavigationBar())
        navigation.close(fromChannels)

        assertEquals(listOf<NavKey>(ChannelsKey), channels)
        assertTrue(navigation.showsNavigationBar())
    }

    @Test
    fun `search in both destinations gets two entries`() {
        navigation.openSearch(InboxKey)
        val inboxSearch = assertIs<SearchKey>(inbox.last())
        navigation.openVideo(VIDEO)
        navigation.openChannel(inbox.last(), CHANNEL)
        navigation.select(Destination.CHANNELS)
        navigation.openSearch(ChannelsKey)
        val channelsSearch = assertIs<SearchKey>(channels.last())

        assertNotEquals(inboxSearch.entryId, channelsSearch.entryId)
        assertEquals(2, shown().count { it is SearchKey })
    }

    @Test
    fun `a video opens on the selected stack and hides the bar and the mini player`() {
        navigation.select(Destination.CHANNELS)

        navigation.openVideo(VIDEO)

        assertIs<PlayerKey>(channels.last())
        assertEquals(listOf<NavKey>(InboxKey), inbox)
        assertFalse(navigation.showsNavigationBar())
        assertFalse(navigation.showsMiniPlayer())
    }

    @Test
    fun `close removes a screen from its stack and never a first screen`() {
        navigation.select(Destination.CHANNELS)
        navigation.openChannel(ChannelsKey, CHANNEL)
        val page = channels.last()

        navigation.close(page)
        navigation.close(page)
        navigation.close(ChannelsKey)
        navigation.close(InboxKey)

        assertEquals(listOf<NavKey>(ChannelsKey), channels)
        assertEquals(listOf<NavKey>(InboxKey), inbox)
    }

    @Test
    fun `selecting Downloads shows it over the inbox, never over Channels`() {
        navigation.select(Destination.CHANNELS)
        navigation.select(Destination.DOWNLOADS)

        assertEquals(Destination.DOWNLOADS, navigation.selected)
        assertEquals(listOf<NavKey>(InboxKey, DownloadsKey), shown())
        assertTrue(navigation.showsNavigationBar())
    }

    @Test
    fun `each destination keeps its own history`() {
        navigation.select(Destination.CHANNELS)
        navigation.openChannel(ChannelsKey, CHANNEL)
        val channelsPage = channels.last()
        navigation.select(Destination.DOWNLOADS)
        navigation.openVideo(VIDEO)
        navigation.openChannel(downloads.last(), OTHER_CHANNEL)
        val downloadsPage = downloads.last()

        navigation.select(Destination.CHANNELS)
        assertEquals(listOf(InboxKey, ChannelsKey, channelsPage), shown())
        navigation.select(Destination.DOWNLOADS)
        assertEquals(listOf(InboxKey, DownloadsKey, downloadsPage), shown())
        assertEquals(OTHER_CHANNEL, assertIs<ChannelKey>(downloadsPage).channelId)
        assertTrue(navigation.showsNavigationBar())
    }

    @Test
    fun `back on the Downloads screen shows the inbox destination as it was`() {
        navigation.openChannel(InboxKey, CHANNEL)
        navigation.select(Destination.CHANNELS)
        navigation.select(Destination.DOWNLOADS)

        navigation.goBack()

        assertEquals(Destination.INBOX, navigation.selected)
        assertEquals(2, inbox.size)
        assertEquals(listOf<NavKey>(DownloadsKey), downloads)
    }

    @Test
    fun `reselecting Downloads returns to its first screen`() {
        navigation.select(Destination.DOWNLOADS)
        navigation.openVideo(VIDEO)
        navigation.openChannel(downloads.last(), CHANNEL)

        navigation.select(Destination.DOWNLOADS)
        assertEquals(listOf<NavKey>(DownloadsKey), downloads)

        navigation.select(Destination.DOWNLOADS)
        assertEquals(listOf<NavKey>(DownloadsKey), downloads)
    }

    @Test
    fun `a row opens one video screen, and search opens from Downloads once`() {
        navigation.select(Destination.DOWNLOADS)

        navigation.openVideo(VIDEO)
        navigation.openVideo(VIDEO)
        assertEquals(2, downloads.size)
        assertIs<PlayerKey>(downloads.last())
        assertFalse(navigation.showsNavigationBar())
        assertFalse(navigation.showsMiniPlayer())
        navigation.close(downloads.last())

        navigation.openSearch(DownloadsKey)
        navigation.openSearch(DownloadsKey)
        assertEquals(2, downloads.size)
        assertIs<SearchKey>(downloads.last())
        assertFalse(navigation.showsNavigationBar())
        navigation.close(downloads.last())
        assertEquals(listOf<NavKey>(DownloadsKey), downloads)
    }

    @Test
    fun `close never removes the Downloads screen`() {
        navigation.select(Destination.DOWNLOADS)

        navigation.close(DownloadsKey)

        assertEquals(listOf<NavKey>(DownloadsKey), downloads)
    }

    @Test
    fun `selecting Settings shows it over the inbox, with the navigation bar`() {
        navigation.select(Destination.DOWNLOADS)
        navigation.select(Destination.SETTINGS)

        assertEquals(Destination.SETTINGS, navigation.selected)
        assertEquals(listOf<NavKey>(InboxKey, SettingsKey), shown())
        assertTrue(navigation.showsNavigationBar())
        assertTrue(navigation.showsMiniPlayer())
    }

    @Test
    fun `back on the Settings screen shows the inbox destination as it was`() {
        navigation.openChannel(InboxKey, CHANNEL)
        navigation.select(Destination.SETTINGS)

        navigation.goBack()

        assertEquals(Destination.INBOX, navigation.selected)
        assertEquals(2, inbox.size)
        assertEquals(listOf<NavKey>(SettingsKey), settings)
    }

    @Test
    fun `reselecting Settings on its first screen changes nothing`() {
        navigation.select(Destination.SETTINGS)
        navigation.select(Destination.SETTINGS)

        assertEquals(Destination.SETTINGS, navigation.selected)
        assertEquals(listOf<NavKey>(SettingsKey), settings)
    }

    @Test
    fun `Raise limit on the Downloads screen selects Settings and keeps Downloads as it was`() {
        navigation.select(Destination.DOWNLOADS)
        navigation.openVideo(VIDEO)
        navigation.close(downloads.last())

        navigation.select(Destination.SETTINGS)

        assertEquals(Destination.SETTINGS, navigation.selected)
        assertEquals(listOf<NavKey>(DownloadsKey), downloads)
    }

    @Test
    fun `Battery setting opens the step once over Settings, without the bar`() {
        navigation.select(Destination.SETTINGS)

        navigation.current.openBatterySetting()
        navigation.current.openBatterySetting()

        assertEquals(2, settings.size)
        assertIs<BatterySettingKey>(settings.last())
        assertFalse(navigation.showsNavigationBar())
        assertTrue(navigation.showsMiniPlayer())
    }

    @Test
    fun `the step's back arrow returns to Settings, and a second tap keeps Settings`() {
        navigation.select(Destination.SETTINGS)
        navigation.current.openBatterySetting()
        val step = settings.last()

        navigation.close(step)
        navigation.close(step)
        navigation.close(SettingsKey)

        assertEquals(listOf<NavKey>(SettingsKey), settings)
        assertEquals(Destination.SETTINGS, navigation.selected)
        assertTrue(navigation.showsNavigationBar())
    }

    @Test
    fun `the back gesture on the step returns to Settings`() {
        navigation.select(Destination.SETTINGS)
        navigation.current.openBatterySetting()

        navigation.goBack()

        assertEquals(listOf<NavKey>(SettingsKey), settings)
        assertEquals(Destination.SETTINGS, navigation.selected)
    }

    @Test
    fun `a quick reopen gets a new entry`() {
        navigation.select(Destination.SETTINGS)
        navigation.current.openBatterySetting()
        val first = settings.last()
        navigation.close(first)

        navigation.current.openBatterySetting()

        assertNotEquals(first, settings.last())
    }

    @Test
    fun `the licenses show without the bar and with the mini player, and Settings closes them`() {
        navigation.select(Destination.SETTINGS)
        navigation.current.openLicenses(SettingsKey)
        val list = settings.last()
        navigation.current.openLicenses(list, "rhino")

        assertFalse(navigation.showsNavigationBar())
        assertTrue(settings.showsMiniPlayer())

        navigation.select(Destination.SETTINGS, firstScreen = true)
        assertEquals(listOf<NavKey>(SettingsKey), settings)
    }

    @Test
    fun `Battery setting opens nothing from another screen`() {
        navigation.select(Destination.SETTINGS)
        settings.add(BatterySettingKey("held"))

        navigation.current.openBatterySetting()

        assertEquals(listOf(SettingsKey, BatterySettingKey("held")), settings)
    }
}
