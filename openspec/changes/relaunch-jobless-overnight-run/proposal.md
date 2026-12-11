# Proposal

## Why

As WorkManager 2.12.0 starts in a new process, it can leave the app's overnight work running with no JobScheduler job behind it, as [ADR 0010](../../../docs/adr/0010-download-engine.md)'s note for #283 says. The background-sync spec allows the cost today, in "A second end of the process can hold the app's downloads until #288": if the process ends again during that run, the app's downloads wait until the app is opened or the phone restarts. Reading WorkManager's code for this change found a second cost. A run with no job has nothing that stops it when the phone is unplugged or leaves the unmetered network, because JobScheduler stops a run through its job, and WorkManager tracks no constraints in the process for work that a job started. [#288](https://github.com/dewfallapp/dewfall/issues/288) asks for a relaunch that keeps the overnight work's charging and unmetered conditions.

## What Changes

- **A run with no job ends itself.** For its first minute, each run of the app's overnight work checks every 2 seconds that JobScheduler holds a job for it. After two misses in a row, it sets the work's next run about 15 minutes later, then stops what it does, as a stop by Android does: the check keeps what it saved and goes on where it stopped, and the download keeps its bytes.
- **The relaunch is WorkManager's own job.** When the run ends, WorkManager schedules the work's job again, with the same charging and unmetered conditions. So the work runs again about 15 minutes later, once the phone charges on an unmetered network, and Android can stop it, or start it again after the process ends, as any run.
- **It counts as no try.** Like a stop by Android, the relaunch neither counts as one of the five tries nor starts their count again, and it keeps the 12-hour period's rules as they are.
- **Once per process.** A process relaunches at most once, so a check that WorkManager's next version breaks costs one run's 15 minutes per process, never a whole night.
- **Nothing the user sees changes,** apart from a pause of about 15 minutes in the app's downloads after a process end that met WorkManager's race. No new words, notification, setting, job, alarm or receiver. The log gains two constant-text lines.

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

None yet.
