package io.github.dewfallapp.core.download

import io.github.dewfallapp.core.data.download.AppDownloadQueue
import io.github.dewfallapp.core.data.download.DownloadFiles
import io.github.dewfallapp.core.data.download.DownloadFolders
import io.github.dewfallapp.core.data.download.DownloadQueue
import io.github.dewfallapp.core.data.download.QueueState
import io.github.dewfallapp.core.data.download.QueuedDownload
import io.github.dewfallapp.core.logging.LogField
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.DownloadFailure
import io.github.dewfallapp.core.model.DownloadProgress
import io.github.dewfallapp.core.model.VideoId
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** How a run of the queue ended. */
enum class RunOutcome {
    /** No download waits any more. */
    DONE,

    /** A download waits for a connection or for YouTube, so the job runs again later. */
    RETRY,
}

/**
 * How a run of the app's own downloads ended, which the overnight work reads to decide on a try, as
 * the background-sync spec says.
 */
enum class AppRunOutcome {
    /** None of the app's downloads waits any more. */
    DONE,

    /**
     * A download waits for a connection or for space under the storage limit, or after a failure on
     * the phone, so the work tries again.
     */
    WAITING,

    /** A download failed because the phone has no room for it, which ends the night. */
    NO_ROOM,

    /** A download waits after YouTube blocked or broke it, which ends the night. */
    YOUTUBE,
}

/** Hears how far the running download is, at most once a second, for the notification. */
fun interface RunReport {
    suspend fun progress(progress: DownloadProgress)
}

/**
 * Hears the app's own run for its progress notification: which of how many videos runs, how far it
 * is, and the end of each of the run's turns. See the downloads spec's "A notification shows the
 * progress of the app's own downloads".
 */
interface AppRunReport : RunReport {
    /**
     * The run claimed the video at [place] of [of]: [of] counts the videos the run claimed before,
     * which have ended, and the app's downloads that wait or run now, this one included.
     */
    suspend fun next(place: Int, of: Int)

    /**
     * A turn of the run ended, however it ended, so no download of the app's runs until the next.
     */
    suspend fun paused()
}

/** What a run does after one download. */
internal enum class Step {
    /** Take the next waiting download. */
    NEXT,

    /** End the run, and run again later. */
    RETRY,

    /**
     * The download waits after YouTube blocked or broke it, before its third try: the user's run
     * treats it exactly as [RETRY], and the app's run ends the night at it, with no try.
     */
    YOUTUBE,

    /**
     * A download the app started by itself waits for space under the storage limit: end the app's
     * run with WAITING, so the overnight work tries again, as the background-sync spec says. Only
     * the app's own run may meet it, because #60's claims keep the app's downloads out of the run
     * of the user's: in that run, the user's downloads after it would wait with no run scheduled.
     */
    WAIT_FOR_SPACE,
}

/**
 * A run of the user's queue, as [DownloadRunner.run] does it. DownloadWorker takes it, so its tests
 * can run the worker without a real queue.
 */
internal interface QueueRun {
    /**
     * Runs the queue until no download waits, and says whether to run again later, as
     * [DownloadRunner.run] says.
     */
    suspend fun run(
        stoppedByUser: () -> Boolean = { false },
        begin: suspend () -> Unit = {},
        report: RunReport,
    ): RunOutcome
}

/**
 * Runs the download queue: one download at a time, in the order asked, until none waits. Both
 * schedulers run it, the user-initiated data transfer job and the WorkManager worker, and the
 * overnight work runs the app's own downloads with [runForApp], so nothing in it depends on a
 * screen. [VideoDownloader] downloads each video. The runner follows each download's row, so a
 * pause stops it within one buffer. Its log lines hold no ID, title, link or file name. See
 * docs/architecture.md#downloads-and-cleanup.
 */
@Singleton
internal class DownloadRunner
@Inject
constructor(
    private val queue: DownloadQueue,
    private val appQueue: AppDownloadQueue,
    private val downloader: VideoDownloader,
    private val files: DownloadFiles,
    private val folders: DownloadFolders,
    private val runState: DownloadRunState,
    private val stopCheck: StopCheck,
    private val record: RunRecord,
    logger: Logger,
    @DownloadDispatcher private val dispatcher: CoroutineDispatcher,
) : QueueRun {
    private val log = logger.withTag("Downloads")

    /**
     * Runs the queue until no download waits, and says whether to run again later. It waits for the
     * decision about a stop by the user first, and turns any download that an ended process left as
     * running back to waiting. Cancelling it, as a job's stop does, puts the download it ran back
     * to waiting, with its bytes, for the next run; when [stoppedByUser] says the stop was the
     * user's, such as the Task Manager's Stop, it pauses every waiting and running download
     * instead, in one write, as the maintainer chose. It runs on the injected IO dispatcher,
     * because its file checks, StorageManager's free space and the writes block, and the UIDT job's
     * service calls it from the main thread. [report] is called on that dispatcher too. [begin]
     * runs once the stop check has decided, under the run lock, before the first claim, so the stop
     * check reads only what an earlier process left, such as a backup run's marker.
     */
    override suspend fun run(
        stoppedByUser: () -> Boolean,
        begin: suspend () -> Unit,
        report: RunReport,
    ): RunOutcome =
        withContext(dispatcher) {
            val marks = RunMarks()
            // Raised until this run is done with the run lock, so the app's own run yields it.
            runState.userRunsWaiting.update { it + 1 }
            try {
                try {
                    // One run at a time in the process: Android may start the job again while a
                    // stopped run still puts its download back, and the new run's reset would take
                    // that row.
                    runState.runLock.withLock {
                        marks.locked = true
                        try {
                            runOnDispatcher(report, stoppedByUser, begin, marks)
                        } catch (e: CancellationException) {
                            pauseAfterUserStop(stoppedByUser, marks)
                            throw e
                        }
                    }
                } catch (e: CancellationException) {
                    // Stopped while it waited for the run lock. Only a stop by the user waits for
                    // it, so its pause never pauses a row that a later run claimed; any other stop
                    // leaves at once, so the phase below ends now. The run lock may be held by the
                    // app's own run, which yields it within a buffer while this run's count is
                    // raised, or by work that WorkManager kept across an update from Android 13 to
                    // 14.
                    if (!marks.locked && stoppedByUser()) {
                        withContext(NonCancellable) {
                            runState.runLock.withLock { pauseAfterUserStop(stoppedByUser, marks) }
                        }
                    }
                    throw e
                } finally {
                    // A run stopped before it began, while it waited for the run lock, the stop
                    // check or the phase, ends any SCHEDULED phase, so the next start schedules
                    // again. That may be a later start's, which a run that hasn't begun can't tell
                    // apart: at worst the next start schedules once more, which replaces a job that
                    // hasn't begun.
                    if (!marks.began) {
                        withContext(NonCancellable) {
                            runState.mutex.withLock {
                                if (runState.phase == RunPhase.SCHEDULED) {
                                    runState.phase = RunPhase.IDLE
                                }
                            }
                        }
                    }
                }
            } finally {
                runState.userRunsWaiting.update { it - 1 }
            }
        }

    /**
     * Runs the app's own downloads, which the overnight work queued, until none waits, and says how
     * they ended: none waits, one waits for the network, for space under the storage limit or after
     * a failure on the phone, one failed for want of room, or one waits after YouTube blocked it.
     * It takes the run lock only while no run of the user's waits for it, and gives it back within
     * one buffer when one comes, with its download back to waiting and its bytes kept, then waits
     * for its turn again, so the user's downloads go first. It claims only the app's rows, newest
     * first, and before each claim it deletes the app's waiting rows whose video left the inbox. It
     * writes no run record and never pauses, so no stop or end of the process pauses the app's
     * downloads. Cancelling it puts its download back to waiting. It ends the run at a download
     * that fails for want of room, since every later one would fail too, at one that waits after
     * YouTube blocked or broke it, which both end the night, and at one that waits for space under
     * the storage limit, for the network or after a failure on the phone, which asks the overnight
     * work for a try. [report] hears which video of how many runs after each claim, its progress,
     * and the end of each turn, as [AppRunReport] says. See the background-sync spec and the
     * downloads spec's "A notification shows the progress of the app's own downloads".
     */
    suspend fun runForApp(report: AppRunReport = NO_APP_REPORT): AppRunOutcome =
        withContext(dispatcher) {
            stopCheck.await()
            val places = RunPlaces()
            var outcome: AppRunOutcome? = null
            while (outcome == null) {
                runState.userRunsWaiting.first { it == 0 }
                outcome = runState.runLock.withLock { appTurn(report, places) }
            }
            outcome
        }

    /** One turn of the app's run under the run lock, or null when it yielded to the user. */
    private suspend fun appTurn(report: AppRunReport, places: RunPlaces): AppRunOutcome? {
        runState.mutex.withLock { runState.appRunActive = true }
        var outcome: AppRunOutcome? = null
        var yielded = false
        try {
            // Under the run lock no other run downloads, so a running row is left over. The reset
            // finishes in the app's scope, so a cancel must not give the run lock back before it
            // ends, or it could reset the row of the run that took the lock next.
            withContext(NonCancellable) { queue.resetDownloading() }
            deleteUnownedFolders()
            log.info("App downloads run started")
            outcome = appQueue(report, places)
            yielded = outcome == null
        } finally {
            withContext(NonCancellable) {
                runState.mutex.withLock { runState.appRunActive = false }
                report.paused()
            }
            log.info(
                "App downloads run ended",
                LogField.flag("done", outcome == AppRunOutcome.DONE),
                LogField.flag("yielded", yielded),
            )
        }
        return outcome
    }

    /**
     * Downloads the app's rows one after another, and returns DONE when none waits, WAITING when
     * one waits for the network, for space under the storage limit or after a failure on the phone,
     * NO_ROOM when one failed with NO_SPACE, YOUTUBE when one waits after YouTube blocked or broke
     * it, or null when a run of the user's came.
     */
    private suspend fun appQueue(report: AppRunReport, places: RunPlaces): AppRunOutcome? {
        val yieldWhen = runState.userRunsWaiting.filter { it > 0 }.map {}
        var outcome: AppStep = AppStep.NEXT
        while (outcome == AppStep.NEXT) {
            val userWaits = runState.userRunsWaiting.value > 0
            outcome = if (userWaits) AppStep.YIELD else appDownload(report, places, yieldWhen)
        }
        return when (outcome) {
            AppStep.NEXT,
            AppStep.DONE -> AppRunOutcome.DONE
            AppStep.WAITING -> AppRunOutcome.WAITING
            AppStep.NO_ROOM -> AppRunOutcome.NO_ROOM
            AppStep.YOUTUBE -> AppRunOutcome.YOUTUBE
            AppStep.YIELD -> null
        }
    }

    /**
     * Removes the app's rows that left the inbox, then claims the next one, tells [report] its
     * place in the run, and downloads it.
     */
    private suspend fun appDownload(
        report: AppRunReport,
        places: RunPlaces,
        yieldWhen: Flow<Unit>,
    ): AppStep {
        val removed = withContext(NonCancellable) { appQueue.removeLeftInbox() }
        if (removed > 0) {
            log.info("App downloads removed", LogField.count("removed", removed))
            deleteUnownedFolders()
        }
        // The count and the report run with the claim, under NonCancellable, so a stop between them
        // can't leave the claimed row DOWNLOADING before downloadOne, which puts it back.
        val next =
            withContext(NonCancellable) {
                appQueue.claimNextForApp()?.also {
                    val before = places.claim(it.videoId)
                    report.next(before + 1, before + appQueue.countForApp())
                }
            } ?: return AppStep.DONE
        return when (downloadOne(next, report, { false }, RunMarks(), yieldWhen)) {
            // A full phone would fail every later row too, so the night ends at it.
            Step.NEXT ->
                if (appQueue.failure(next.videoId) == DownloadFailure.NO_SPACE) {
                    AppStep.NO_ROOM
                } else {
                    AppStep.NEXT
                }
            Step.RETRY -> AppStep.WAITING
            // YouTube's tries stay spread over nights, and a block gets no more requests.
            Step.YOUTUBE -> AppStep.YOUTUBE
            // Under the storage limit, the row waits for space, and the run ends at it.
            Step.WAIT_FOR_SPACE -> AppStep.WAITING
        }
    }

    /**
     * Pauses the queue after a stop by the user that came before the run reached a download, such
     * as during its reset, while the run holds the run lock, so no other run claims a row in
     * between. During a download, downloadOne has paused it already, and a second pause could undo
     * a download that the user went on with in between.
     */
    private suspend fun pauseAfterUserStop(stoppedByUser: () -> Boolean, marks: RunMarks) {
        if (stoppedByUser() && !marks.paused) {
            withContext(NonCancellable) { queue.pauseQueued() }
            marks.paused = true
        }
    }

    private suspend fun runOnDispatcher(
        report: RunReport,
        stoppedByUser: () -> Boolean,
        begin: suspend () -> Unit,
        marks: RunMarks,
    ): RunOutcome {
        stopCheck.await()
        // After the stop check, which reads what the previous process left, and under the run
        // lock, before any claim: a backup run's marker, for one.
        begin()
        runState.mutex.withLock {
            runState.phase = RunPhase.RUNNING
            marks.began = true
        }
        var outcome: RunOutcome? = null
        try {
            // Inside the try, so the end below always deletes it, and before the reset and the
            // first claim, so from here on a Stop that ends the process pauses at the next start.
            record.begin()
            // Not cancellable, as in the app's turn: the run lock stays held until it ends.
            withContext(NonCancellable) { queue.resetDownloading() }
            deleteUnownedFolders()
            log.info("Downloads run started")
            outcome = runQueue(report, stoppedByUser, marks)
        } finally {
            // Its job asks to run again when the run didn't finish the queue, but a tap or the
            // app's return may start a run sooner: scheduling a job that isn't running only
            // replaces it, so a backoff never holds a new download for hours.
            // Even when the run was cancelled while another holds the lock, so every run ends
            // IDLE. A start that scheduled the next run in the meantime keeps it SCHEDULED.
            withContext(NonCancellable) {
                record.end()
                runState.mutex.withLock {
                    if (runState.phase == RunPhase.RUNNING) runState.phase = RunPhase.IDLE
                }
            }
            log.info("Downloads run ended", LogField.flag("done", outcome == RunOutcome.DONE))
        }
        return outcome
    }

    /**
     * Deletes every folder under the downloads root that no download names, such as one that a
     * process which ended between a remove's delete of the row and of its folder left, or a part
     * that a writer made just after its download was paused and removed. It runs while the run
     * holds the run lock, before the first claim, so no writer runs: writers run only inside a run,
     * and a row asked for meanwhile has no folder yet, because only its writer makes it. It logs
     * only counts.
     */
    private suspend fun deleteUnownedFolders() {
        val owned = folders.folders()
        var deleted = 0
        var left = 0
        for (folder in files.folders()) {
            if (folder in owned) continue
            if (files.delete(folder)) deleted++ else left++
        }
        if (deleted > 0 || left > 0) {
            log.info(
                "Unowned download folders deleted",
                LogField.count("deleted", deleted),
                LogField.count("left", left),
            )
        }
    }

    private suspend fun runQueue(
        report: RunReport,
        stoppedByUser: () -> Boolean,
        marks: RunMarks,
    ): RunOutcome {
        var step = Step.NEXT
        while (step == Step.NEXT) {
            // Not cancellable: a stop that came during the claim would leave the claimed row
            // DOWNLOADING in an idle process. So the claim always finishes, and downloadOne,
            // already cancelled, puts the row back, or pauses the queue on a stop by the user.
            // Each claim takes every ask before it into account, so it clears the mark.
            val next =
                withContext(NonCancellable) {
                    runState.mutex.withLock {
                        runState.askedDuringRun = false
                        queue.claimNext().also { if (it == null) runState.phase = RunPhase.IDLE }
                    }
                } ?: break
            step = downloadOne(next, report, stoppedByUser, marks)
            if (step == Step.RETRY || step == Step.YOUTUBE) step = retryOrClaimAgain()
        }
        return if (step == Step.RETRY) RunOutcome.RETRY else RunOutcome.DONE
    }

    /**
     * After a download that waits for the network or for YouTube: claims again when a start came
     * since the last claim, as a run that the start had scheduled would, and otherwise ends the run
     * in the same step under the lock, so a start after it finds IDLE and schedules the next run.
     * Without it, a tap during the run would wait for the job's backoff, which doubles with each
     * run that asks to run again. The next claim goes in the order asked, so the download that just
     * waited may try once more first, as it does in a run that a tap starts.
     */
    private suspend fun retryOrClaimAgain(): Step =
        withContext(NonCancellable) {
            runState.mutex.withLock {
                if (runState.askedDuringRun) {
                    Step.NEXT
                } else {
                    runState.phase = RunPhase.IDLE
                    Step.RETRY
                }
            }
        }

    /**
     * Downloads [item] while its row says it runs. When the user pauses it or removes it, the
     * download stops within one buffer and the run goes on with the next. It also stops when the
     * video's row names another folder: Room may report a remove and a new download of the same
     * video as one change, which shows a waiting row, never a missing one. It doesn't stop on any
     * other state, because the attempt's own writes set them, and stopping then would lose the
     * attempt's outcome. Once the attempt ended, so no writer can make the folder again, it deletes
     * the folder when no row names it any more, as after a remove.
     */
    private suspend fun downloadOne(
        item: QueuedDownload,
        report: RunReport,
        stoppedByUser: () -> Boolean,
        marks: RunMarks,
        yieldWhen: Flow<Unit> = emptyFlow(),
    ): Step = coroutineScope {
        val bytes = NewBytes()
        val yielded = AtomicBoolean(false)
        val work = async { downloader.attempt(item, report, bytes) }
        val watch = launch {
            merge(
                    queue.state(item.videoId).filter { it == QueueState.PAUSED || it == null },
                    folders.folderOf(item.videoId).filter { it != null && it != item.folder },
                    yieldWhen.onEach { yielded.set(true) },
                )
                .map {}
                .first()
            work.cancel()
        }
        val step =
            try {
                work.await()
            } catch (e: CancellationException) {
                if (!isActive) {
                    // The run itself was cancelled, as a job's stop does. A stop by the user
                    // pauses the queue. Any other stop leaves the download waiting for the next
                    // run, so no row stays marked as running in an idle process, which a swipe
                    // from Recents could then end and the next start would take for a stop by
                    // the user. New bytes in this attempt start its tries from 0, as they do in
                    // the downloader, so the attempt ends first: a buffer it was writing may still
                    // land. One write either way, so a process that ends right after can't leave
                    // half of it.
                    withContext(NonCancellable) {
                        work.join()
                        if (stoppedByUser()) {
                            queue.pauseQueued()
                            marks.paused = true
                        } else {
                            queue.backToWaiting(item.videoId, bytes.of(item).youtubeTries)
                        }
                    }
                    throw e
                }
                // The app's run yields to the user's: its download waits again, with its bytes,
                // once the attempt ended, so no buffer lands after.
                if (yielded.get()) {
                    withContext(NonCancellable) {
                        work.join()
                        queue.backToWaiting(item.videoId, bytes.of(item).youtubeTries)
                    }
                }
                // Otherwise the user paused or removed it.
                Step.NEXT
            } finally {
                watch.cancel()
            }
        if (!folders.isFolderOwned(item.folder)) files.delete(item.folder)
        step
    }
}

/** What the app's own run does after one of its downloads. */
private enum class AppStep {
    /** Take the next of the app's rows. */
    NEXT,

    /** No row of the app's waits. */
    DONE,

    /** End the run: a download waits for the network or for space, so the work tries again. */
    WAITING,

    /** End the night: the phone has no room. */
    NO_ROOM,

    /** End the night: a download waits after YouTube blocked or broke it. */
    YOUTUBE,

    /** Give the run lock to a run of the user's, and wait for it. */
    YIELD,
}

/** The app's own run reports nothing by default, as in the runner's tests that don't look. */
private val NO_APP_REPORT =
    object : AppRunReport {
        override suspend fun progress(progress: DownloadProgress) = Unit

        override suspend fun next(place: Int, of: Int) = Unit

        override suspend fun paused() = Unit
    }

/**
 * The videos that one run of the app's downloads claimed, in memory only, for the places that its
 * report hears. A video that went back to waiting when the run gave way keeps its place when the
 * next turn claims it first. A turn that claims another video first is the edge case of Decision 2
 * in the show-overnight-download-progress design. A video that the run claimed and that then left
 * the app's queue, paused, removed or made the user's by "Download now", counts as one of the run's
 * ended videos.
 */
private class RunPlaces {
    private val claimed = mutableSetOf<VideoId>()

    /** Records the claim of [videoId], and returns how many videos the run claimed before it. */
    fun claim(videoId: VideoId): Int {
        claimed += videoId
        return claimed.size - 1
    }
}

/** What a run did, which its cleanup reads. */
private class RunMarks {
    /** Whether the run set its phase to RUNNING, after which its own cleanup ends the phase. */
    var began = false

    /** Whether the run holds the run lock, or held it. */
    var locked = false

    /** Whether a stop by the user already paused the queue. */
    var paused = false
}
