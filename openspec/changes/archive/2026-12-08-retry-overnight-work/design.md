# Design

## Context

- The overnight work ([ADR 0012](../../../../docs/adr/0012-overnight-work.md) and its note for #60) is one unique periodic WorkManager work, `overnight`: OvernightWorker every 12 hours with no flex, first after 1 hour, with `NetworkType.UNMETERED` and `setRequiresCharging(true)`. DewfallApplication enqueues it with KEEP at each start of the process. `overnightRun` runs the check unless the file `overnight-check-ended` says the work's own check ended less than 12 hours ago, queues after a check that ended, runs `DownloadRunner.runForApp()`, and returns `Result.success()` after every end. A cancel is thrown on, and WorkManager runs the work again once the constraints hold.
- `runForApp` returns RunOutcome DONE or RETRY. RETRY covers a download that waits for a connection, for YouTube (its first two blocks or breaks, `YOUTUBE_TRIES` is 3), for space under the storage limit (WAIT_FOR_SPACE), or after a failure on the phone, and a download that failed with NO_SPACE. RunOutcome is also what the user's schedulers read.
- A plain JobScheduler job runs for about 10 minutes, so a night of many downloads ends in many stops by Android, each followed by a new run.
- WorkManager, as its 2.11.1 sources in the Gradle cache and androidx-main on GitHub show it, read on December 7, 2026 (WorkSpec.kt, WorkerWrapper.kt, WorkSpecDao.kt, WorkerUpdater.kt). The app uses 2.12.0, so the builder reads these parts again in its sources jar before writing the code and the ADR note, which cites that jar, and the hand check below confirms the parts that matter on it:
  - `WorkerWrapper.trySetRunning` adds one to the work's `runAttemptCount` at the start of every run. A stop by the system sets the work back to ENQUEUED and keeps the count; only a success of a periodic work (`resetPeriodic`) sets it back to 0 and sets `lastEnqueueTime` to now.
  - `WorkSpec.calculateNextRunTime`: an override set by `PeriodicWorkRequest.Builder.setNextScheduleTimeOverride` wins over backoff and interval; after the first period it is pushed to at least `lastEnqueueTime` plus 15 minutes (`MIN_PERIODIC_INTERVAL_MILLIS`). Otherwise a work with a count above 0 runs at `lastEnqueueTime` plus the backoff for that count, up to 5 hours, and a periodic one with a count of 0 at `lastEnqueueTime` plus its interval.
  - An UPDATE of a running work (`updateWorkImpl`) keeps its state, count, `lastEnqueueTime` and period count, raises its generation, sets the new override and raises the override's own generation, `nextScheduleTimeOverrideGeneration`, and doesn't stop the run: the result is APPLIED_FOR_NEXT_RUN. When that run ends, `resetPeriodic` clears the override only where `nextScheduleTimeOverrideGeneration` still equals the one the run started with, so an override set during the run survives it. The builder's KDoc names this use: "customize the backoff behavior of a Worker by catching Exceptions in startWork and using this method to schedule a retry".

## Goals / Non-Goals

**Goals:**

- A try's wait grows the same way however many times Android stopped the night's runs before it.
- A try never runs off the charger or on a metered network.
- A problem that lasts can't keep the work running more often than about every 4 hours, and goes back to the 12-hour period after five tries.
- The user's schedulers and their backoff stay untouched.

**Non-Goals:**

- WorkManager's jobless race for the overnight worker (#288). What this change means for it is under "Risks".
- A free-space check before the app's next download, and the order of the storage-limit and free-space checks (#318).
- Telling the user that a download waits for space (#310), or a notification for the overnight work (#62).
- Retrying a check that the user started, or the user's own downloads.

## Decisions

### The try's time is the periodic work's own override

When a run ends in a way that asks for a try, `overnightRun` enqueues the unique periodic work `overnight` again with ExistingPeriodicWorkPolicy.UPDATE and the same request as `overnightRequest()`, plus `setNextScheduleTimeOverride(now + wait)`, and returns `Result.success()`. WorkManager applies it to the next run of the same work, which then still waits for the charging and unmetered constraints. After that run the override is gone, so a try that ends with nothing left to try falls back to the 12-hour period.

- **Not chosen: `Result.retry()` with backoff criteria.** WorkManager's backoff counts every run since the last success, and Android stops a plain job after about 10 minutes. After 9 such stops in a night, the 10th run has a count of 10, so its `Result.retry()` would wait 30 seconds times 2 to the 9th, 256 minutes, instead of 30 seconds, and from then on each stop of a run, which starts the next backoff from the retry's time, could wait hours, up to 5. With an override, a stop's run comes again at once, as today, because the work's `lastEnqueueTime` stays at the end of its last success, which lies further back than the backoff of a few stops.
- **Not chosen: a second, one-time work for the tries.** It would run beside the periodic work, so two checks and two runs of `runForApp` could start at once, its own stops would grow its own backoff the same way, and #288 would have two works to relaunch.
- **Not chosen: waiting inside the run.** A run that waits keeps its JobScheduler job and the wake lock JobScheduler holds for it, and Android stops it after about 10 minutes anyway.
- **The request stays KEEP at each start of the process.** The UPDATE comes only from inside a run, so opening the app never moves a try or the period. The request is the same as the scheduled one, so the UPDATE changes nothing but the override. A future change of the request would reach a scheduled work at its next try, which is no worse than its first "UPDATE once".

### The waits and the limit

A try waits 15 minutes, then 30 minutes, 1 hour, 2 hours and 4 hours, each counted from the end of the run before it. After the fifth try in a row asks for one more, the work returns success with no override, so it waits its 12 hours, and the count starts again.

- 15 minutes is the shortest wait WorkManager keeps for an override after the first period, so the first wait is what the override gives, not more.
- Five tries cover about 7 hours 45 minutes, about a night from the first failure. A problem that lasts, such as a full storage limit, adds five short runs to each 12-hour period.
- Not chosen: tries forever with a cap of 4 hours, which would run the work every 4 hours while the problem lasts. Not chosen: WorkManager's 30 seconds to start, which the override's floor doesn't allow, and which doesn't suit a YouTube block.

### What asks for a try

- **The check.** An outcome other than FINISHED and STOPPED, CANT_REACH_YOUTUBE, YOUTUBE_NOT_LOADING or PHONE_FAILED, and a check that throws. Such a check still queues what it saved, as today.
- **The downloads.** `runForApp` returns a new enum, AppRunOutcome: DONE, WAITING for a download that waits for a connection, for space under the limit or after a failure on the phone, NO_ROOM for a NO_SPACE failure, or YOUTUBE for a download that YouTube blocked or broke (its first two blocks; the third fails it and the run goes on). To tell YOUTUBE apart, DownloadOutcomes' `youTubeTrouble` returns a new internal Step, YOUTUBE, where it returned RETRY. Every place in the user's run that reads Step.RETRY reads YOUTUBE the same way, so the user's runs end, schedule and back off exactly as today; a test runs a user's download that YouTube blocks and checks the run's outcome and the row against today's. WAITING asks for a try, and so does a `runForApp` that throws. RunOutcome, which the user's schedulers read, stays as it is.
- **No room wins.** NO_ROOM ends the run with no try and starts the count again, even when the check failed in the same run, because a try would claim the next waiting download and fail it for space too, and the app never queues a video again once it had a download. The next period tries again.
- **YouTube's blocks win too.** YOUTUBE ends the run with no try and starts the count again, even when the check failed in the same run. YouTube's blocks usually last hours, a BROKEN needs an update of the app, and tries at 15 and 45 minutes would spend a download's 3 YouTube tries within the hour and fail it for good, and add requests during a block. A failed check alone still asks for a try, because a check fails nothing for good. Answer 8 chose this.
- **A stop asks for nothing.** A cancel is thrown on before any bookkeeping, as today, so a run that Android stops neither counts as a try nor starts the count again.
- A run that ends with nothing to try starts the count again. That includes a run whose check returned STOPPED while the run itself went on, so the check neither failed nor finished, and whose downloads ended DONE.

### Only a finished check counts for the period

When the app's check comes due while the user's check runs, `runInBackground()` joins it and returns its outcome. The user's check saves no progress for the app (`resumes = false`), so after it fails, the app's next try runs the app's own check from after the last channel that the app's own check reached, or from the first. This change leaves `:core:data` as it is.

`overnight-check-ended` is written only after a FINISHED outcome, a check that went through every channel without failing. A check that reached the last channel but failed there, such as one whose every answer YouTube's pages broke (`CheckTally.failureAtEnd()` gives YOUTUBE_NOT_LOADING), has cleared its progress, so its try checks every channel again; the worker can't tell it apart from an early failure without a `:core:data` change, and a try is right there anyway. A failed check still queues, but no longer counts, so the next run, a try or a run after a stop, goes on with it from the channel where it stopped, as UploadsChecker already does after a stop. The rule "at most one check every 12 hours" holds for checks that went through every channel. A run after a stop of a run whose check failed checks again right away, which is one request for the channel where it stopped.

### The count of tries

The count lives in the file `overnight-tries` in noBackupFilesDir, as a number, beside `overnight-check-ended`, and holds no user data. FileOvernightTries reads and writes it on the download dispatcher.

- A file that can't be read counts as the limit reached, and a count that can't be written sets no try, so a broken file can never make the work run every 15 minutes. Both log a warning, and the work falls back to its 12-hour period.
- The count, the UPDATE and the start of the count again run in NonCancellable, so a stop can't fall between the count and the try's time.
- An UPDATE that fails or throws logs "Overnight try not set", and the work falls back to its 12-hour period. The count starts again, as at the end of the fifth try, because the period that follows is a new night.

### Logs

Constant text with counts, as ADR 0007 asks: "Overnight try set" with `try` and `minutes`, "Overnight tries used up", "Overnight try not set", "Overnight tries not read", "Overnight tries not written", and "Overnight try failed" for anything else that throws while the try is settled, which can't fail the work. "App downloads ended" logs the AppRunOutcome's name in `outcome` instead of the `done` flag.

### Where the code goes

All of it is in `:core:download`: OvernightWork.kt (the run's steps, the try's bookkeeping, the seams `OvernightTries` and `TrySchedule`, and their file and WorkManager versions), DownloadRunner.kt (`runForApp`'s outcome), OvernightModule and DownloadWorkerFactory (the bindings). The tests stay on the JVM with fakes: OvernightWorkTest for every end of a run and the request with an override, and AppRunTest for AppRunOutcome.

## Risks / Trade-offs

- [An UPDATE from inside a running worker is a path the app hasn't used, and WorkManager 2.12.0-rc01's release notes fixed a bug on it: "calling `WorkManager.updateWork` while a worker was actively running caused execution lifecycle event hooks and telemetry tracking to immediately shift to the post-update generation". The app runs on WorkManager 2.12.0, the version in gradle/libs.versions.toml, a stable release that came after that rc01 and so includes its fix] → The ADR note is written from the 2.12.0 sources jar (WorkerUpdater, WorkerWrapper.resetPeriodic, WorkSpecDao), and the builder's KDoc documents it; a JVM test checks the request's override and constraints, and a hand check on an emulator reads the job that JobScheduler gets after a try: its latency and its charging and unmetered constraints.
- [A try ends the work's generation, so the work's JobScheduler job gets a new ID after each try] → Nothing in the app reads the overnight job's ID today. #288's relaunch must find the work's job by WorkManager's own records, and must keep an override that is set: an UPDATE keeps it, a REPLACE or a cancel loses both the try and the period. The PR notes this for #288.
- [A try at 15 minutes after a short drop of the connection is later than a tapped download's 30 seconds] → The night is long, and the floor is WorkManager's. The phone stays on the charger.
- [JobScheduler starts a job that needs a network only on a network that Android has validated, so a try never runs while the Wi-Fi has no internet. AOSP's JobInfo.Builder.setRequiredNetworkType adds NET_CAPABILITY_VALIDATED for every type but NONE ("All types require validated Internet"), and WorkManager's SystemJobInfoConverter calls it when the request sets no NetworkRequest, checked on December 7, 2026] → That is what the spec says: a try waits for the charger, an unmetered network and Android seeing the internet. The tries help when YouTube fails or a connection drops briefly; a long outage of the internet holds the try until it ends, which is the soonest a try could work anyway.
- [The user's own check during a try's wait reaches the last channel, but doesn't write `overnight-check-ended`] → The next try runs a whole check again, from the first channel, because the user's finished check reset its progress. It is bounded by the tries and sends what a check sends. It is also what queues the user's finds: the app queues only after its own check ended, as the background-sync spec says, so a mark written by the user's check would leave the videos it found unqueued until the next period. So the user's check doesn't write the mark, and no follow-up is needed.
- [A check that keeps failing makes one request at each run after a stop] → Bounded by the runs that Android starts, which happen only after a run of 10 minutes or a change of the conditions.
- [The period moves] → A try that succeeds starts the next 12-hour period from its end, as any run's success does today.

## Migration Plan

Nothing to migrate. The scheduled work keeps its request. A missing `overnight-tries` file is a count of 0.
