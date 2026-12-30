package io.github.dewfallapp.core.download

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.concurrent.futures.CallbackToFutureAdapter
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.ForegroundInfo
import androidx.work.ForegroundUpdater
import com.google.common.util.concurrent.ListenableFuture
import io.github.dewfallapp.core.data.cleanup.Cleanup
import io.github.dewfallapp.core.data.subscriptions.CheckOutcome
import io.github.dewfallapp.core.data.subscriptions.UploadsChecker
import io.github.dewfallapp.core.logging.LogLevel
import io.github.dewfallapp.core.logging.LogWriter
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.model.CleanupRun
import io.github.dewfallapp.core.model.UploadsCheck
import java.util.Collections
import java.util.UUID
import kotlin.time.Duration
import kotlin.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.MutableStateFlow

// The fakes of the download engine's emulator tests. src/test has its own, which this source set
// can't share, so these are kept small: each records what the worker under test asked of it.

/** The test APK's own context. */
internal val testContext: Context
    get() = InstrumentationRegistry.getInstrumentation().targetContext

/**
 * A logger whose lines the test reads: the message, its fields, and an error's stack. Workers log
 * from other threads, so the list is synced.
 */
internal class Lines {
    val lines: MutableList<String> = Collections.synchronizedList(mutableListOf())
    val logger = Logger(LogWriter { _, _, text -> lines += text }, LogLevel.DEBUG)

    /** Each line's first line: its message and fields, without an error's stack. */
    fun heads(): List<String> = synchronized(lines) { lines.map { it.lineSequence().first() } }
}

/** DownloadNotifications whose notification opens nothing of the app's. */
internal fun testNotifications(context: Context = testContext) =
    DownloadNotifications(context) { ctx ->
        PendingIntent.getActivity(ctx, 0, Intent(), PendingIntent.FLAG_IMMUTABLE)
    }

/**
 * A watch of the worker's job that records the work ID it watches, and whether its watch was
 * cancelled, which is how DownloadWorker ends it.
 */
internal class RecordingWatch : WorkJobWatch {
    val started = CompletableDeferred<UUID>()
    val cancelled = CompletableDeferred<Unit>()

    override suspend fun watch(workId: UUID) {
        started.complete(workId)
        try {
            awaitCancellation()
        } catch (e: CancellationException) {
            cancelled.complete(Unit)
            throw e
        }
    }
}

/** A run of the queue that does what [body] does with the run's report and stop check. */
internal class FakeQueueRun(
    private val body: suspend (report: RunReport, stoppedByUser: () -> Boolean) -> RunOutcome,
) : QueueRun {
    var runs = 0

    override suspend fun run(
        stoppedByUser: () -> Boolean,
        begin: suspend () -> Unit,
        report: RunReport,
    ): RunOutcome {
        runs++
        begin()
        return body(report, stoppedByUser)
    }
}

/**
 * WorkManager's foreground updater as the test sets it: it records each ForegroundInfo, and fails
 * every call with [refusal] when given, as Android's refusal of a foreground service does.
 */
internal class RecordingForeground(private val refusal: Throwable? = null) : ForegroundUpdater {
    val infos: MutableList<ForegroundInfo> = Collections.synchronizedList(mutableListOf())

    override fun setForegroundAsync(
        context: Context,
        id: UUID,
        foregroundInfo: ForegroundInfo,
    ): ListenableFuture<Void> {
        infos += foregroundInfo
        return CallbackToFutureAdapter.getFuture { completer ->
            if (refusal == null) completer.set(null) else completer.setException(refusal)
            "RecordingForeground"
        }
    }
}

/** A check that answers [runInBackground] with [answer], and never starts for the user. */
internal class AnsweringChecker(
    private val events: MutableList<String>,
    private val answer: suspend () -> CheckOutcome = { CheckOutcome.FINISHED },
) : UploadsChecker {
    override val state = MutableStateFlow(UploadsCheck())

    override fun start() = error("Not used by the overnight work")

    override suspend fun runInBackground(): CheckOutcome {
        events += "check"
        return answer()
    }
}

/** Cleanup that records its calls in [events] and deletes nothing. */
internal class RecordingCleanup(private val events: MutableList<String>) : Cleanup {
    override suspend fun startNight(runStart: Instant): CleanupRun.Overnight {
        events += "night"
        return CleanupRun.Overnight(runStart, night = true)
    }

    override suspend fun runOvernight(night: CleanupRun.Overnight?): Int {
        events += "cleanup"
        return 0
    }

    override suspend fun runRightAway() = error("Not used by the overnight work")
}

/**
 * The app's downloads, which record their calls in [events], and whose run does what [run] does. It
 * records a cancel of the run as "run cancelled".
 */
internal class RecordingAppDownloads(
    private val events: MutableList<String>,
    private val run: suspend () -> AppRunOutcome = { AppRunOutcome.DONE },
) : AppDownloads {
    override suspend fun queue(): Int {
        events += "queue"
        return 0
    }

    override suspend fun run(): AppRunOutcome {
        events += "run"
        try {
            return run.invoke()
        } catch (e: CancellationException) {
            events += "run cancelled"
            throw e
        }
    }

    override suspend fun deleteOldSubtitles(runStart: Instant): Int {
        events += "delete old"
        return 0
    }

    override fun subtitleFailures() = 0

    override suspend fun retrySubtitles(failuresAtStart: Int) = Unit
}

/** A check time in memory, which says no check ended in this period until one is marked. */
internal class MemoryCheckEnded : CheckEnded {
    @Volatile var marks = 0

    override suspend fun isRecent() = marks > 0

    override suspend fun mark() {
        marks++
    }
}

/** The tries in a row in memory, which counts its writes. */
internal class MemoryTries(@Volatile var count: Int = 0) : OvernightTries {
    @Volatile var writes = 0

    override suspend fun read(): Int = count

    override suspend fun write(count: Int): Boolean {
        writes++
        this.count = count
        return true
    }
}

/** A try's schedule that records each wait and sets it. */
internal class RecordingSchedule : TrySchedule {
    val waits: MutableList<Duration> = Collections.synchronizedList(mutableListOf())

    override suspend fun set(wait: Duration): Boolean {
        waits += wait
        return true
    }
}

/**
 * JobScheduler's jobs as the overnight watch asks for them: it records each work ID asked about,
 * completes [asked] at the first, and answers [hasJob].
 */
internal class RecordingWorkJobs(private val hasJob: Boolean) : WorkJobs {
    val ids: MutableList<UUID> = Collections.synchronizedList(mutableListOf())
    val asked = CompletableDeferred<Unit>()

    override fun hasJob(workId: UUID): Boolean {
        ids += workId
        asked.complete(Unit)
        return hasJob
    }
}
