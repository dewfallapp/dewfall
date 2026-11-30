# Design

## Context

The check for new videos already exists (#52). UploadsChecker in `:core:data` runs it in the `@ApplicationScope` scope, one channel after another, one check at a time, and exposes its state as a StateFlow that the inbox reads. Its `start()` returns at once, so a caller can't wait for the check or learn how it ended, and the check ignores whoever started it. docs/architecture.md#the-check-for-new-videos describes it.

WorkManager 2.12.0 is already in `:core:download`, for the tapped download's worker on Android 10 to 13. DewfallApplication gives WorkManager its configuration: DownloadWorkerFactory and a JobScheduler job ID range of 1,000 to 100,000, which leaves out the download jobs' own IDs, 54 to 57 (ADR 0010). ADR 0010 also says that Phase 7's overnight job "will be a WorkManager worker with charging and unmetered constraints, running the same runner".

AGENTS.md: background jobs that the app starts by itself run only on unmetered networks while charging, and sync logic must not depend on any screen. The roadmap's decision 7 adds automatic retries, which #61 builds.

## Goals / Non-Goals

**Goals:**

- One periodic WorkManager work, the overnight work, that runs the existing check with the charging and unmetered constraints, and that #60 can extend to download the new videos after the check.
- The check stops when WorkManager stops the work, so no request goes out after the constraints end.
- The background check and the user's check share one run, and the inbox's banner stays the answer to the user's tap.

**Non-Goals:**

- Downloading the new videos (#60), retries with growing waits (#61), a notification (#62), the fallback on app open (#67), WorkManager's test helpers (#69).
- WorkManager's swipe race and the relaunch that #283's note asks of Phase 7's worker. See "The jobless race waits for #288" below.
- A setting for how often the app checks.

## Decisions

### One periodic unique work, every 12 hours

`enqueueUniquePeriodicWork("overnight", KEEP, request)`, where the request is a PeriodicWorkRequest for OvernightWorker with a 12-hour interval, no flex, an initial delay of 1 hour, and Constraints with `NetworkType.UNMETERED` and `setRequiresCharging(true)`.

- **12 hours** lets a phone that charges at night check every night even when a daytime charge on Wi-Fi ran one: WorkManager counts the next period from the end of the last run (WorkerWrapper.resetPeriodic sets the last enqueue time to now, and WorkSpec.calculateNextRunTime adds the interval, work-runtime 2.12.0 sources). A 24-hour interval can drift into the day and skip a night. A shorter one sends more requests to YouTube for little gain, since channels upload about daily at most.
- **No flex.** With flex equal to the interval, the work may run as soon as its period starts and the constraints hold, which is what "whenever the conditions are met" in the roadmap asks.
- **UNMETERED, not a Wi-Fi check.** The rule is about cost, and Android marks metered Wi-Fi, such as a phone's hotspot, as metered. Ethernet counts as unmetered too.
- **No battery-not-low or device-idle constraint.** Charging covers the battery, and device idle would delay the check on phones that are used while they charge.
- **Initial delay of 1 hour.** The first run of a periodic work is otherwise immediate (WorkSpec.calculateNextRunTime: "The first run of a periodic work request is immediate"), so a phone that charges on Wi-Fi when the app first starts would check at once, and the inbox spec says opening the app sends no request. An hour still lets a phone that gets the app in the evening check that night.
- **KEEP**, called from DewfallApplication.onCreate on every start of the process, keeps the existing schedule, so opening the app never moves it, and schedules the work once after an install, an update to this version, or a cleared app data. A later change of the request, such as #60's, must use UPDATE once, which keeps the period's timing. WorkManager keeps the work across reboots and updates in its own database.
- **Not chosen:** one-time work that schedules the next one, which adds code for what periodic work does; AlarmManager at a set hour, which needs exact alarms and still must wait for charging and Wi-Fi; scheduling only while the user subscribes to a channel, which adds a listener for a check that sends nothing without channels.

### The worker lives in `:core:download`

OvernightWorker sits next to DownloadWorker, and DownloadWorkerFactory makes both, so WorkManager's configuration doesn't change. #60 will run the download runner, which is internal to `:core:download`, in the same worker after the check, as ADR 0010 planned. A new `:core:sync` module would need the runner made public, or a second worker and a chain, and a delegating factory in `:app`.

### The check learns who asked for it

UploadsChecker gains `suspend fun runInBackground(): CheckOutcome`, for the overnight worker:

- When no check runs, it starts one, as `start()` does, and waits for it. When one runs, it waits for that one and starts none.
- It returns how the check ended: FINISHED, CANT_REACH_YOUTUBE, YOUTUBE_NOT_LOADING, PHONE_FAILED, or STOPPED when it was cancelled. CheckOutcome is a public enum in `:core:data`, for the worker and for #61's retries.
- When its caller is cancelled, as WorkManager cancels a worker whose constraints end, it cancels a check it started, unless the user asked for that check too. The check's coroutine stops at its next suspension, so no request goes out after the one in flight. A save in flight finishes, as every repository write does in the app-wide scope. Cancelling a check that the user's tap started, or joined, never happens.
- `start()` marks the running check as asked for by the user, or starts one. A lock guards the claim, the mark and the cancel, so a tap and a cancel can't cross: a tap that comes after the cancel starts a new check. The lock is the JVM's `synchronized`, which a thread can take again: `job.cancel()` under it can run the completion handler at once on the same thread, which takes it too. A kotlinx Mutex would deadlock there. The completion handler does only the state's write and the outcome under the lock.
- The state's failure is set at the end only when the user asked for the check, so the inbox's banner shows only then. Its `running` shows any check.

### A check of the app's goes on where it stopped

A plain job gets about 10 minutes: JobInfo's PRIORITY_DEFAULT says such jobs "have a general execution time of 10 minutes". When JobScheduler stops the job, WorkManager sets the work back to ENQUEUED with its old enqueue time (WorkerWrapper.resetWorkerStatus), and the work counts as backed off, so its next run time is already past and it runs again at once. Only a finished run starts a new period (resetPeriodic). Without more, a list of channels that needs more than 10 minutes, such as a whole Takeout import, would start again from the first channel all night, and never reach the last ones.

So a check that the background run started reads where the last one stopped, and goes on from there:

- CheckProgress, in `:core:data`, keeps the ID and the name of the last channel whose answer the check kept, as a saved upload or an error about that channel, in the file `uploads-check-progress` in noBackupFilesDir, which backups and transfers leave out like every file. FileCheckProgress reads and writes it on an injected IO dispatcher. A read or write that fails counts as no progress, and is logged once with constant text.
- A run that the background started takes the snapshot by name, as today, finds the saved channel in it by its ID and starts with the next one. When the user unsubscribed from the saved channel, the run starts with the first channel that sorts after its name and ID in the database's order, `COLLATE NOCASE`, which folds only ASCII case and then compares UTF-8 bytes. When the saved channel is, or would be, the last one, it starts with the first. It saves each answered channel as it goes, and ends at the last channel.
- When `start()` marks that run as the user's, it then also asks for the channels before the one it started with, so a check the user asked for covers every channel. It saves no progress in that part. The inbox's button is greyed out while any check runs, so it never does that today, but the checker keeps the rule for any later caller.
- A run that reaches its end clears the progress, so the next check starts with the first channel. A run that stops early, by a cancel or a failure, keeps it.
- A run that the user started always starts with the first channel, and neither reads nor saves the progress. When it reaches its end, it clears the progress, since it asked for every channel.

So every channel is asked for about once per check, however many 10-minute runs it takes. The hand checks measure a channel's time from a tapped check's log lines, which says how many channels one run covers.

Not chosen: reading the previous run's stop reason and counting a timeout as the end of the period, which would leave the late channels unchecked for ever; a foreground service, which Android 12 and later refuse to a worker that starts in the background; a column in the database, which a file avoids, since the progress needs no query.

### The worker returns success

OvernightWorker logs "Background check started", calls `runInBackground()`, logs the outcome as a LogField.state, and returns Result.success() for every outcome, so a failed check waits a full period (`resetPeriodic`). #61 changes that mapping. A cancel rethrows CancellationException, and WorkManager then sets the work back to ENQUEUED with its old enqueue time (WorkerWrapper.resetWorkerStatus), so it runs again as soon as the constraints hold. Any other exception is caught, logged and counted as success, so a throw can't fail the periodic work.

### A plain job, with no notification

The worker never calls setForeground. Android 12 and later refuse a foreground service to a worker that starts in the background, and the check is short. #62 decides the notification.

### The jobless race waits for #288

#283's note in ADR 0010 says Phase 7's worker meets WorkManager's swipe race: a worker that starts in a new process can run with no JobScheduler job behind it. For this worker, the race costs little. The run lasts seconds to minutes, not hours. When it ends in that process, WorkManager schedules the next period as usual. Only a process that ends during that run leaves the work RUNNING with no job, until the next start of the process: the app's start, or the boot receiver, which runs on every version since #280. #288 builds the overnight worker's own relaunch, keeping its constraints, when #60 makes its runs long.

## Risks / Trade-offs

- [A plain job stops after about 10 minutes] → The check goes on where it stopped, as above. A rename that moves a channel in the name order between two runs can make one run skip or repeat a few channels, which the next check covers, and a channel whose answer was on its way at a stop is asked for again. A channel subscribed after a check's first run isn't part of that check, as the subscriptions spec's "each channel the user subscribed to when it started" says, so when its name sorts before where a later run starts, the next check asks for it.
- [A tap right after a cancel] → The cancelled run's request in flight and its save can overlap the new check's first channel for a moment. Each save is its own Room transaction, so two saves of the same channel run one after the other, and the later one wins, with the same data.
- [Android picks the moment] → Some brands stop background work. The roadmap's battery optimization screen (#66) and docs/breakage.md cover it.
- [The worker meets WorkManager's swipe race] → See "The jobless race waits for #288".
- [The check now has two kinds of caller] → UploadsCheckerTest covers each order of tap, background run and cancel.

## Migration Plan

Nothing to migrate. The first start of the process after the update schedules the work. A later version that drops the work must call `cancelUniqueWork("overnight")`, or WorkManager keeps running a worker that the factory no longer makes.
