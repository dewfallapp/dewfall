package io.github.dewfallapp.core.download

import android.content.Context
import android.os.storage.StorageManager
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.dewfallapp.core.model.AudioFormat
import io.github.dewfallapp.core.model.Decoding
import io.github.dewfallapp.core.model.VideoFormat
import io.github.dewfallapp.core.playback.Decoders
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex

/** Marks the dispatcher that the download's file and network work runs on, Dispatchers.IO. */
@Qualifier @Retention(AnnotationRetention.BINARY) internal annotation class DownloadDispatcher

/**
 * Marks the dispatcher that the download job's service starts its run and finishes the job on,
 * Dispatchers.Main.immediate, as a JobService's callbacks come on the main thread.
 */
@Qualifier @Retention(AnnotationRetention.BINARY) internal annotation class DownloadJobDispatcher

/** Says which formats the phone decodes, so a download keeps only formats the player can play. */
internal interface FormatDecoding {
    fun videoDecoding(format: VideoFormat): Decoding

    fun audioDecodes(format: AudioFormat): Boolean
}

/** The player's own check, from `:core:playback`. */
internal class PlayerFormatDecoding @Inject constructor(private val decoders: Decoders) :
    FormatDecoding {
    override fun videoDecoding(format: VideoFormat): Decoding = decoders.videoDecoding(format)

    override fun audioDecodes(format: AudioFormat): Boolean = decoders.audioDecodes(format)
}

/** The storage's room for a download. */
internal interface FreeSpace {
    /**
     * Makes room for [bytes] on the storage that holds [folder], clearing the cache that Android
     * may clear for the app if it must, and says whether the room is there.
     */
    fun makeRoom(folder: File, bytes: Long): Boolean

    /** The bytes free on the storage that holds [folder] now, clearing nothing. */
    fun usableBytes(folder: File): Long
}

/**
 * StorageManager's `getAllocatableBytes`, which counts the cache that Android can clear for the
 * app, then `allocateBytes`, which clears it, as Android's guide to querying free space advises. If
 * the storage can't be found, the folder's usable space.
 */
internal class StorageFreeSpace @Inject constructor(@ApplicationContext context: Context) :
    FreeSpace {
    private val storage = context.getSystemService(StorageManager::class.java)

    override fun makeRoom(folder: File, bytes: Long): Boolean {
        folder.mkdirs()
        return try {
            val uuid = storage.getUuidForPath(folder)
            if (storage.getAllocatableBytes(uuid) < bytes) {
                false
            } else {
                storage.allocateBytes(uuid, bytes)
                true
            }
        } catch (_: IOException) {
            folder.usableSpace >= bytes
        }
    }

    override fun usableBytes(folder: File): Long = folder.usableSpace
}

/** The screen's density, which picks the size of a saved thumbnail or channel picture. */
internal fun interface ScreenDensity {
    /** Pixels per dp. */
    fun density(): Float
}

/** The density of the phone's screen, from its display metrics. */
internal class DisplayScreenDensity @Inject constructor(@ApplicationContext context: Context) :
    ScreenDensity {
    private val resources = context.resources

    override fun density(): Float = resources.displayMetrics.density
}

/** Where the queue's run stands in this process. */
internal enum class RunPhase {
    /** No run is scheduled or running, so a start schedules one. */
    IDLE,

    /** A run is scheduled and hasn't started, so a start does nothing. */
    SCHEDULED,

    /** A run takes downloads from the queue. */
    RUNNING,
}

/**
 * The run's phase, which the scheduler and the runner change only while they hold [mutex]. The
 * runner decides under the same lock to end, when no download waits or its download waits for the
 * network or for YouTube, and sets IDLE in that step, so a download asked for in that moment is
 * never left behind. A start schedules a job only when no run is active or one is ending, or to
 * hand a backup run back to the user-initiated job, as [backupRun] says. When a run is ending,
 * Android stops its job, and the new job's run waits for [runLock].
 */
@Singleton
internal class DownloadRunState @Inject constructor() {
    val mutex = Mutex()

    /** Held for a whole run, its cleanup included, so a second run waits for the first to end. */
    val runLock = Mutex()
    var phase = RunPhase.IDLE

    /**
     * How many of the user's runs wait for [runLock] or hold it, which [DownloadRunner.run] raises
     * before it asks for the lock and lowers once it is done with it. The app's own run, which
     * doesn't touch [phase], yields the lock whenever it is above 0, so the user's downloads go
     * first. See the background-sync spec's "The user's downloads go first".
     */
    val userRunsWaiting = MutableStateFlow(0)

    /**
     * Whether the app's own run holds [runLock] and may have a row DOWNLOADING, from before its
     * first claim until after its last write, set and read under [mutex]. While it is true, the
     * scheduler's reset outside the run lock leaves the app's rows alone.
     */
    var appRunActive = false

    /**
     * Whether a start came while the phase was RUNNING, after the run's last claim, so the run
     * claims again instead of ending with a download that waits. The scheduler sets it and the
     * runner clears it at each claim, both under [mutex]. A mark that a cancelled run leaves is
     * harmless, because the next run's first claim clears it.
     */
    var askedDuringRun = false

    /**
     * Whether a backup job's run, which Android shows in no Task Manager, is registered, so the
     * scheduler hands the download back to the user-initiated job when the app shows or the user
     * taps a download control. DownloadJobService sets it and clears it, and so does a successful
     * hand-back. See ADR 0010's note of November 28, 2026.
     */
    @Volatile var backupRun = false

    /**
     * Whether a run of the download job service is registered, from its start until after its
     * `finished` has armed or cancelled the check alarm, which is later than the phase's end.
     * JobRuns sets it on the main thread, and DownloadCheckReceiver reads it, so a check that goes
     * off in between doesn't replace the run's own check. See ADR 0010's note on #299.
     */
    @Volatile var jobRunRegistered = false

    /** Held for every change of the check alarm, with the two fields below. */
    val checkLock = Any()

    /**
     * Moves with every arm and cancel of the check alarm in this process, and each arm puts it in
     * the alarm's extras, so a change never undoes a newer one. Every compare and change happens
     * under [checkLock]; a run reads it without the lock as it starts. It starts from the clock, so
     * another process's generations don't meet this one's. See ADR 0010's note on #299.
     */
    @Volatile var checkGeneration = System.nanoTime()

    /** Whether this process has armed or cancelled the check alarm, under [checkLock]. */
    var checkArmedHere = false
}
