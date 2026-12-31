package io.github.dewfallapp.navigation

import androidx.navigation3.runtime.NavKey
import io.github.dewfallapp.core.model.ChannelId
import io.github.dewfallapp.core.model.SubtitleMoment
import io.github.dewfallapp.core.model.VideoId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.seconds
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject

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
    fun `a LicensesKey survives being saved and restored, with and without a project`() {
        for (id in listOf(null, "rhino")) {
            val key = LicensesKey(entryId = "6f1c0d4e-0000-4000-8000-000000000008", id = id)

            val saved = Json.encodeToString(LicensesKey.serializer(), key)

            assertEquals(key, Json.decodeFromString(LicensesKey.serializer(), saved))
        }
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

    @Test
    fun `a SubtitleTextKey survives being saved and restored, and its text hides it all`() {
        val key =
            SubtitleTextKey(
                VideoId(ID),
                lineId = 7,
                startAtMs = 750_000L,
                matches = listOf(4, 8, 20, 24),
                entryId = "6f1c0d4e-0000-4000-8000-000000000006",
            )

        val saved = Json.encodeToString(SubtitleTextKey.serializer(), key)
        val restored = Json.decodeFromString(SubtitleTextKey.serializer(), saved)

        assertEquals(key, restored)
        assertEquals(listOf(4..8, 20..24), restored.matchRanges)
        assertEquals("SubtitleTextKey(hidden)", key.toString())
    }

    @Test
    fun `a SubtitleTextKey made from a result saves none of the line's text or the query`() {
        val query = "light star"
        val text = "The light from a star is a mix of colors"
        val moment = SubtitleMoment(7, 750.seconds, 754.seconds, text, listOf(4..8, 17..20))
        val search = SubtitleSearchKey(entryId = "6f1c0d4e-0000-4000-8000-000000000007")
        val backStack = mutableListOf<NavKey>(search)

        backStack.openSubtitleText(search, VideoId(ID), moment)
        val key = backStack.last() as SubtitleTextKey
        val saved = Json.encodeToJsonElement(SubtitleTextKey.serializer(), key).jsonObject

        // Exactly these values and no others, so nothing of the text can hide in one.
        val expected =
            mapOf(
                "videoId" to JsonPrimitive(ID),
                "lineId" to JsonPrimitive(7),
                "startAtMs" to JsonPrimitive(750_000),
                "matches" to JsonArray(listOf(4, 8, 17, 20).map(::JsonPrimitive)),
                "entryId" to JsonPrimitive(key.entryId),
            )
        assertEquals<Map<String, Any>>(expected, saved)
        for (word in (text.split(" ") + query.split(" ")).filter { it.length > 2 }) {
            assertFalse(word in saved.values.toString(), "A saved value holds a word")
        }
    }
}
