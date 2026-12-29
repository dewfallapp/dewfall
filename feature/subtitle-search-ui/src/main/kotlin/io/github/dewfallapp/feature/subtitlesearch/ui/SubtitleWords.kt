package io.github.dewfallapp.feature.subtitlesearch.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import io.github.dewfallapp.core.model.TimeAgo
import io.github.dewfallapp.feature.subtitlesearch.logic.ClockTime
import io.github.dewfallapp.feature.subtitlesearch.logic.highlights

// The words and highlights that Search subtitles and the saved subtitles screen share.

/** "Watched today", "Watched yesterday", "Watched 4 days ago" and so on, by the calendar. */
@Composable
internal fun watchedText(ago: TimeAgo): String =
    when (ago) {
        // A watched time counts as approximate, so it never comes in minutes or hours.
        is TimeAgo.Minutes,
        is TimeAgo.Hours,
        TimeAgo.Today -> stringResource(R.string.subtitle_search_watched_today)
        TimeAgo.Yesterday -> stringResource(R.string.subtitle_search_watched_yesterday)
        is TimeAgo.Days -> plural(R.plurals.subtitle_search_watched_days, ago.count)
        is TimeAgo.Weeks -> plural(R.plurals.subtitle_search_watched_weeks, ago.count)
        is TimeAgo.Months -> plural(R.plurals.subtitle_search_watched_months, ago.count)
        is TimeAgo.Years -> plural(R.plurals.subtitle_search_watched_years, ago.count)
    }

@Composable
private fun plural(id: Int, count: Long): String = pluralStringResource(id, count.toInt(), count)

/**
 * [text] with the places in [matches] highlighted in `secondaryContainer`, `onSecondaryContainer`
 * and semibold, as in the SubResults and SubOffline frames.
 */
@Composable
internal fun highlighted(text: String, matches: List<IntRange>): AnnotatedString {
    val style =
        SpanStyle(
            background = MaterialTheme.colorScheme.secondaryContainer,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            fontWeight = FontWeight.SemiBold,
        )
    return remember(text, matches, style) {
        buildAnnotatedString {
            append(text)
            for (range in highlights(text, matches)) {
                addStyle(style, range.first, range.last + 1)
            }
        }
    }
}

/** A moment's start in words, such as "3 minutes 12 seconds", each part left out when zero. */
@Composable
internal fun spokenTime(time: ClockTime): String {
    val parts = buildList {
        if (time.hours > 0) {
            add(
                pluralStringResource(
                    R.plurals.subtitle_search_spoken_hours,
                    time.hours.toInt(),
                    time.hours,
                ),
            )
        }
        if (time.minutes > 0) {
            add(
                pluralStringResource(
                    R.plurals.subtitle_search_spoken_minutes,
                    time.minutes,
                    time.minutes,
                ),
            )
        }
        if (time.seconds > 0 || isEmpty()) {
            add(
                pluralStringResource(
                    R.plurals.subtitle_search_spoken_seconds,
                    time.seconds,
                    time.seconds,
                ),
            )
        }
    }
    return when (parts.size) {
        1 -> parts[0]
        2 -> stringResource(R.string.subtitle_search_spoken_two, parts[0], parts[1])
        else -> stringResource(R.string.subtitle_search_spoken_three, parts[0], parts[1], parts[2])
    }
}

/** "Orbit Hour, watched 4 days ago" and so on, with [channelName] first, by the calendar. */
@Composable
internal fun channelWatchedText(channelName: String, ago: TimeAgo): String =
    when (ago) {
        // A watched time counts as approximate, so it never comes in minutes or hours.
        is TimeAgo.Minutes,
        is TimeAgo.Hours,
        TimeAgo.Today -> stringResource(R.string.subtitle_text_watched_today, channelName)
        TimeAgo.Yesterday -> stringResource(R.string.subtitle_text_watched_yesterday, channelName)
        is TimeAgo.Days -> {
            channelPlural(R.plurals.subtitle_text_watched_days, channelName, ago.count)
        }
        is TimeAgo.Weeks -> {
            channelPlural(R.plurals.subtitle_text_watched_weeks, channelName, ago.count)
        }
        is TimeAgo.Months -> {
            channelPlural(R.plurals.subtitle_text_watched_months, channelName, ago.count)
        }
        is TimeAgo.Years -> {
            channelPlural(R.plurals.subtitle_text_watched_years, channelName, ago.count)
        }
    }

@Composable
private fun channelPlural(id: Int, channelName: String, count: Long): String =
    pluralStringResource(id, count.toInt(), channelName, count)
