package io.github.dewfallapp.core.data.subtitles

/** Only this many words of a query count, as the transcript-search spec says. */
internal const val MAX_QUERY_WORDS = 20

/** A last part with at least this many code points matches the words that start with it. */
private const val PREFIX_MIN_CODE_POINTS = 2

/**
 * The full-text match expression that finds the saved lines holding every word of [query], or null
 * when [query] holds no letter or digit, so nothing needs searching. The query is plain words: each
 * of its first [MAX_QUERY_WORDS] words, split at white space, becomes one quoted phrase of its
 * parts, the runs of letters, numbers, marks and private-use characters, with a star after the last
 * part when it has two or more code points. Other characters, quotes included, only separate parts,
 * so no word can act as an operator. See openspec/specs/transcript-search/spec.md and
 * docs/architecture.md#searching-subtitles.
 */
internal fun subtitleMatch(query: String): String? {
    val phrases =
        query
            .split(WHITE_SPACE)
            .filter { it.isNotEmpty() }
            .take(MAX_QUERY_WORDS)
            .mapNotNull { phraseOf(it) }
    return if (phrases.isEmpty()) null else phrases.joinToString(" ")
}

/** White space, Unicode's space separators such as the no-break space included. */
private val WHITE_SPACE = Regex("[\\s\\p{Z}]+")

/** The quoted phrase of [word]'s parts, or null when it has no part with a letter or digit. */
private fun phraseOf(word: String): String? {
    val parts = partsOf(word).filter { part -> part.codePoints().anyMatch(::isLetterOrDigit) }
    if (parts.isEmpty()) return null
    val last = parts.last()
    val star = if (last.codePointCount(0, last.length) >= PREFIX_MIN_CODE_POINTS) "*" else ""
    return "\"" + parts.joinToString(" ") + star + "\""
}

/** The runs of [word]'s characters that are letters, numbers, marks or private use. */
private fun partsOf(word: String): List<String> {
    val parts = mutableListOf<String>()
    val part = StringBuilder()
    var index = 0
    while (index < word.length) {
        val codePoint = word.codePointAt(index)
        if (isPartOfAWord(codePoint)) {
            part.appendCodePoint(codePoint)
        } else if (part.isNotEmpty()) {
            parts += part.toString()
            part.clear()
        }
        index += Character.charCount(codePoint)
    }
    if (part.isNotEmpty()) parts += part.toString()
    return parts
}

private fun isLetterOrDigit(codePoint: Int): Boolean =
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

private fun isPartOfAWord(codePoint: Int): Boolean =
    isLetterOrDigit(codePoint) ||
        when (Character.getType(codePoint).toByte()) {
            Character.NON_SPACING_MARK,
            Character.COMBINING_SPACING_MARK,
            Character.ENCLOSING_MARK,
            Character.PRIVATE_USE -> true
            else -> false
        }
