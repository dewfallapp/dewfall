package io.github.dewfallapp.core.model

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/**
 * When cleanup deletes a watched video's download, the choices of Settings' "Delete watched
 * videos", in the order the card shows them. See openspec/specs/cleanup/spec.md and ADR 0005. The
 * user picked it, so it is user data under ADR 0007: never log it.
 */
enum class WatchedCleanup {
    /** The overnight work, at least 3 hours after the mark at night, or 24 hours by day. */
    NEXT_NIGHT,

    /** As soon as the player doesn't hold the video, whether or not the overnight work runs. */
    RIGHT_AWAY,

    /** The overnight work, at least 7 days after the mark. */
    AFTER_A_WEEK,

    /** Never because the video is watched. */
    NEVER;

    companion object {
        /** The choice until the user makes one, as the design brief says. */
        val DEFAULT = NEXT_NIGHT
    }
}

/**
 * Both cleanup settings: when a watched video's download goes, [watched], and whether the overnight
 * work clears unwatched videos after two weeks, [clearUnwatched]. User data under ADR 0007.
 */
data class CleanupSettings(val watched: WatchedCleanup, val clearUnwatched: Boolean) {
    companion object {
        /** The settings until the user changes them: "The next night", and the switch off. */
        val DEFAULT = CleanupSettings(WatchedCleanup.DEFAULT, clearUnwatched = false)
    }
}

/** How long after the mark a night run deletes under "The next night". */
val NIGHT_RUN_WAIT: Duration = 3.hours

/** How long after the mark a run at any other hour deletes under "The next night". */
val DAY_RUN_WAIT: Duration = 24.hours

/** How long after the mark "After a week" deletes. */
val WEEK_WAIT: Duration = 7.days

/** How long an unwatched download stays unopened before the two-week switch clears it. */
val UNWATCHED_WAIT: Duration = 14.days

/** The hour from which a run counts as a night run. */
private const val NIGHT_STARTS = 18

/** The hour from which a run counts as a day run again. */
private const val NIGHT_ENDS = 6

/** Which cleanup runs, and the time it counts back from. */
sealed interface CleanupRun {
    /**
     * A run of the overnight work, which counts back from [reference], the night's reference time,
     * and is a night run when [night].
     */
    data class Overnight(val reference: Instant, val night: Boolean) : CleanupRun

    /** The "Right away" watcher, which counts from [now]. */
    data class RightAway(val now: Instant) : CleanupRun
}

/**
 * The two times that cleanup's query takes: a watched download is deleted when its video was marked
 * at or before [watchedBefore], and an unwatched one when it finished and was last played or marked
 * at or before [unwatchedBefore]. A null time turns its side off.
 */
data class CleanupCutoffs(val watchedBefore: Instant?, val unwatchedBefore: Instant?) {
    /** Whether neither side can delete anything, so the query needn't run. */
    val none: Boolean
        get() = watchedBefore == null && unwatchedBefore == null
}

/** The cutoffs of [run] under [settings], as the cleanup spec's rules give them. */
fun cleanupCutoffs(settings: CleanupSettings, run: CleanupRun): CleanupCutoffs =
    when (run) {
        is CleanupRun.RightAway -> {
            CleanupCutoffs(
                watchedBefore = run.now.takeIf { settings.watched == WatchedCleanup.RIGHT_AWAY },
                unwatchedBefore = null,
            )
        }
        is CleanupRun.Overnight -> {
            val wait =
                when (settings.watched) {
                    WatchedCleanup.NEXT_NIGHT -> if (run.night) NIGHT_RUN_WAIT else DAY_RUN_WAIT
                    WatchedCleanup.RIGHT_AWAY -> Duration.ZERO
                    WatchedCleanup.AFTER_A_WEEK -> WEEK_WAIT
                    WatchedCleanup.NEVER -> null
                }
            CleanupCutoffs(
                watchedBefore = wait?.let { run.reference - it },
                unwatchedBefore =
                    (run.reference - UNWATCHED_WAIT).takeIf { settings.clearUnwatched },
            )
        }
    }

/** Whether a run that starts at the local [time] is a night run: from 18:00 to before 06:00. */
fun isNightRun(time: LocalTime): Boolean = time.hour >= NIGHT_STARTS || time.hour < NIGHT_ENDS

/**
 * The night that a night run at the local [start] belongs to: the date of the evening it began on.
 * It subtracts 18 hours from the local date-time, not from the instant, so a night with a
 * daylight-saving change still gets its evening's date.
 */
fun nightKey(start: LocalDateTime): LocalDate =
    start.minusHours(NIGHT_STARTS.toLong()).toLocalDate()

/**
 * The earliest time that the night of a night run starting at [start], in the phone's time zone
 * [zone], can have begun: 18:00 on its key's date, and never after [start]. Counting from it can
 * only delete less than counting from the night's first run, so a run that can't read the first
 * run's start records this one.
 */
fun nightStart(start: Instant, zone: ZoneId): Instant {
    val evening =
        nightKey(start.localIn(zone)).atTime(NIGHT_STARTS, 0).atZone(zone).toInstant().let {
            Instant.fromEpochMilliseconds(it.toEpochMilli())
        }
    return minOf(evening, start)
}

/**
 * Where an overnight run stands: its [reference] time, whether it is a [night] run, and whether the
 * reference must be [recorded] as the night's first night run.
 */
data class NightReference(val reference: Instant, val night: Boolean, val recorded: Boolean)

/**
 * The reference of an overnight run that starts at [start], in the phone's time zone [zone], given
 * the night's first night run's start, [stored], or null when none is kept. A day run counts from
 * its own start and records nothing. A night run counts from [stored] when it is a night run of the
 * same night, not after [start]; otherwise from its own start, which it records.
 */
fun nightReference(stored: Instant?, start: Instant, zone: ZoneId): NightReference {
    val local = start.localIn(zone)
    if (!isNightRun(local.toLocalTime())) {
        return NightReference(start, night = false, recorded = false)
    }
    val keep =
        stored != null &&
            stored <= start &&
            stored.localIn(zone).let {
                isNightRun(it.toLocalTime()) && nightKey(it) == nightKey(local)
            }
    return if (keep) {
        NightReference(checkNotNull(stored), night = true, recorded = false)
    } else {
        NightReference(start, night = true, recorded = true)
    }
}

private fun Instant.localIn(zone: ZoneId): LocalDateTime =
    LocalDateTime.ofInstant(java.time.Instant.ofEpochMilli(toEpochMilliseconds()), zone)
