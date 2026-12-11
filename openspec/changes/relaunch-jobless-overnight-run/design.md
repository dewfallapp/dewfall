# Design

## Context

[ADR 0010](../../../docs/adr/0010-download-engine.md)'s note for #283 explains WorkManager 2.12.0's race: as it starts in a new process, ForceStopRunnable schedules jobs again, through cleanUp after any end of a process whose work was RUNNING, and from API 30 after any REASON_USER_REQUESTED exit too. That races the job that started the process, and the work can end up RUNNING with no JobScheduler job. #283 fixed it for the tapped download on Android 10 to 13 with JoblessWorkCheck and `QueueScheduler.replaceJoblessRun`. The overnight work, a periodic unique work with charging and unmetered constraints ([ADR 0012](../../../docs/adr/0012-overnight-work.md)), meets the same race on every version, and the background-sync spec allows its cost until #288.

The facts below come from the [work-runtime 2.12.0 sources jar](https://dl.google.com/android/maven2/androidx/work/work-runtime/2.12.0/work-runtime-2.12.0-sources.jar), read on December 11, 2026, with its line numbers.

- **What a run with no job misses.** JobScheduler stops a WorkManager run through its job's `onStopJob`. With no job, nothing stops the run when the constraints end. WorkManager wraps work in ConstraintTrackingWorker, which checks constraints in the process, only on API 25 and lower (EnqueueUtils.kt lines 117 to 125). GreedyScheduler tracks the constraints of work it was given, but the rescheduling listener cancels the work in every scheduler, GreedyScheduler included, and then schedules only ENQUEUED work, while this work is RUNNING (Schedulers.java lines 66 to 85, GreedyScheduler.java lines 211 to 231). So the run goes on after an unplug, or on a metered network, until it ends. And if the process ends, nothing starts the work again until the next start of the process.
- **An UPDATE doesn't give a running work a job.** WorkerUpdater cancels and schedules the work only when the Processor doesn't hold it: `if (!isEnqueued) ... Schedulers.schedule(...)`, and returns APPLIED_FOR_NEXT_RUN otherwise (WorkerUpdater.kt lines 58 to 105). It keeps the run's state and period, raises the generation, and sets an override that the run's end keeps, as ADR 0012's note for #61 says.
- **The end of a run schedules a job.** A periodic run that returns success goes through resetPeriodic, which sets the work ENQUEUED and not scheduled, and the last enqueue time to now (WorkerWrapper.kt lines 536 to 551). The rescheduling listener then cancels the work in every scheduler and schedules it, unless it is already scheduled (Schedulers.java lines 66 to 85). So the work gets a JobScheduler job with its own constraints, at the time that WorkSpec.calculateNextRunTime gives.
- **The 15-minute floor.** After the work's first period, an override is pushed to at least the last enqueue time plus 15 minutes, `MIN_PERIODIC_INTERVAL_MILLIS` (WorkSpec.kt lines 424 to 430). After resetPeriodic, the last enqueue time is the run's end.
- **A worker that cancels itself fails.** WorkerWrapper treats a CancellationException that isn't WorkManager's own WorkerStoppedException as a failure (WorkerWrapper.kt lines 108 to 112), and a failed periodic run also goes through resetPeriodic (lines 408 to 416), with a "Worker result FAILURE" log line. WorkerStoppedException is restricted API.
- **Android 14's namespace.** From API 34, WorkManager schedules its jobs through `JobScheduler.forNamespace("androidx.work.systemjobscheduler")` (JobSchedulerExt.kt lines 30 to 49), so JobScheduler's `getAllPendingJobs` in the default namespace doesn't list them. The constant, WORKMANAGER_NAMESPACE, is internal. Each job's extras hold the work's ID under `EXTRA_WORK_SPEC_ID` and its generation under `EXTRA_WORK_SPEC_GENERATION` (SystemJobInfoConverter.java lines 48 to 77).

## Goals / Non-Goals

**Goals:**

- A run of the overnight work that has no job ends soon, so it can't run on after the conditions end, and the work runs again under WorkManager's own job, with its own constraints.
- Keep the work's request, period, tries and their count as they are, and keep an override that a try set.
- No new job, alarm, receiver or process start.

**Non-Goals:**

- The tapped download's watch, JoblessWorkCheck, and `replaceJoblessRun` stay as they are.
- A report to WorkManager's issue tracker stays the maintainer's choice.
- A run whose process ends in the seconds before the watch acts: no code in the app runs then, so it keeps today's cost, which the spec allows.

## Decisions

**1. The run watches for its job, as #283's does.** OvernightWorker runs its steps beside a watch, OvernightJobWatch, a singleton. For the first 60 seconds of each run it asks WorkJobs every 2 seconds whether JobScheduler holds a job for the work's ID. After 2 misses in a row it acts. A check that throws counts as a job, logged once per process, as in JoblessWorkCheck. JoblessWorkCheck asks every 5 seconds; the overnight watch asks every 2, so it acts about 4 seconds after the job goes instead of about 10. A run with no job runs in a cached process, as #281's log showed, which Android may end or, where the cached apps freezer is on, freeze at any time, so the sooner the watch acts, the smaller the window that keeps today's cost. A frozen watch acts once the process thaws. A JobScheduler query every 2 seconds for a minute, once per run, costs little.

- *Why every run, not only one after the race:* the app can't tell from inside the run whether WorkManager's start raced. A healthy run always has its job, as ADR 0010's note for #283 shows, so the watch never acts on one. A forced run, `cmd jobscheduler run -f`, has its job too.
- *Why the first 60 seconds:* the race happens as WorkManager starts in the new process, at the run's start; a job that exists later stays until the run ends.

**2. The job check reads WorkManager's namespace from Android 14.** JobSchedulerWorkJobs reads `forNamespace("androidx.work.systemjobscheduler")` on API 34 and later, and the default namespace too, where WorkManager put jobs before it moved them; below 34, only the default namespace, as now. JoblessWorkCheck runs only below Android 14, so its reads don't change. The name is WorkManager's internal constant, copied with a comment, like `EXTRA_WORK_SPEC_ID`, so a work-runtime update must check both again. If a later WorkManager renames the namespace, the check finds no job, and decision 4 limits the cost.

**3. The relaunch: set the next run, then end as a stop does.** When the watch acts, it asks TrySchedule, the one #61 added, to set the work's next run 15 minutes from now: an UPDATE of `overnight` with the same request and `setNextScheduleTimeOverride`. Only when WorkManager applied it does the watch cancel the run's steps. The run's steps throw the cancel on, as they do at a stop by Android: the check keeps its progress, the queueing and its mark finish under NonCancellable, the download goes back to WAITING with its bytes, the progress notification goes, and NextTry settles nothing. The worker then returns `Result.success()`. WorkManager's resetPeriodic and listener schedule the work's job, with its charging and unmetered constraints, about 15 minutes later, the floor that WorkSpec gives after the first period. The log says "Overnight work had no job, relaunch set". When the UPDATE isn't applied or throws, the log says "Overnight work had no job, relaunch not set", and the run goes on as it does today.

- *Why success:* a failure would do the same in WorkManager, through resetPeriodic, but log a FAILURE line for a run that did what it should. A self-cancel can't be a stop, because WorkerStoppedException is restricted API.
- *Why not REPLACE, as #283:* a REPLACE of the periodic work loses its override and period, as ADR 0012's note for #61 says, and ExistingPeriodicWorkPolicy has no REPLACE that keeps them. `replaceJoblessRun` enqueues the tapped download's work, which runs on any connection, charging or not.
- *Why not `Result.retry()`:* its backoff counts every run since the last success, so after a night of 10-minute runs it could wait hours, as ADR 0012's note for #61 says.
- *Why not a job of the app's own that holds the run, or starts the process after it ends:* it would be a new JobScheduler job that can start the process, which needs its own ADR 0010 note and approval, and it would still have to stop the run at an unplug, through a channel into the worker. WorkManager's own job already does both, so ending the run hands the work back to it.
- *Why 15 minutes:* WorkManager's floor after the first period. An override in the past would give the same time. Before the first period, which only a new install has, the override is used as it is, so the work runs again 15 minutes later there too.
- *The tries:* the relaunch neither reads nor writes `overnight-tries`, so its count stays as it was. Like a run that Android stops, the run sets no try. The override that started the run, if a try's, belongs to the run's generation and is cleared at its end anyway; the relaunch's own override has a new generation, so the run's end keeps it.

**4. Once per process.** The watch acts at most once per process, as JoblessWorkCheck does. The run that the relaunch starts 15 minutes later is a healthy one, so it needs no second try. But a WorkManager update that breaks the check, such as a renamed namespace or extra, would otherwise end every run after 4 seconds; with once per process it costs one run's 15 minutes per process. A relaunch that wasn't set also uses up the process's turn, so a broken UPDATE logs once.

**5. A seam for the tests.** The worker's body becomes a function that takes the watch, the work's ID and the steps as a suspend lambda, so JVM tests drive it with a scripted WorkJobs, a fake TrySchedule and virtual time.

## Risks / Trade-offs

- [The app's downloads pause for about 15 minutes after each race] → Only a process end during a run starts the race, and today the cost can be the rest of the night.
- [A process killed before the watch acts, or frozen before it acts] → Keeps today's cost, which the spec's "MAY" allows. The next start of the process, by the app, the boot receiver or another of the app's jobs, schedules the work again through WorkManager's cleanUp.
- [The run's steps finish while the relaunch is being set] → The worker still returns success, and the work runs again 15 minutes later instead of after its try or period. That run finds this period's check and nothing to download, or goes on with what waits. The window is a moment within the run's first minute.
- [WorkManager's internals change] → The namespace name, the extra's key and the race itself rest on 2.12.0. docs/testing.md's hand check repeats on each work-runtime update, as ADR 0010's note for #283 asks for the tapped download.
- [A healthy run that the check misreads] → A check that throws counts as a job, and decision 4 bounds the cost of a check that reads nothing.

## Migration Plan

None. The request, its constraints and its KEEP at each start stay as they are, so the schedule needs no UPDATE at install. Rolling back removes the watch, and the spec's old allowance comes back.

## Hand checks

The race needs a real JobScheduler and a process that ends during a run, so it is checked on emulators, as #283's was: on Android 12L or 13, where #283 met it, and on Android 14 or later, for the namespace. Force a run of the overnight work with downloads waiting, then end its process with `kill -9` during a download. In the new process, the log should show "Overnight work had no job, relaunch set" within about 10 seconds of the run's start, then "App downloads stopped", and `dumpsys jobscheduler` a job for the work that requires charging and a NOT_METERED network with a latency of about 15 minutes. A second `kill -9` then leaves that job, and the download goes on from its bytes when it runs. On main, the same steps should show the run with no job, and that unplugging and turning Wi-Fi off don't stop it. docs/testing.md gets the steps.
