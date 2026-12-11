# Proposal

## Why

As WorkManager 2.12.0 starts in a new process, it can leave the app's overnight work running with no JobScheduler job behind it, as [ADR 0010](../../../../docs/adr/0010-download-engine.md)'s note for #283 says. The background-sync spec allows the cost today, in "A second end of the process can hold the app's downloads until #288": if the process ends again during that run, the app's downloads wait until the app is opened or the phone restarts. Reading WorkManager's code for this change found a second cost. A run with no job has nothing that stops it when the phone is unplugged or leaves the unmetered network, because JobScheduler stops a run through its job, and WorkManager tracks no constraints in the process for work that a job started. [#288](https://github.com/dewfallapp/dewfall/issues/288) asks for a relaunch that keeps the overnight work's charging and unmetered conditions.

## What Changes

- **A run with no job ends itself.** For its first minute, each run of the app's overnight work checks every 2 seconds that JobScheduler holds a job for it. After two misses in a row, it sets the work's next run about 15 minutes later, then stops what it does, as a stop by Android does: the check keeps what it saved and goes on where it stopped, and the download keeps its bytes.
- **The relaunch is WorkManager's own job.** When the run ends, WorkManager schedules the work's job again, with the same charging and unmetered conditions. So the work runs again about 15 minutes later, once the phone charges on an unmetered network, and Android can stop it, or start it again after the process ends, as any run.
- **It counts as no try.** Like a stop by Android, the relaunch neither counts as one of the five tries nor starts their count again, and it keeps the 12-hour period's rules as they are.
- **Once per process.** A process relaunches at most once, so a check that WorkManager's next version breaks costs one run's 15 minutes per process, never a whole night.
- **Nothing the user sees changes,** apart from a pause of about 15 minutes in the app's downloads after a process end that met WorkManager's race. No new words, notification, setting, job, alarm or receiver. The log gains three constant-text lines: the relaunch set, the relaunch not set, and a job check that failed.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `background-sync`: "A second end of the process can hold the app's downloads until #288" is removed, and a new requirement says that a run that WorkManager leaves without its job ends itself, and that the work runs again about 15 minutes later under its conditions.

## Impact

- `:core:download`: a watch for the overnight worker's job, beside JoblessWorkCheck, which stays as it is for the tapped download. The job check, JobSchedulerWorkJobs, also reads WorkManager's own JobScheduler namespace from Android 14 on. OvernightWorker runs its steps under the watch and ends with success after a relaunch. The relaunch sets the next run through the existing TrySchedule, an UPDATE of the unique periodic work `overnight` with a next schedule time override. JVM tests in a new test class.
- No change to `:core:data`, the database, the screens, the request's interval or constraints, the user's schedulers, or `QueueScheduler.replaceJoblessRun`.
- Docs: a dated note for #288 in ADR 0012, docs/architecture.md's overnight work section, docs/testing.md's hand checks.
- No new dependency, no new request.

## The maintainer's answers

Answered by the coordinating session under the maintainer's delegation of December 1, 2026, in a cross-session message on December 11, 2026.

1. The question, word for word:

> #288 question, for an answer under the delegation: approve the OpenSpec change relaunch-jobless-overnight-run at f6dc5678 (local branch fix/288-overnight-relaunch, worktree .claude/worktrees/66-battery-onboarding-c37771, not pushed yet)?
>
> What it does: for its first 60 s, each overnight run asks JobScheduler every 2 s for its own job (WorkManager's namespace on Android 14+). After 2 misses (WorkManager 2.12's race at a new process's start), it sets the work's next run 15 min later through #61's TrySchedule (UPDATE + next schedule time override, same request and constraints), then cancels its own steps as a stop by Android does (check keeps progress, download keeps bytes, no try counted) and returns success. WorkManager then schedules its own job with charging + NOT_METERED, ~15 min later (WorkManager's floor). Once per process. No new job, alarm, receiver or process start; replaceJoblessRun untouched.
>
> Why: today a jobless run (1) isn't stopped at an unplug or off unmetered (no job to stop it; WorkManager tracks no in-process constraints for it on API 26+, per its 2.12.0 sources), and (2) a second process end leaves the app's downloads until the next process start.
>
> Spec (background-sync): REMOVED "A second end of the process can hold the app's downloads until #288"; ADDED "A run that loses its place in Android's schedule ends and runs again" (ends within about a minute, runs again ~15 min later only while charging on unmetered; scenarios: two process ends in a night, unplugged after the new process's start) and "A run that ends for its lost place is no try, once per process" (keeps the old MAY only for a process that ends in the seconds before the run ends; scenario during a try).
>
> User-visible cost: a ~15 min pause of the app's downloads after a race. One PR (code + tests + ADR 0012 dated note + docs). Hand checks will need emulator-5556 later; I'll ask for the slot then.
>
> Options: "Approve (Recommended)" / "Changes needed".

   The answer, word for word:

> #288 answer: "Approve." This approves the OpenSpec change relaunch-jobless-overnight-run at f6dc5678. Answered by the coordinating session under the maintainer's delegation of December 1, 2026.
>
> Reason: it puts runs without a job back under AGENTS.md's rule that app-started work runs only while charging on an unmetered network. It adds no new job, alarm, receiver or process start, and its cost is a pause of about 15 minutes after the race.
>
> Two things for the plan and tests:
> - Show that the JobScheduler lookup reads only WorkManager's namespace and the app's own jobs.
> - Make the 60 s window and the 2 s check interval injectable, so the tests don't sleep.
