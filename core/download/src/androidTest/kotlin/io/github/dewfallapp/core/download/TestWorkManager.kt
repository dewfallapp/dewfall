package io.github.dewfallapp.core.download

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.Configuration
import androidx.work.ListenableWorker
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.TestDriver
import androidx.work.testing.WorkManagerTestInitHelper
import androidx.work.testing.WorkManagerTestInitHelper.ExecutorsMode
import java.util.UUID
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlin.time.Duration
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull

// The test WorkManager of the scheduling tests, from WorkManager's own test helpers: the code under
// test enqueues through its real classes, whose WorkManager.getInstance then gets this one, and
// the tests say through TestDriver when a work's delay and constraints are met.

/** How long a test waits for a work: the overnight watch's relaunch comes after about 4 s. */
internal val WORK_TIMEOUT: Duration = 20.seconds

/** WorkManager in this process: the test WorkManager once [startTestWorkManager] ran. */
internal val workManager: WorkManager
    get() = WorkManager.getInstance(testContext)

/**
 * Starts a test WorkManager in this process whose workers [make] builds from the worker's class
 * name, and returns its TestDriver. Its executors are synchronous, so TestScheduler decides on the
 * test's own thread whether a work may run, while a CoroutineWorker's `doWork` runs on its own
 * dispatcher, and a test waits for its end with [awaitWork].
 *
 * PRESERVE_EXECUTORS keeps WorkManager's main thread executor on the phone's main thread, as in the
 * app. The default mode would run its work on whichever thread calls. Below Android 12 the end of
 * an expedited work then changed the notifications of WorkManager's foreground service while the
 * main thread read them, which crashed the test process once (#411).
 */
internal fun startTestWorkManager(
    make: (Context, String, WorkerParameters) -> ListenableWorker,
): TestDriver {
    val factory =
        object : WorkerFactory() {
            override fun createWorker(
                appContext: Context,
                workerClassName: String,
                workerParameters: WorkerParameters,
            ): ListenableWorker = make(appContext, workerClassName, workerParameters)
        }
    val configuration =
        Configuration.Builder()
            .setExecutor(SynchronousExecutor())
            .setTaskExecutor(SynchronousExecutor())
            .setWorkerFactory(factory)
            .build()
    WorkManagerTestInitHelper.initializeTestWorkManager(
        testContext,
        configuration,
        ExecutorsMode.PRESERVE_EXECUTORS,
    )
    return checkNotNull(WorkManagerTestInitHelper.getTestDriver(testContext))
}

/**
 * Cancels every work of the test WorkManager, so no run outlives the test, and closes it. After a
 * run, WorkManager reads its database in a message on the main thread, and a read while the
 * database closes can crash the test process. So this first lets the main thread handle what is
 * left. A cancelled run leaves two messages: the first ends the run and posts the second, which
 * reads the database. A run that had ended leaves only that one.
 */
internal fun stopTestWorkManager() {
    workManager.cancelAllWork().result.get()
    repeat(2) { InstrumentationRegistry.getInstrumentation().runOnMainSync {} }
    WorkManagerTestInitHelper.closeWorkDatabase()
}

/** Waits until work [id] meets [until], and returns its info then. */
internal fun awaitWork(id: UUID, until: (WorkInfo) -> Boolean): WorkInfo =
    awaitFirst("work $id", workManager.getWorkInfoByIdFlow(id).filterNotNull(), until)

/** Waits until unique work [name] has one work, which meets [until], and returns its info then. */
internal fun awaitUniqueWork(name: String, until: (WorkInfo) -> Boolean = { true }): WorkInfo =
    awaitFirst("unique work $name", workManager.getWorkInfosForUniqueWorkFlow(name)) { works ->
            works.size == 1 && until(works.single())
        }
        .single()

/** The info of work [id] now, which a test reads right after a TestDriver call. */
internal fun workNow(id: UUID): WorkInfo = checkNotNull(workManager.getWorkInfoById(id).get())

/** That [actual] is from [low] to [high], both included, which a time read around a run needs. */
internal fun assertBetween(low: Long, high: Long, actual: Long) {
    assertTrue(actual in low..high, "$actual is not from $low to $high")
}

/** The first value of [flow] that meets [until], or a failure that shows the last one seen. */
private fun <T> awaitFirst(what: String, flow: Flow<T>, until: (T) -> Boolean): T = runBlocking {
    var last: T? = null
    withTimeoutOrNull(WORK_TIMEOUT) { flow.onEach { last = it }.first(until) }
        ?: fail("$what didn't get there in $WORK_TIMEOUT, last seen: $last")
}
