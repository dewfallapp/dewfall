# Tasks

## 1. The app's run says why it ended

- [ ] 1.1 Add AppRunOutcome (DONE, WAITING, NO_ROOM) and return it from `DownloadRunner.runForApp()`: NO_SPACE ends with NO_ROOM, a download that waits for a connection, for YouTube, for space under the limit or after a failure on the phone with WAITING. RunOutcome and the user's run stay as they are. Update QueueAppDownloads and the AppDownloads seam. Verify: AppRunTest and StorageLimitRunTest cases assert WAITING for a lost connection, a YouTube block and WAIT_FOR_SPACE, NO_ROOM for NO_SPACE with later rows still WAITING, DONE for an empty queue; `./gradlew :core:download:testDebugUnitTest`.

## 2. The overnight work's tries

- [ ] 2.1 The check: write `overnight-check-ended` only after FINISHED; a failed or throwing check still queues and asks for a try. Verify: OvernightWorkTest cases for each CheckOutcome and a throwing check: queued or not, file written or not, try asked or not; a run after a failed check checks again.
- [ ] 2.2 The count: the `OvernightTries` seam and FileOvernightTries (`overnight-tries` in noBackupFilesDir; a read failure counts as the limit, a write failure sets no try, each logs a warning). Verify: OvernightWorkTest cases with a fake, and FileOvernightTries cases for a missing file, a number, junk, and a write.
- [ ] 2.3 The try's time: the `TrySchedule` seam and its WorkManager version, which enqueues `overnight` with UPDATE and `overnightRequest()` plus `setNextScheduleTimeOverride(now + wait)`; `overnightRun` asks for a try after a failed check, WAITING or a thrown run, starts the count again after DONE with a finished or skipped check, after NO_ROOM and after the fifth try, all in NonCancellable after the run's steps; a cancel is thrown on before it. DownloadWorkerFactory and OvernightModule pass the parts. Verify: OvernightWorkTest cases for the waits 15, 30, 60, 120 and 240 minutes, the sixth asking none and starting the count again, NO_ROOM winning over a failed check, a cancel in each step asking nothing, an UPDATE that fails, a count that can't be read or written; a test that the request with an override keeps the interval, the constraints and the worker class, and that `calculateNextRunTime` gives the override's time, with a comment that WorkRequest.workSpec is WorkManager's restricted API, so an update of WorkManager may break the test; the log lines' constant text.

## 3. Docs and checks

- [ ] 3.1 A dated note for #61 in ADR 0012, citing WorkManager 2.12.0's sources jar for the override, the count and the UPDATE of running work (the override instead of `Result.retry()`, the waits and the limit, a finished check alone counting, no room ending the night, and what #288 must keep); docs/architecture.md's overnight work ("The run", "The check-ended file", "How a run ends", the "Retries (#61)" item moved to done) and storage limit ("Waiting for space"); docs/testing.md's hand checks. Verify: the reviewer's doc checks.
- [ ] 3.2 Hand check on emulator-5556 (slot from the coordinating session), with a debug build, one subscription, charging set with `dumpsys battery`, and an HTTP proxy that can't connect so the check fails without real downloads, while the Wi-Fi stays validated, which JobScheduler needs to start the job: force the overnight job, then read `dumpsys jobscheduler` for the work's new job, its latency of about 15 minutes and its charging and unmetered constraints; force it again for about 30 minutes; then without the proxy, with nothing to download, see the latency go back to the 12-hour period. Verify: notes and log lines in the PR, with no ID or title.
- [ ] 3.3 Full checks: `./gradlew spotlessCheck detekt lint test testDebugScreenshotTestDefaultTestSuite assembleDebug`, `python3 scripts/scan_screenshot_tests.py`, and the pre-push gate.

## Workflow follow-up

- Run the reviewer, fix its "Must fix" findings, open the PR that closes #61, archive this change with /opsx:archive as the last commit, then run the reviewer again.
