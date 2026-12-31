package io.github.dewfallapp.feature.inbox.logic

import io.github.dewfallapp.core.model.DownloadFailure
import io.github.dewfallapp.core.model.DownloadProgress
import io.github.dewfallapp.core.model.DownloadStatus
import io.github.dewfallapp.core.model.SpaceRoom
import io.github.dewfallapp.core.model.SpaceWait
import io.github.dewfallapp.core.model.StorageLimit
import io.github.dewfallapp.core.model.UploadsCheck
import io.github.dewfallapp.core.model.UploadsCheckFailure
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.core.mvi.Next
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

private val ID = VideoId("aaaaaaaaaa1")
private val PROGRESS = DownloadProgress(42, 100)
private val WAIT = SpaceWait(videos = 3, SpaceRoom.AtLimit(StorageLimit.GB_10))
private val FAILED = UploadsCheck(failure = UploadsCheckFailure.CANT_REACH_YOUTUBE)
private val CAUGHT_UP = InboxContent.CaughtUp(channelCount = 2)
private val OFFLINE = InboxState(content = CAUGHT_UP, offline = true)

/** What the inbox's state says while the phone is offline. */
class InboxOfflineTest {
    @Test
    fun `the connection is copied in and changes nothing else`() {
        val before = InboxState(content = CAUGHT_UP, check = FAILED, spaceWait = WAIT)

        val offline = InboxReducer.reduce(before, InboxIntent.ConnectionChanged(offline = true))
        assertEquals(Next(before.copy(offline = true)), offline)

        val online = InboxReducer.reduce(offline.state, InboxIntent.ConnectionChanged(false))
        assertEquals(Next(before), online)
    }

    @Test
    fun `the offline banner shows where a check is offered, also while one runs`() {
        val videos = InboxContent.Videos(emptyList())
        assertTrue(InboxState(content = videos, offline = true).offlineBanner)
        assertTrue(InboxState(content = CAUGHT_UP, offline = true).offlineBanner)
        val running = UploadsCheck(running = true)
        assertTrue(InboxState(content = videos, check = running, offline = true).offlineBanner)

        assertFalse(InboxState(content = videos).offlineBanner)
        assertFalse(InboxState(content = null, offline = true).offlineBanner)
        assertFalse(InboxState(content = InboxContent.NoChannels, offline = true).offlineBanner)
        assertFalse(InboxState(content = InboxContent.Unreadable, offline = true).offlineBanner)
    }

    @Test
    fun `the offline banner comes before each other banner and before both`() {
        val content = CAUGHT_UP
        for (state in
            listOf(
                InboxState(content, check = FAILED, offline = true),
                InboxState(content, spaceWait = WAIT, offline = true),
                InboxState(content, check = FAILED, spaceWait = WAIT, offline = true),
            )) {
            assertTrue(state.offlineBanner)
            assertNull(state.banner)
            assertNull(state.storageBanner)
        }

        val online = InboxState(content, check = FAILED, spaceWait = WAIT)
        assertFalse(online.offlineBanner)
        assertEquals(UploadsCheckFailure.CANT_REACH_YOUTUBE, online.banner)
        assertNull(online.storageBanner)
    }

    @Test
    fun `each check that the user runs offline has the banner read again when it ends`() {
        val first = after(OFFLINE, InboxIntent.CheckForNewVideos, InboxIntent.UserCheckEnded)
        assertEquals(OFFLINE.copy(offlineChecks = 1), first)

        // The second check fails as the first did, so its failure is no change of the state.
        val failed = InboxIntent.CheckChanged(FAILED)
        val second =
            after(first, failed, InboxIntent.CheckForNewVideos, failed, InboxIntent.UserCheckEnded)
        assertEquals(OFFLINE.copy(check = FAILED, offlineChecks = 2), second)
    }

    @Test
    fun `a check that only the app started has nothing read again`() {
        val running = InboxIntent.CheckChanged(UploadsCheck(running = true))

        val ended = after(OFFLINE, running, InboxIntent.CheckChanged(UploadsCheck()))

        assertEquals(OFFLINE, ended)
    }

    @Test
    fun `the phone going offline during a check has the banner read once`() {
        val online = InboxState(content = CAUGHT_UP)
        val offline = InboxIntent.ConnectionChanged(offline = true)

        val ended =
            after(online, InboxIntent.CheckForNewVideos, offline, InboxIntent.UserCheckEnded)

        assertTrue(ended.offlineBanner)
        assertEquals(0, ended.offlineChecks)
    }

    @Test
    fun `a network that returns during a check leaves nothing to read again`() {
        val ended =
            after(
                OFFLINE,
                InboxIntent.CheckForNewVideos,
                InboxIntent.ConnectionChanged(offline = false),
                InboxIntent.ConnectionChanged(offline = true),
                InboxIntent.UserCheckEnded,
            )

        assertEquals(OFFLINE, ended)
    }

    @Test
    fun `no other banner takes the offline one's place where none may show`() {
        val state = InboxState(InboxContent.NoChannels, FAILED, spaceWait = WAIT, offline = true)

        assertFalse(state.offlineBanner)
        assertNull(state.banner)
        assertNull(state.storageBanner)
    }

    @Test
    fun `offline, a video with no download and the app's waiting ones can't stream`() {
        assertTrue(InboxState(downloads = emptyMap(), offline = true).cantStream(ID))
        assertTrue(offlineWith(DownloadStatus.NotDownloaded).cantStream(ID))
        assertTrue(offlineWith(DownloadStatus.Waiting(PROGRESS, byApp = true)).cantStream(ID))
        assertTrue(
            offlineWith(DownloadStatus.Waiting(PROGRESS, forSpace = true, byApp = true))
                .cantStream(ID),
        )
    }

    @Test
    fun `offline, every other video keeps its status`() {
        for (status in
            listOf(
                DownloadStatus.Waiting(PROGRESS),
                DownloadStatus.Downloading(PROGRESS),
                DownloadStatus.Paused(PROGRESS),
                DownloadStatus.Failed(DownloadFailure.YOUTUBE),
                DownloadStatus.Failed(DownloadFailure.NO_SPACE),
                DownloadStatus.Downloaded(bytes = 100),
            )) {
            assertFalse(offlineWith(status).cantStream(ID), "$status")
        }
    }

    @Test
    fun `no row says it online or while the statuses can't be read`() {
        assertFalse(InboxState(downloads = emptyMap()).cantStream(ID))
        val waiting = DownloadStatus.Waiting(PROGRESS, byApp = true)
        assertFalse(InboxState(downloads = mapOf(ID to waiting)).cantStream(ID))
        assertFalse(InboxState(downloads = null, offline = true).cantStream(ID))
    }

    private fun after(state: InboxState, vararg intents: InboxIntent): InboxState =
        intents.fold(state) { before, intent -> InboxReducer.reduce(before, intent).state }

    private fun offlineWith(status: DownloadStatus) =
        InboxState(downloads = mapOf(ID to status), offline = true)
}
