# Tasks

## 1. The job check

- [ ] 1.1 JobSchedulerWorkJobs reads WorkManager's namespace `androidx.work.systemjobscheduler` and the default namespace on API 34 and later, and only the default namespace below, with a comment that the name is WorkManager 2.12.0's internal WORKMANAGER_NAMESPACE. Verify: `./gradlew :core:download:lint` passes with no NewApi finding, and JoblessWorkCheckTest still passes.

## 2. The watch and the relaunch

- [ ] 2.1 Add OvernightJobWatch in `:core:download`, a singleton with WorkJobs, TrySchedule and the logger: for the first 60 seconds of a run it asks every 2 seconds, acts after 2 misses in a row, counts a check that throws as a job and logs that once, and acts at most once per process. Acting sets the next run 15 minutes later through TrySchedule and says whether it was set, logging "Overnight work had no job, relaunch set" or "Overnight work had no job, relaunch not set". Verify: the tests in 2.3.
- [ ] 2.2 OvernightWorker runs `overnightRun` beside the watch through a testable function: when the watch's relaunch was set, it cancels the run's steps and returns success; a stop of the worker itself is thrown on; the watch ends with the steps. DownloadWorkerFactory passes the watch. Verify: the tests in 2.3, and OvernightWorkTest still passes.
- [ ] 2.3 Add OvernightJobWatchTest, on virtual time with a scripted WorkJobs and a fake TrySchedule: a job at every check relaunches nothing and returns the steps' result; two misses in a row set a 15-minute try once, cancel the steps after they started and before they ended, and return success; a miss then a job doesn't act; misses only after 60 seconds don't act; a check that throws counts as a job and logs once; a relaunch that isn't set or throws lets the steps run to their end; a second run in the same process doesn't act after a relaunch; a stop of the worker during the watch is thrown on and sets nothing; steps that end before two misses end the watch; the relaunch neither reads nor writes the tries' count. Verify: `./gradlew :core:download:testDebugUnitTest --tests '*OvernightJobWatchTest'` passes, and each test fails when the code it covers is removed.

## 3. Docs

- [ ] 3.1 A dated note for #288 in ADR 0012, with the sources from design.md, and docs/architecture.md's overnight work section: the watch, the relaunch and the namespace; the #288 bullet under its open items goes. Verify: `grep -n 288 docs/architecture.md docs/adr/0012-overnight-work.md` shows only the new text.
- [ ] 3.2 docs/testing.md: the JVM coverage, and a hand check of the race and the relaunch under "Checking the overnight downloads by hand". Verify: the steps match design.md's "Hand checks".

## 4. Checks

- [ ] 4.1 Run every check of the pull request workflow: `./gradlew spotlessCheck detekt lint test testDebugScreenshotTestDefaultTestSuite assembleDebug` and `python3 scripts/scan_screenshot_tests.py`. Verify: all pass.
- [ ] 4.2 Hand checks on emulator-5556, after the coordinator gives the slot: on Android 12L or 13 and on Android 14 or later, the race and the relaunch on the fix, and the run with no job going on after an unplug on main, as design.md's "Hand checks" says. Verify: the log lines and `dumpsys jobscheduler` output, recorded in the pull request.

## Workflow follow-up

- Archive the change with `/opsx:archive` as the pull request's last commit, then run the reviewer again.
