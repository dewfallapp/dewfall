package io.github.dewfallapp.core.model

import kotlin.time.Duration
import kotlin.time.Instant

/**
 * What a search of saved subtitles found: the videos, newest watched first, and whether more lines
 * matched than the search returns. When [hasMore] is true, the lines are those of the videos saved
 * most recently, so a screen must say that more matched. See openspec/specs/transcript-search.
 */
data class SubtitleSearchResults(val videos: List<SubtitleSearchVideo>, val hasMore: Boolean) {
    companion object {
        /** No result, such as for a query with no letter or digit. */
        val EMPTY = SubtitleSearchResults(videos = emptyList(), hasMore = false)
    }
}

/**
 * A watched video with saved subtitles that a search matched, with the details saved with them.
 * Every field is user data, and so is toString, so never log it. See ADR 0007.
 */
data class SubtitleSearchVideo(
    val videoId: VideoId,
    val title: String?,
    val channelId: ChannelId?,
    val channelName: String?,
    /** The video's length, or null when unknown. */
    val duration: Duration?,
    val thumbnails: List<Thumbnail>,
    /** When the video was first marked watched. */
    val watchedAt: Instant,
    /** The matching lines, in the order of their start. */
    val moments: List<SubtitleMoment>,
)

/**
 * One saved line that a search matched. Its text is user data, and so is toString, so never log it.
 * See ADR 0007.
 */
data class SubtitleMoment(
    /** The line's ID among the saved lines, so the lines around it can be found. */
    val lineId: Long,
    /** When the line appears, from the start of the video. */
    val start: Duration,
    /** When the line disappears, from the start of the video. */
    val end: Duration,
    /** The whole line, which may hold line breaks. */
    val text: String,
    /**
     * Where the query's words matched in [text], as ranges of its indices, sorted and not
     * overlapping. A word that matched by its start covers the whole word.
     */
    val matches: List<IntRange>,
)

/**
 * Whether [text] holds a letter or a digit, by [isLetterOrDigit]'s rule. A search for a text with
 * none finds nothing and reads nothing, so Search subtitles shows its screen as before a search.
 */
fun hasLetterOrDigit(text: CharSequence): Boolean = text.codePoints().anyMatch(::isLetterOrDigit)

/**
 * Whether [codePoint] is a letter or a number by its Unicode category: an upper, lower, title case,
 * modifier or other letter, a decimal digit, a letter number such as a Roman numeral, or another
 * number such as a superscript. The search's query builder and Search subtitles share this rule, so
 * the screen searches exactly the texts that can find something.
 */
fun isLetterOrDigit(codePoint: Int): Boolean =
    when (Character.getType(codePoint).toByte()) {
        Character.UPPERCASE_LETTER,
        Character.LOWERCASE_LETTER,
        Character.TITLECASE_LETTER,
        Character.MODIFIER_LETTER,
        Character.OTHER_LETTER,
        Character.DECIMAL_DIGIT_NUMBER,
        Character.LETTER_NUMBER,
        Character.OTHER_NUMBER -> true
        else -> false
    }

/** The numbers that SQLite's offsets() gives for each matched token. */
private const val OFFSETS_PER_TOKEN = 4

/** Where in a token's group of numbers its byte offset and its byte length are. */
private const val BYTE_OFFSET = 2

private const val BYTE_LENGTH = 3

/**
 * The ranges of [text]'s indices that SQLite's full-text offsets() names in [offsets]: four numbers
 * per matched token, of which the third is the token's byte offset and the fourth its byte length,
 * in [text] as UTF-8. Ranges are sorted, and overlapping or touching ones merged. A token whose
 * bytes don't start and end on a character of [text], or that runs past its end, is left out, and
 * an offsets string that isn't numbers in fours gives no range, so this never throws.
 */
fun matchRanges(text: String, offsets: String): List<IntRange> {
    val numbers = offsets.trim().split(' ').filter { it.isNotEmpty() }.map { it.toIntOrNull() }
    if (numbers.isEmpty() || numbers.size % OFFSETS_PER_TOKEN != 0 || null in numbers) {
        return emptyList()
    }
    val byteToIndex = utf8Boundaries(text)
    val ranges = mutableListOf<IntRange>()
    for (token in numbers.filterNotNull().chunked(OFFSETS_PER_TOKEN)) {
        val startByte = token[BYTE_OFFSET]
        val byteLength = token[BYTE_LENGTH]
        val start = byteToIndex[startByte]
        val end = byteToIndex[startByte + byteLength]
        if (byteLength > 0 && start != null && end != null) ranges += start until end
    }
    return merge(ranges)
}

/**
 * The index of [text] at each UTF-8 byte offset that starts a character, and at the byte offset
 * just past its end. A byte inside a character has no entry.
 */
private fun utf8Boundaries(text: String): Map<Int, Int> {
    val boundaries = HashMap<Int, Int>()
    var byte = 0
    var index = 0
    while (index < text.length) {
        boundaries[byte] = index
        val codePoint = text.codePointAt(index)
        byte += utf8Length(codePoint)
        index += Character.charCount(codePoint)
    }
    boundaries[byte] = index
    return boundaries
}

@Suppress("MagicNumber") // UTF-8's own limits.
private fun utf8Length(codePoint: Int): Int =
    when {
        codePoint < 0x80 -> 1
        codePoint < 0x800 -> 2
        codePoint < 0x10000 -> 3
        else -> 4
    }

private fun merge(ranges: List<IntRange>): List<IntRange> {
    val merged = mutableListOf<IntRange>()
    for (range in ranges.sortedBy { it.first }) {
        val last = merged.lastOrNull()
        if (last != null && range.first <= last.last + 1) {
            merged[merged.size - 1] = last.first..maxOf(last.last, range.last)
        } else {
            merged += range
        }
    }
    return merged
}
