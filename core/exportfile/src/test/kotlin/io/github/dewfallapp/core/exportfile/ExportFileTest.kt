package io.github.dewfallapp.core.exportfile

import io.github.dewfallapp.core.model.ChannelId
import io.github.dewfallapp.core.model.StorageLimit
import io.github.dewfallapp.core.model.SubtitleRetention
import io.github.dewfallapp.core.model.VideoId
import io.github.dewfallapp.core.model.WatchedCleanup
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlin.time.Instant

class ExportFileTest {
    // Writing and reading back

    @Test
    fun `a file reads back as the data it was written from`() {
        val data = fullData()

        assertEquals(data, readBack(data))
    }

    @Test
    fun `empty lists read back`() {
        val data = emptyData()

        assertEquals(data, readBack(data))
    }

    @Test
    fun `every cleanup choice and limit reads back`() {
        for (watched in WatchedCleanup.entries) {
            for (limit in StorageLimit.entries) {
                val data =
                    emptyData()
                        .copy(
                            settings =
                                ExportedSettings(
                                    limit,
                                    watched,
                                    clearUnwatched = true,
                                    keepSubtitles = SubtitleRetention.DEFAULT,
                                ),
                        )

                assertEquals(data, readBack(data))
            }
        }
    }

    @Test
    fun `every subtitle choice reads back under its own name`() {
        val names =
            mapOf(
                SubtitleRetention.THREE_MONTHS to "three_months",
                SubtitleRetention.SIX_MONTHS to "six_months",
                SubtitleRetention.ONE_YEAR to "one_year",
                SubtitleRetention.FOREVER to "forever",
            )
        for ((choice, name) in names) {
            val data =
                emptyData().copy(settings = emptyData().settings.copy(keepSubtitles = choice))

            assertTrue(write(data).contains(""""keepSubtitles":"$name""""), name)
            assertEquals(data, readBack(data))
        }
    }

    @Test
    fun `data with no subtitle choice isn't written`() {
        val data = emptyData().copy(settings = emptyData().settings.copy(keepSubtitles = null))
        val out = ByteArrayOutputStream()

        assertFailsWith<IllegalArgumentException> {
            ExportFileWriter.write(data, EXPORTED_AT, out)
        }
        assertEquals(0, out.size())
    }

    @Test
    fun `the file is exactly the format of version 2`() {
        // This pins the format: a change here is a change of the file that users keep, which needs
        // a new version. See docs/adr/0014-the-export-file-format.md.
        val text = write(fullData())

        assertEquals(
            """{"format":"dewfall-export","version":2,"exportedAt":"2026-12-08T20:15:00Z",""" +
                """"subscriptions":[{"channelId":"$CHANNEL_A","name":"Channel A",""" +
                """"subscribedAt":"2026-11-24T09:00:00Z"}],""" +
                """"watchStates":[{"videoId":"$VIDEO_A","positionMs":250000,"watchedAt":null,""" +
                """"updatedAt":"2026-12-01T10:00:00Z"},{"videoId":"$VIDEO_B","positionMs":0,""" +
                """"watchedAt":"2026-12-02T10:00:00.500Z",""" +
                """"updatedAt":"2026-12-02T10:00:00.500Z"}],""" +
                """"kept":[{"videoId":"$VIDEO_B","keptAt":"2026-12-03T08:00:00Z"}],""" +
                """"hadDownload":["$VIDEO_C"],""" +
                """"settings":{"storageLimitGb":20,"deleteWatched":"after_a_week",""" +
                """"clearUnwatched":true,"keepSubtitles":"one_year"}}""",
            text,
        )
    }

    @Test
    fun `a file of version 1 reads, with no subtitle choice`() {
        val text =
            write(fullData())
                .replace(""""version":2""", """"version":1""")
                .replace(""","keepSubtitles":"one_year"""", "")
        val settings = fullData().settings.copy(keepSubtitles = null)

        assertEquals(ExportRead.Read(fullData().copy(settings = settings)), read(text))
    }

    @Test
    fun `a file of version 1 with a subtitle choice isn't readable`() {
        val text = write(fullData()).replace(""""version":2""", """"version":1""")

        assertEquals(ExportRead.NotReadable, read(text))
    }

    @Test
    fun `a file of version 2 with no subtitle choice isn't readable`() {
        val text = write(fullData()).replace(""","keepSubtitles":"one_year"""", "")

        assertEquals(ExportRead.NotReadable, read(text))
    }

    @Test
    fun `a subtitle name that isn't a choice isn't readable`() {
        val text = write(fullData()).replace("one_year", "ONE_YEAR")

        assertEquals(ExportRead.NotReadable, read(text))
    }

    // Versions

    @Test
    fun `a newer version is told apart, whatever its body holds`() {
        val read = read("""{"format":"dewfall-export","version":3,"somethingNew":[1,2,3]}""")

        assertEquals(ExportRead.Newer(3), read)
    }

    @Test
    fun `a version below 1 isn't readable`() {
        assertEquals(
            ExportRead.NotReadable,
            read(write(fullData()).replace(""""version":2""", """"version":0""")),
        )
    }

    @Test
    fun `another format isn't readable`() {
        val text = write(fullData()).replace("dewfall-export", "other-export")

        assertEquals(ExportRead.NotReadable, read(text))
    }

    @Test
    fun `JSON with no format isn't readable`() {
        assertEquals(ExportRead.NotReadable, read("""{"version":1}"""))
        assertEquals(ExportRead.NotReadable, read("""[1,2,3]"""))
        assertEquals(ExportRead.NotReadable, read(""))
    }

    // A strict body

    @Test
    fun `a missing key isn't readable`() {
        val text = write(fullData()).replace(""","hadDownload":["$VIDEO_C"]""", "")

        assertEquals(ExportRead.NotReadable, read(text))
    }

    @Test
    fun `a missing null watchedAt isn't readable`() {
        val text = write(fullData()).replace(""""watchedAt":null,""", "")

        assertEquals(ExportRead.NotReadable, read(text))
    }

    @Test
    fun `an unknown key in a known version isn't readable`() {
        val text = write(fullData()).replace(""""kept":""", """"extra":1,"kept":""")

        assertEquals(ExportRead.NotReadable, read(text))
    }

    @Test
    fun `a wrong type isn't readable`() {
        // kotlinx.serialization takes a number in quotes, such as "250000", as the number, so the
        // wrong types here are ones it can't read as the key's type.
        val data = write(fullData())

        assertEquals(
            ExportRead.NotReadable,
            read(data.replace(""""positionMs":250000""", """"positionMs":true""")),
        )
        assertEquals(
            ExportRead.NotReadable,
            read(data.replace(""""clearUnwatched":true""", """"clearUnwatched":1""")),
        )
        assertEquals(
            ExportRead.NotReadable,
            read(data.replace(""""hadDownload":["$VIDEO_C"]""", """"hadDownload":"$VIDEO_C"""")),
        )
    }

    @Test
    fun `a number in quotes reads as the number`() {
        // One of the two slips that ADR 0014 accepts: kotlinx.serialization reads "250000" as
        // 250000, so a hand-edited file with a quoted number still imports. This pins that.
        val text =
            write(fullData())
                .replace(""""positionMs":250000""", """"positionMs":"250000"""")
                .replace(""""storageLimitGb":20""", """"storageLimitGb":"20"""")

        assertEquals(readBack(fullData()), assertIs<ExportRead.Read>(read(text)).data)
    }

    @Test
    fun `a channel ID that isn't one isn't readable`() {
        val text = write(fullData()).replace(CHANNEL_A, "not-a-channel")

        assertEquals(ExportRead.NotReadable, read(text))
    }

    @Test
    fun `a video ID that isn't one isn't readable`() {
        val text = write(fullData()).replace(VIDEO_C, "short")

        assertEquals(ExportRead.NotReadable, read(text))
    }

    @Test
    fun `a time that isn't an instant isn't readable`() {
        val text = write(fullData()).replace("2026-12-03T08:00:00Z", "yesterday")

        assertEquals(ExportRead.NotReadable, read(text))
    }

    @Test
    fun `a negative position isn't readable`() {
        val text = write(fullData()).replace(""""positionMs":250000""", """"positionMs":-1""")

        assertEquals(ExportRead.NotReadable, read(text))
    }

    @Test
    fun `a limit that isn't a choice isn't readable`() {
        val text = write(fullData()).replace(""""storageLimitGb":20""", """"storageLimitGb":30""")

        assertEquals(ExportRead.NotReadable, read(text))
    }

    @Test
    fun `a cleanup name that isn't a choice isn't readable`() {
        val text = write(fullData()).replace("after_a_week", "AFTER_A_WEEK")

        assertEquals(ExportRead.NotReadable, read(text))
    }

    @Test
    fun `a channel listed twice isn't readable`() {
        val data = fullData()
        val twice = data.copy(subscriptions = data.subscriptions + data.subscriptions)

        assertEquals(ExportRead.NotReadable, read(write(twice)))
    }

    @Test
    fun `a video listed twice in one list isn't readable`() {
        val data = fullData()

        assertEquals(
            ExportRead.NotReadable,
            read(write(data.copy(watchStates = data.watchStates + data.watchStates.first()))),
        )
        assertEquals(ExportRead.NotReadable, read(write(data.copy(kept = data.kept + data.kept))))
        assertEquals(
            ExportRead.NotReadable,
            read(write(data.copy(hadDownload = data.hadDownload + data.hadDownload))),
        )
    }

    @Test
    fun `the same video in different lists is readable`() {
        val data = fullData().copy(hadDownload = listOf(video(VIDEO_A), video(VIDEO_B)))

        assertEquals(data, readBack(data))
    }

    // Damaged and other files

    @Test
    fun `a file cut short isn't readable`() {
        val text = write(fullData())

        assertEquals(ExportRead.NotReadable, read(text.substring(0, text.length - 10)))
    }

    @Test
    fun `bytes that aren't UTF-8 JSON aren't readable`() {
        val bytes =
            byteArrayOf(
                0x89.toByte(),
                'P'.code.toByte(),
                'N'.code.toByte(),
                'G'.code.toByte(),
                0,
                -1,
                -2,
            )

        assertEquals(ExportRead.NotReadable, ExportFileReader.read(ByteArrayInputStream(bytes)))
    }

    // Limits

    @Test
    fun `a valid file just under the byte limit reads`() {
        val text = fileNearLimit()
        assertTrue(text.length <= ExportFormat.MAX_BYTES, "The file must fit under the limit")
        assertTrue(
            text.length > ExportFormat.MAX_BYTES - WATCH_ENTRY.length - 1,
            "It must be near it",
        )

        val read = read(text)

        assertIs<ExportRead.Read>(read)
        assertEquals(watchEntriesNearLimit(), read.data.watchStates.size)
    }

    @Test
    fun `a file over the byte limit stops being read at the limit`() {
        val counting = CountingStream(endless())

        val read = ExportFileReader.read(counting)

        assertEquals(ExportRead.NotReadable, read)
        assertTrue(
            counting.bytesRead <= ExportFormat.MAX_BYTES + 64 * 1024,
            "It read ${counting.bytesRead} bytes",
        )
    }

    @Test
    fun `a file of exactly the byte limit is written`() {
        val size = write(fullData()).toByteArray().size.toLong()
        val out = ByteArrayOutputStream()

        ExportFileWriter.write(fullData(), EXPORTED_AT, out, maxBytes = size)

        assertEquals(write(fullData()), out.toString(Charsets.UTF_8))
    }

    @Test
    fun `a file over the byte limit isn't written past it`() {
        val size = write(fullData()).toByteArray().size.toLong()
        val out = ByteArrayOutputStream()

        assertFailsWith<IOException> {
            ExportFileWriter.write(fullData(), EXPORTED_AT, out, maxBytes = size - 1)
        }

        assertTrue(out.size() < size, "It wrote ${out.size()} bytes")
    }

    @Test
    fun `a list of the most entries reads, and one entry more isn't readable`() {
        val most = ExportFormat.MAX_ENTRIES

        assertIs<ExportRead.Read>(read(fileOfIds(count = most)))
        assertEquals(ExportRead.NotReadable, read(fileOfIds(count = most + 1)))
    }

    @Test
    fun `a list of the most entries is written`() {
        val most = emptyData().copy(hadDownload = List(ExportFormat.MAX_ENTRIES) { video(id(it)) })

        assertTrue(ExportFileWriter.fitsEntryLimit(most))
        assertEquals(most, readBack(most))
    }

    @Test
    fun `any list with one entry more than the most isn't written at all`() {
        val count = ExportFormat.MAX_ENTRIES + 1
        val full = fullData()
        // The check comes before writing, so the same entry repeated is enough.
        val overs =
            listOf(
                emptyData().copy(subscriptions = List(count) { full.subscriptions[0] }),
                emptyData().copy(watchStates = List(count) { full.watchStates[0] }),
                emptyData().copy(kept = List(count) { full.kept[0] }),
                emptyData().copy(hadDownload = List(count) { full.hadDownload[0] }),
            )
        for (over in overs) {
            val out = ByteArrayOutputStream()

            assertFalse(ExportFileWriter.fitsEntryLimit(over))
            assertFailsWith<IOException> { ExportFileWriter.write(over, EXPORTED_AT, out) }
            assertEquals(0, out.size())
        }
    }

    @Test
    fun `a newer file with a list over the most entries is told apart`() {
        // The header read skips the lists, so only a version the app reads has its lists counted.
        val text =
            fileOfIds(count = ExportFormat.MAX_ENTRIES + 1)
                .replace(""""version":2""", """"version":3""")

        assertEquals(ExportRead.Newer(3), read(text))
    }

    @Test
    fun `a newer file nested to the most depth is told apart, and one level more isn't readable`() {
        // The object of the file itself is the first level.
        fun nested(depth: Int) =
            """{"format":"dewfall-export","version":3,"x":""" +
                "[".repeat(depth - 1) +
                "]".repeat(depth - 1) +
                "}"

        assertEquals(ExportRead.Newer(3), read(nested(depth = ExportFormat.MAX_DEPTH)))
        assertEquals(ExportRead.NotReadable, read(nested(depth = ExportFormat.MAX_DEPTH + 1)))
    }

    @Test
    fun `a newer file over the byte limit isn't readable`() {
        val start = """{"format":"dewfall-export","version":3,"x":""""
        val text = StringBuilder(ExportFormat.MAX_BYTES.toInt() + start.length + 2)
        text.append(start)
        while (text.length <= ExportFormat.MAX_BYTES) {
            text.append('a')
        }
        text.append("\"}")

        assertEquals(ExportRead.NotReadable, read(text.toString()))
    }

    @Test
    fun `a file of open brackets up to the byte limit under an unknown key isn't readable`() {
        // Skipping this key's value would grow a stack of one entry for each bracket. A test JVM's
        // heap may hold that stack, so this only shows that such a file is refused; the test of 16
        // and 17 levels is the one that fails without the cap.
        val start = """{"format":"dewfall-export","version":3,"x":"""
        val text = StringBuilder(ExportFormat.MAX_BYTES.toInt())
        text.append(start)
        while (text.length < ExportFormat.MAX_BYTES) {
            text.append('[')
        }

        assertEquals(ExportRead.NotReadable, read(text.toString()))
    }

    @Test
    fun `brackets, quotes and backslashes inside strings don't count toward the depth`() {
        val name = "a\\\"" + "[{".repeat(ExportFormat.MAX_DEPTH)
        val data =
            fullData().let { full ->
                full.copy(subscriptions = full.subscriptions.map { it.copy(name = name) })
            }

        assertEquals(data, readBack(data))
    }

    // The stream

    @Test
    fun `an IOException from the stream is passed on`() {
        val failing =
            object : InputStream() {
                override fun read(): Int = throw IOException("gone")

                override fun read(b: ByteArray, off: Int, len: Int): Int = throw IOException("gone")
            }

        assertFailsWith<IOException> { ExportFileReader.read(failing) }
    }

    @Test
    fun `the reader leaves the stream open`() {
        val stream = ClosingWatch(ByteArrayInputStream(write(fullData()).toByteArray()))

        ExportFileReader.read(stream)

        assertEquals(false, stream.closed)
    }
}

private const val CHANNEL_A = "UCaaaaaaaaaaaaaaaaaaaaaa"
private const val VIDEO_A = "aaaaaaaaaaa"
private const val VIDEO_B = "bbbbbbbbbbb"
private const val VIDEO_C = "ccccccccccc"

private val EXPORTED_AT = Instant.parse("2026-12-08T20:15:00Z")

private fun video(id: String) = VideoId(id)

private fun fullData() =
    UserData(
        subscriptions =
            listOf(
                ExportedChannel(
                    ChannelId(CHANNEL_A),
                    "Channel A",
                    Instant.parse("2026-11-24T09:00:00Z"),
                ),
            ),
        watchStates =
            listOf(
                ExportedWatchState(
                    video(VIDEO_A),
                    positionMs = 250_000,
                    watchedAt = null,
                    updatedAt = Instant.parse("2026-12-01T10:00:00Z"),
                ),
                ExportedWatchState(
                    video(VIDEO_B),
                    positionMs = 0,
                    watchedAt = Instant.parse("2026-12-02T10:00:00.5Z"),
                    updatedAt = Instant.parse("2026-12-02T10:00:00.5Z"),
                ),
            ),
        kept = listOf(ExportedKeep(video(VIDEO_B), Instant.parse("2026-12-03T08:00:00Z"))),
        hadDownload = listOf(video(VIDEO_C)),
        settings =
            ExportedSettings(
                StorageLimit.GB_20,
                WatchedCleanup.AFTER_A_WEEK,
                clearUnwatched = true,
                keepSubtitles = SubtitleRetention.ONE_YEAR,
            ),
    )

private fun emptyData() =
    UserData(
        subscriptions = emptyList(),
        watchStates = emptyList(),
        kept = emptyList(),
        hadDownload = emptyList(),
        settings =
            ExportedSettings(
                StorageLimit.DEFAULT,
                WatchedCleanup.DEFAULT,
                clearUnwatched = false,
                keepSubtitles = SubtitleRetention.DEFAULT,
            ),
    )

private fun write(data: UserData): String {
    val out = ByteArrayOutputStream()
    ExportFileWriter.write(data, EXPORTED_AT, out)
    return out.toString(Charsets.UTF_8)
}

private fun read(text: String): ExportRead =
    ExportFileReader.read(ByteArrayInputStream(text.toByteArray(Charsets.UTF_8)))

private fun readBack(data: UserData): UserData {
    val read = read(write(data))
    assertIs<ExportRead.Read>(read)
    return read.data
}

/** The ID of video [index]: 11 characters from YouTube's alphabet, different for each index. */
private fun id(index: Int): String {
    val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
    val chars = CharArray(11)
    var rest = index.toLong()
    for (i in 10 downTo 0) {
        chars[i] = alphabet[(rest % alphabet.length).toInt()]
        rest /= alphabet.length
    }
    return String(chars)
}

private const val FILE_START =
    """{"format":"dewfall-export","version":2,"exportedAt":"2026-12-08T20:15:00Z",""" +
        """"subscriptions":[],"watchStates":[],"kept":[],"hadDownload":["""
private const val FILE_END =
    """],"settings":{"storageLimitGb":10,"deleteWatched":"next_night","clearUnwatched":false,""" +
        """"keepSubtitles":"forever"}}"""

/** A valid file whose `hadDownload` lists [count] different IDs. */
private fun fileOfIds(count: Int): String {
    val text = StringBuilder(FILE_START.length + FILE_END.length + count * ID_ENTRY_BYTES)
    text.append(FILE_START)
    for (index in 0 until count) {
        if (index > 0) text.append(',')
        text.append('"').append(id(index)).append('"')
    }
    return text.append(FILE_END).toString()
}

/** Each listed ID takes its 11 characters, two quotes and a comma. */
private const val ID_ENTRY_BYTES = 14

/** One watch state in the file, with "VIDEO_ID___" to replace by an ID, and its comma. */
private const val WATCH_ENTRY =
    """{"videoId":"VIDEO_ID___","positionMs":123456789,"watchedAt":"2026-12-02T10:00:00Z",""" +
        """"updatedAt":"2026-12-02T10:00:00Z"},"""

private const val NEAR_START =
    """{"format":"dewfall-export","version":2,"exportedAt":"2026-12-08T20:15:00Z",""" +
        """"subscriptions":[],"watchStates":["""
private const val NEAR_END =
    """],"kept":[],"hadDownload":[],""" +
        """"settings":{"storageLimitGb":10,"deleteWatched":"next_night","clearUnwatched":false,""" +
        """"keepSubtitles":"forever"}}"""

/** How many watch states fill a file to just under the byte limit. */
private fun watchEntriesNearLimit(): Int =
    ((ExportFormat.MAX_BYTES - NEAR_START.length - NEAR_END.length + 1) / WATCH_ENTRY.length)
        .toInt()

/** A valid file of watch states, all different videos, just under the byte limit. */
private fun fileNearLimit(): String {
    val count = watchEntriesNearLimit()
    val text = StringBuilder(ExportFormat.MAX_BYTES.toInt())
    text.append(NEAR_START)
    for (index in 0 until count) {
        text.append(WATCH_ENTRY.replace("VIDEO_ID___", id(index)))
    }
    // The last entry's comma goes.
    text.setLength(text.length - 1)
    return text.append(NEAR_END).toString()
}

/** A stream that never ends, of a valid file's start and IDs after it. */
private fun endless(): InputStream =
    object : InputStream() {
        private val start = FILE_START.toByteArray()
        private var position = 0L

        override fun read(): Int {
            val at = position++
            return if (at < start.size) start[at.toInt()].toInt() else 'a'.code
        }
    }

private class CountingStream(private val inner: InputStream) : InputStream() {
    var bytesRead = 0L
        private set

    override fun read(): Int = inner.read().also { if (it >= 0) bytesRead++ }

    override fun read(b: ByteArray, off: Int, len: Int): Int =
        inner.read(b, off, len).also { if (it > 0) bytesRead += it }
}

private class ClosingWatch(inner: InputStream) : java.io.FilterInputStream(inner) {
    var closed = false
        private set

    override fun close() {
        closed = true
        super.close()
    }
}
