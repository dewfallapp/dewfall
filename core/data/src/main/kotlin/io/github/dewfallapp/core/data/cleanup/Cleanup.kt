package io.github.dewfallapp.core.data.cleanup

import io.github.dewfallapp.core.model.CleanupRun
import kotlin.time.Instant

/**
 * Deletes the finished downloads that the cleanup settings say are due, as the cleanup spec says:
 * the overnight work's run, and the "Right away" run that RightAwayCleanup starts. Each deletes the
 * rows in one transaction, then their folders, and returns how many it deleted. A database failure
 * propagates, and nothing is deleted then. Only one runs at a time.
 */
interface Cleanup {
    /**
     * The overnight run that started at [runStart]: the time its cutoffs count from, and whether it
     * is a night run. A night run counts from the start of the night's first night run, which this
     * records when it is the first. Returns null when that record can't be read or written, so the
     * run deletes nothing. It throws only a cancel.
     */
    suspend fun startNight(runStart: Instant): CleanupRun.Overnight?

    /** Deletes what is due for the overnight run [night], and nothing for null. */
    suspend fun runOvernight(night: CleanupRun.Overnight?): Int

    /** Deletes what "Right away" makes due now, and nothing under any other choice. */
    suspend fun runRightAway(): Int
}
