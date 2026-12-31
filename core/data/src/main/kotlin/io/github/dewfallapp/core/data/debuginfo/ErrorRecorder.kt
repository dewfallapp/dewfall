package io.github.dewfallapp.core.data.debuginfo

import io.github.dewfallapp.core.logging.LogLevel
import io.github.dewfallapp.core.logging.LogWriter
import io.github.dewfallapp.core.logging.Logger
import io.github.dewfallapp.core.logging.shortenLogText
import io.github.dewfallapp.core.model.RecordedError
import java.io.File
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The file of the last warnings and errors. */
private const val ERRORS_FILE = "last-errors"

/** The file of the last crash, apart from the errors, so none of them can replace it. */
private const val CRASH_FILE = "last-crash"

/** The most characters kept of one text. */
private const val MAX_CHARS = 8_000

/** How long a kept error or crash shows. */
private val MaxAge = 7.days

/**
 * Keeps the last crash and the last few warnings and errors that differ, for "Copy debug info" on
 * the Settings screen. It is a [LogWriter], so it gets the text that a Logger built from constant
 * text, typed fields and an error's class names and frames, with no user data in it. See ADR 0007
 * and the debug-info spec in openspec/.
 *
 * [write] keeps a line in memory and returns. A coroutine in [scope], which this class starts when
 * it is made, does all of the disk work on [dispatcher]: first it reads what an earlier process
 * left and deletes what no longer counts, then it saves the list after each change, only the newest
 * one when several come at once. A process that ends in between loses that change. [folder] and
 * [lastUpdate] are functions, because both can touch the disk or another process.
 *
 * It never logs, because its own line would come back to it. A file that can't be read counts as
 * empty, and one that can't be written changes nothing else.
 */
class ErrorRecorder(
    private val folder: () -> File,
    private val lastUpdate: () -> Instant,
    private val clock: Clock,
    private val dispatcher: CoroutineDispatcher,
    scope: CoroutineScope,
) : LogWriter {
    /** Guards [kept] and [early], for a moment only, so logging never waits for the disk. */
    private val memory = Any()

    /** The kept lines, the oldest first. */
    private var kept: List<KeptLine> = emptyList()

    /**
     * Every line logged before [load] put an earlier process's lines in [kept], the oldest first,
     * or null after that. They wait whole, because what makes room for a line depends on the lines
     * before it.
     */
    private var early: MutableList<KeptLine>? = mutableListOf()

    /** Guards the files and [loaded]. Only code on [dispatcher] takes it, never a crash. */
    private val disk = Any()

    /** Whether the lines of an earlier process are in [kept]. */
    private var loaded = false

    /** Whether this process is crashing, so [load] leaves the crash file alone. */
    @Volatile private var crashing = false

    private val changes = Channel<Unit>(Channel.CONFLATED)

    // After every property, because the coroutine can run before the constructor returns.
    init {
        scope.launch(dispatcher) {
            load()
            for (change in changes) {
                synchronized(disk) { save() }
            }
        }
    }

    override fun write(level: LogLevel, tag: String, text: String) {
        if (level < LogLevel.WARN) return
        val line = KeptLine(now(), level, tag, shortenLogText(text, MAX_CHARS))
        synchronized(memory) { early?.add(line) ?: run { kept = kept.plusLine(line) } }
        changes.trySend(Unit)
    }

    /**
     * Writes [error] to the crash file at once, on the thread that crashed, through a Logger of its
     * own, so it gets the same text as every log line. It takes no lock and starts nothing, because
     * the process is about to end. It throws when the file can't be written.
     */
    fun recordCrash(error: Throwable) {
        crashing = true
        val file = LogWriter { level, tag, text ->
            val line = KeptLine(now(), level, tag, shortenLogText(text, MAX_CHARS))
            writeLines(File(folder(), CRASH_FILE), listOf(line))
        }
        Logger(file, LogLevel.ERROR).error("App crashed", error = error)
    }

    /** What still counts, with its age now. */
    internal suspend fun read(): Recorded =
        withContext(dispatcher) {
            load()
            val now = clock.now()
            val updated = lastUpdate()
            val crash = readLines(File(folder(), CRASH_FILE)).orEmpty()
            val errors = synchronized(memory) { kept }
            Recorded(
                crash = crash.counting(now, updated).lastOrNull()?.toRecorded(now),
                errors = errors.counting(now, updated).asReversed().map { it.toRecorded(now) },
            )
        }

    /**
     * Once in a process, puts the lines that an earlier process left before the ones logged since,
     * and deletes what no longer counts from both files, and what an unfinished write left.
     */
    private fun load() {
        synchronized(disk) {
            if (loaded) return
            loaded = true
            val now = clock.now()
            val updated = lastUpdate()
            val stored = readLines(File(folder(), ERRORS_FILE))
            val before = stored.orEmpty().counting(now, updated)
            synchronized(memory) {
                val lines = before + early.orEmpty()
                kept = lines.fold(emptyList()) { all, line -> all.plusLine(line) }
                early = null
            }
            if (before != stored) save()
            File(folder(), ERRORS_FILE).unfinished().delete()
            val crash = File(folder(), CRASH_FILE)
            val old = crash.exists() && readLines(crash).orEmpty().counting(now, updated).isEmpty()
            // Read last, because a crash sets it before it writes. One that starts between this
            // line and the deletes can still lose its record. A lock would close that moment, but
            // a crash must never wait for one.
            if (!crashing) {
                crash.unfinished().delete()
                if (old) crash.delete()
            }
        }
    }

    /** Writes the kept lines, or deletes the file when there are none. The caller holds [disk]. */
    // Whatever goes wrong with the file, the app goes on without it, and there is nobody to tell:
    // the recorder can't log.
    @Suppress("TooGenericExceptionCaught", "SwallowedException")
    private fun save() {
        val lines = synchronized(memory) { kept }
        try {
            val file = File(folder(), ERRORS_FILE)
            if (lines.isEmpty()) file.delete() else writeLines(file, lines)
        } catch (e: Exception) {
            // The next change tries again.
        }
    }

    // Milliseconds, as the file holds them, so a line reads back as it was.
    private fun now(): Instant = Instant.fromEpochMilliseconds(clock.now().toEpochMilliseconds())
}

/** What [ErrorRecorder] keeps, the newest error first. */
internal class Recorded(val crash: RecordedError?, val errors: List<RecordedError>)

/** The lines that still show: at most a week old, not from the future, and since [updated]. */
private fun List<KeptLine>.counting(now: Instant, updated: Instant): List<KeptLine> = filter {
    now - it.time in Duration.ZERO..MaxAge && it.time > updated
}

private fun KeptLine.toRecorded(now: Instant) =
    RecordedError(age = now - time, tag = tag, text = text)
