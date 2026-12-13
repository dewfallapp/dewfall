package io.github.dewfallapp.navigation

import androidx.navigation3.runtime.NavKey
import io.github.dewfallapp.core.model.ChannelId
import io.github.dewfallapp.core.model.VideoId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlinx.serialization.json.Json

private const val ID = "aqz-KE-bpKQ"

/** A made-up ID in a channel ID's form, never a real channel's. */
private val CHANNEL_ID = "UC" + "0".repeat(21) + "1"

class NavKeysTest {
    @Test
    fun `a PlayerKey's text holds no video ID`() {
        val key = PlayerKey(VideoId(ID), entryId = "6f1c0d4e-0000-4000-8000-000000000000")

        assertFalse(ID in key.toString())
    }

    @Test
    fun `a PlayerKey's text holds no moment`() {
        val key =
            PlayerKey(
                VideoId(ID),
                entryId = "6f1c0d4e-0000-4000-8000-000000000000",
                startAtMs = 1_104_000L,
            )

        assertEquals("PlayerKey(hidden)", key.toString())
    }

    @Test
    fun `a PlayerKey with a moment survives being saved and restored`() {
        val key =
            PlayerKey(
                VideoId(ID),
                entryId = "6f1c0d4e-0000-4000-8000-000000000000",
                startAtMs = 1_104_000L,
            )

        val saved = Json.encodeToString(PlayerKey.serializer(), key)

        assertEquals(key, Json.decodeFromString(PlayerKey.serializer(), saved))
    }

    @Test
    fun `a PlayerKey saved before it had a moment restores without one`() {
        val saved = """{"videoId":"$ID","entryId":"6f1c0d4e-0000-4000-8000-000000000000"}"""

        val key = Json.decodeFromString(PlayerKey.serializer(), saved)

        assertEquals(VideoId(ID), key.videoId)
        assertNull(key.startAtMs)
    }

    @Test
    fun `entries opened for the same video get content keys without the ID, and different ones`() {
        val backStack = mutableListOf<NavKey>(InboxKey)

        backStack.openVideo(VideoId(ID))
        val first = backStack.last() as PlayerKey
        backStack.close(first)
        backStack.openVideo(VideoId(ID))
        val second = backStack.last() as PlayerKey

        assertFalse(ID in first.entryId)
        assertFalse(ID in second.entryId)
        assertNotEquals(first.entryId, second.entryId)
    }

    @Test
    fun `a PlayerKey survives being saved and restored`() {
        val key = PlayerKey(VideoId(ID), entryId = "6f1c0d4e-0000-4000-8000-000000000000")

        val saved = Json.encodeToString(PlayerKey.serializer(), key)

        assertEquals(key, Json.decodeFromString(PlayerKey.serializer(), saved))
        assertEquals(InboxKey, Json.decodeFromString(InboxKey.serializer(), "{}"))
        val search = SearchKey(entryId = "6f1c0d4e-0000-4000-8000-000000000001")
        assertEquals(
            search,
            Json.decodeFromString(
                SearchKey.serializer(),
                Json.encodeToString(SearchKey.serializer(), search),
            ),
        )
        val withText = SearchKey(entryId = "6f1c0d4e-0000-4000-8000-000000000003", "light")
        assertEquals(
            withText,
            Json.decodeFromString(
                SearchKey.serializer(),
                Json.encodeToString(SearchKey.serializer(), withText),
            ),
        )
        val subtitles = SubtitleSearchKey(entryId = "6f1c0d4e-0000-4000-8000-000000000004")
        assertEquals(
            subtitles,
            Json.decodeFromString(
                SubtitleSearchKey.serializer(),
                Json.encodeToString(SubtitleSearchKey.serializer(), subtitles),
            ),
        )
        val takeout = TakeoutImportKey(entryId = "6f1c0d4e-0000-4000-8000-000000000002")
        assertEquals(
            takeout,
            Json.decodeFromString(
                TakeoutImportKey.serializer(),
                Json.encodeToString(TakeoutImportKey.serializer(), takeout),
            ),
        )
    }

    @Test
    fun `a SearchKey's text holds no start text`() {
        val key = SearchKey(entryId = "6f1c0d4e-0000-4000-8000-000000000005", "sourdough")

        assertFalse("sourdough" in key.toString())
    }

    @Test
    fun `restoring a saved key checks the video ID`() {
        val saved = """{"videoId":"not an ID","entryId":"x"}"""

        // VideoId's constructor refuses the text, and its message doesn't repeat it.
        val error =
            assertFailsWith<IllegalArgumentException> {
                Json.decodeFromString(PlayerKey.serializer(), saved)
            }
        assertFalse("not an ID" in error.message.orEmpty())
    }

    @Test
    fun `a ChannelKey's text holds no channel ID`() {
        val key =
            ChannelKey(ChannelId(CHANNEL_ID), entryId = "6f1c0d4e-0000-4000-8000-000000000000")

        assertFalse(CHANNEL_ID in key.toString())
    }

    @Test
    fun `a ChannelKey survives being saved and restored`() {
        val key =
            ChannelKey(ChannelId(CHANNEL_ID), entryId = "6f1c0d4e-0000-4000-8000-000000000000")

        val saved = Json.encodeToString(ChannelKey.serializer(), key)

        assertEquals(key, Json.decodeFromString(ChannelKey.serializer(), saved))
    }

    @Test
    fun `restoring a saved ChannelKey checks the channel ID`() {
        val saved = """{"channelId":"not an ID","entryId":"x"}"""

        val error =
            assertFailsWith<IllegalArgumentException> {
                Json.decodeFromString(ChannelKey.serializer(), saved)
            }
        assertFalse("not an ID" in error.message.orEmpty())
    }
}
