# Tasks

## 1. The database

- [ ] 1.1 Add `by_app` to DownloadEntity (default false) and the `download_history` table with its entity and DAO; write history in DownloadDao's `request` in the same transaction. Verify: the build writes core/database/schemas/ version 1 again, committed, and a DAO test shows a request adds the history row.
- [ ] 1.2 Split the queue queries by kind: the user's claim and `queuedStates` read `by_app = 0`, the app's claim reads `by_app = 1` ordered by `published_at DESC, requested_at, rowid`, `resetDownloading` takes which kinds to reset, `requeue` sets `by_app = 0`, `pauseQueued` reads only `by_app = 0`, `pause` stays for both. Verify: DAO tests on the Android 10 emulator for each query, including a requeued app's row that the user's claim then takes, and that the user's claim never takes a WAITING `by_app = 1` row.
- [ ] 1.3 Add the app's queueing: a suspend query for the inbox's videos, less `download_history` and existing rows; rows built in Kotlin with FolderNames' random folders; the inbox's videos (the `inboxVideos` SQL), less `download_history` and existing rows, inserted as `by_app = 1` WAITING rows newest first with one `requested_at`, plus their history rows, in one transaction, returning the count. Verify: DAO tests for a new video, a watched one, a Short, a live stream, an old one that isn't new, a started one, one with a removed download, and the order, with at least three videos whose publish order differs from their order in `videos`, and rows from two queueings where the later one holds the newest video.

- [ ] 1.4 Add the removal of the app's WAITING rows whose video isn't among the inbox's videos, keeping their history rows. Verify: DAO tests for an unsubscribed channel, a watched video, a started one that stays, and a PAUSED and a FAILED row of the app's that stay.

## 2. The data layer

- [ ] 2.1 DownloadQueue and RoomDownloadQueue: kind-aware claim, `hasQueued` and `hasDownloading` for the user's rows only, `pauseQueued` for the user's rows, reset by kind, and `queueInboxForApp(): Int`; DownloadsRepository's `download` of a paused or failed app's row makes it the user's, and of a WAITING app's row changes nothing (a RoomDownloadsRepositoryTest case). Verify: RoomDownloadQueueTest and RoomDownloadsRepositoryTest cases, `./gradlew :core:data:testDebugUnitTest`.

## 3. The engine

- [ ] 3.1 DownloadRunState: `userRunsWaiting` and `appRunActive`. DownloadRunner.run(): raise and lower the count, and wait for the lock after a cancel only when the stop was the user's. Verify: RunnerStopsTest cases for a cancel while waiting, with and without a stop by the user, and that the phase goes IDLE at once.
- [ ] 3.2 DownloadRunner.runForApp(): app's rows only, yield before a claim and during a download when a user's run waits, rows back to WAITING with bytes, DONE or RETRY, no run record, no stop-by-user pause, `appRunActive`. Verify: new AppRunTest with FakeQueue and FakeMedia: order, a yield mid-download with bytes kept, waiting for the user's run, RETRY, NO_SPACE ending the run with later rows still waiting, a removal before each claim of a row whose video left the inbox, with its folder deleted, a cancel putting the row back with no pause and no run record, and a row that waited for space (a fake `fits` until #63 lands, or #63's WAIT_FOR_SPACE once it has) ending the run and being retried by the next app's run. A DownloadRunnerTest case: a tapped run with only a by_app row waiting claims nothing and ends DONE. Plus a DownloadsAfterStop test: a REASON_USER_REQUESTED exit with only an app's row DOWNLOADING doesn't pause, and a Stop during a user's run leaves the app's WAITING rows waiting.
- [ ] 3.3 QueueScheduler's `scheduleWaiting` resets only the user's rows while `appRunActive`. Verify: QueueSchedulerTest cases with an app's row DOWNLOADING during an app's run and after it, and a start just before the app's first claim and just after its last write.
- [ ] 3.4 OvernightWorker: the check-ended file, the queueing only after a check that ran and ended (both under NonCancellable), `runForApp`, success after any end, cancel thrown on; DownloadWorkerFactory passes the parts. Verify: OvernightWorkTest cases for a first run, a run after a check that ended (queues nothing), a run that waited for the user's check (queues), a stale or future file, a cancel during the check (no queueing) and during the downloads, an exception in each step, and the log lines' constant text.

## 4. The channel page

- [ ] 4.1 New strings for the subscription card, and re-recorded screenshot reference images of the cards. Verify: `./gradlew :feature:channel-page-ui:updateDebugScreenshotTestDefaultTestSuite`, every changed image looked at, `python3 scripts/scan_screenshot_tests.py`, and any emulator test that reads the strings.

## 5. Docs and checks

- [ ] 5.1 Dated notes for #60 in ADR 0012 and ADR 0010 (the queue split, the second kind of run, `run()`'s new cancel rule, the stop check leaving the app's downloads out, and that `runForApp` neither writes nor reads the backup marker, and BootReceiver's backup reads only the user's rows; ADR 0012's note says the request doesn't change, so KEEP stays and the "UPDATE once" rule doesn't apply); docs/architecture.md (downloads and cleanup, the overnight work, the tables); docs/testing.md (hand checks for the app's downloads); PRIVACY.md (the list of videos that had a download; "Network connections": the app also downloads videos by itself while charging on an unmetered network; "The download notification": the app's own downloads show no notification and no Task Manager entry). Verify: the reviewer's doc checks.
- [ ] 5.2 Hand check on emulator-5556 (slot from the coordinating session): subscribe, read the overnight work's job ID from `adb -s emulator-5556 shell dumpsys jobscheduler` (the job of io.github.dewfallapp/androidx.work.impl.background.systemjob.SystemJobService), force it with `adb -s emulator-5556 shell cmd jobscheduler run -f -u 0 io.github.dewfallapp <job ID>`, watch rows queue and download, tap a download mid-run and see it go first, unplug with `adb shell dumpsys battery unplug` and see the app's download stop and go on after `dumpsys battery reset`. Verify: notes in the PR, logs with no ID or title.
- [ ] 5.3 Full checks: `./gradlew spotlessCheck detekt lint test testDebugScreenshotTestDefaultTestSuite assembleDebug`, the DAO tests on Android 10, the emulator tests, and the pre-push gate.

## Workflow follow-up

- Run the reviewer, fix its "Must fix" findings, open the PR that closes #60, and archive this change with /opsx:archive as the last commit, then run the reviewer again.
