# Tasks

## 1. The check learns who asked for it

- [x] 1.1 Add CheckOutcome to `:core:data` and `runInBackground()` to UploadsChecker and RepositoriesUploadsChecker, with the lock, the user's mark, the cancel of a check that only the background run asked for, and a failure in the state only when the user asked; verify with UploadsCheckerTest cases for: a background run with no check running, a background run that joins a tapped check, a tap during a background run, a cancel that stops a background check and sends no more requests, a cancel after a tap that doesn't, a tap after a cancel that starts a new check, each outcome, and no failure in the state for a background-only check
- [x] 1.2 Add CheckProgress and FileCheckProgress, and make a run that the background started go on after the last channel YouTube answered for, add the channels before it when the user asks, and clear the progress at its end; verify with UploadsCheckerTest cases for: a cancel after 2 of 5 channels then a background run that asks only for 3 to 5, a failure in the middle then a run that starts at the failed channel, a saved channel no longer subscribed, a saved last channel, a tap during a resumed run that also asks for the channels before it, each once, a tapped check that neither reads nor saves the progress and clears it at its end, and a progress store that throws
- [x] 1.3 Update docs/architecture.md#the-check-for-new-videos for the two callers, and verify the section names `runInBackground()` and the banner rule

## 2. The overnight work

- [x] 2.1 Add OvernightWorker and its request and scheduling in `:core:download`, made by DownloadWorkerFactory; verify with JVM tests that the request has the 12-hour interval, the 1-hour initial delay, UNMETERED and charging constraints, that scheduling uses the unique name with KEEP, and that the worker's run maps every outcome to success, logs constant text and rethrows a cancel
- [ ] 2.2 Schedule the work from DewfallApplication.onCreate; verify `./gradlew assembleDebug` and that `:app`'s emulator tests still pass on emulator-5556
- [x] 2.3 Write ADR 0012 for the overnight work, and update docs/architecture.md (the jobs, `:core:download`'s row, "How background jobs use the repositories"), AGENTS.md's line on `:core:download`, and docs/testing.md's hand checks; verify each link resolves

## 3. Checks

- [ ] 3.1 Hand checks on an emulator: force the job with `adb shell cmd jobscheduler run -f`, see the check's log lines and the inbox update; unplug with `dumpsys battery unplug` during a check and see it stop, then force the job again and see it go on with the next channel; force the job in airplane mode and see no banner; measure a channel's time from a tapped check's log lines; see that the first app start schedules the work with its delay in `dumpsys jobscheduler`; record the results in the pull request
- [x] 3.2 Run `./gradlew spotlessCheck detekt lint test testDebugScreenshotTestDefaultTestSuite assembleDebug` and `python3 scripts/scan_screenshot_tests.py`, and verify they pass

## Workflow follow-up

- Archive the change with /opsx:archive as the last commit of the pull request, after the maintainer's approval and the reviewer's checks.
