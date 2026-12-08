# Design

## Context

See proposal.md for the why. What exists today:

- `OvernightWorker` runs `overnightRun`: the check, the queueing, cleanup, then `AppDownloads.run()`, which `QueueAppDownloads` turns into `DownloadRunner.runForApp()`. The worker is a plain WorkManager job. It never calls `setForeground` (ADR 0012, "A plain job, with no notification").
- `DownloadRunner.runForApp(report: RunReport)` already takes a progress listener, which defaults to `NO_REPORT` ("nothing shows until #62"). `VideoDownloader` calls `report.progress` when a second has passed since its last report or when a range ends (VideoDownloader.kt:242), and once when a download finishes (line 265). `FormatWriter` ends a range every 10 MB (`RANGE_BYTES`, FormatWriter.kt:27), so on fast Wi-Fi the reports can come several times a second. The notice can't rely on them for its pace. A try that finds no room asks YouTube for links but writes nothing, so it reports nothing.
- `runForApp` runs in turns. Each turn holds the run lock and claims the app's rows one after another, newest first. A turn ends when no row waits, at a row that waits (for space, the network or after a failure on the phone), at a row that ends the night, or when a run of the user's waits for the lock. Then the turn gives the lock back, and `runForApp` waits for its next turn.
- `DownloadNotifications` builds the user's download notification, ID 2001, in the "Downloads" channel (low importance, so silent). `AndroidSpaceWaitNotifications` posts "Downloads paused", ID 2002, in the same channel, private on the lock screen with a public version. `AppScreens` in `:core:download`, which `:app` provides, gives the PendingIntent that opens the Downloads screen.
- `BackupNotice` already solves "don't bring back a notification the user swiped away" for the backup run, by checking the app's active notifications before each update.

## Goals / Non-Goals

**Goals:**

- One silent notification for the app's own run, as the downloads spec's new requirements say, with no change to how or when the run downloads.
- The overnight work stays a plain job, and its scheduling doesn't change, so #288 isn't touched.

**Non-Goals:**

- No change to the user's tapped downloads or their job notification.
- No total of bytes across the run's videos: a video's size is known only once its links are fetched, at its own turn.
- No notification during the check or cleanup.

## Decisions

### 1. A plain notification that the run posts, not a foreground worker

The run posts the notification through NotificationManager with its own ID, 2003. The worker doesn't call `setForeground`.

- Alternative: `setForeground` with a foreground service of type dataSync. Android 12 and later refuse a foreground service to an app in the background unless an exemption applies, and the battery exemption that #66 asks for is the user's choice. Android 15 also limits dataSync services to 6 hours a day. And ADR 0012 chose a plain job. A foreground service would also put the app in the Task Manager, which nothing asks for.
- Cost: a plain notification isn't tied to the process. If Android ends the process, the notification stays. Decision 5 handles that.
- A new ID, not 2001: the user's job owns 2001 through `setNotification`, and the two must not replace each other when the app's run gives way.

### 2. The runner tells the notice which video of how many, and when a turn ends

`runForApp` takes an `AppRunReport` instead of a `RunReport`: `RunReport.progress` plus `next(place, of)`, called after each claim, and `paused()`, called when a turn ends, however it ends, under NonCancellable. The count and `next` run with the claim, under NonCancellable, so a stop can't leave the claimed row DOWNLOADING before `downloadOne`, which puts a cancelled row back. The runner keeps, for one `runForApp` call and in memory only, the IDs of the videos it claimed. After a claim of video V:

- `before` = the claimed IDs other than V, so a video that went back to waiting when the turn gave way, and that the next turn claims again, isn't counted twice.
- `place` = `before.size + 1`.
- `of` = `before.size` + the count of the app's rows that wait or run now, which includes V, since the claim marked it as running.

A video that the run claimed and that then left the queue, because the user paused or removed it, or because it left the inbox after it went back to waiting, stays in the claimed IDs, so it counts as one of the run's ended videos, like one that finished or failed. A waiting video that the run never claimed and that leaves the queue lowers the total instead, as the spec's "A video that leaves the queue during the run" scenario says. AppRunReportTest checks both.

The count is a new query, `AppDownloadDao.countAppQueued()`: the rows with `by_app = 1` and a state of WAITING or DOWNLOADING. `AppDownloadQueue.countForApp()` exposes it. It runs once per claim, not once a second.

- Alternative: count the queue once at the run's start. A row that leaves the inbox during the run, or one that the user takes over, would then leave a wrong total, which the "A video that leaves the queue" scenario rules out.
- Alternative: let the notice count. It would need the queue and the claims, which only the runner sees.
- Edge: a video that went back to waiting when a turn gave way, and that a later turn doesn't claim first, is counted in `before` and in the query, so the total is one too high until that video is claimed. The app's rows are claimed newest first, and a video that went back keeps its place, so the next turn claims it first. Only a row of the app's that the user touched during the gap moves, and it becomes the user's, which the query leaves out. So this doesn't happen in practice, and if it did, the total would only be one too high for one video.

### 3. `OvernightProgress`: what shows, and when

A new class in `:core:download`, `OvernightProgress`, implements `AppRunReport` for one run of the overnight work. `QueueAppDownloads.run()` creates one through an injected factory, which holds the `ProgressShade` and the logger, and passes it to `runForApp`, so each run of the overnight work starts with no swipe recorded. It holds the place, the total, the last percent, and two flags: `posted` (it posted this turn and hasn't taken it away) and `swiped`.

- `next(place, of)`: records them and clears the percent. When it has posted in this turn, the notification still shows, and a second has passed since its last post, it updates it at once, with no percent and a bar with no end, so the shade shows "Video 4 of 6" while the links are fetched. Otherwise the next progress report posts it, under the same pace.
- `progress(p)`: posts at the run's first progress, and after that updates only when the text or the bar would change and at least one second has passed since its last post, on an injected `TimeSource`. A change that comes sooner is only recorded, and the next report after the second has passed posts the latest state. The downloader reports at least once a second while bytes come, so the shade is at most about a second behind. An update first checks that the notification is still among the app's active notifications. If it isn't, the user swiped it away, so it sets `swiped` and never posts again in this run.
- The swipe check counts only when at least one second has passed since the notice's last post. `NotificationManager.notify` hands the post to NotificationManagerService's handler, which adds it to the list that `getActiveNotifications` reads a few milliseconds later, so a check right after a post could miss it and hide the notification for the whole night. With the one-second pace, every check in `progress` is that late. A `paused()` right after a post that finds the notification gone waits out the rest of the second, at most a second, and checks again before it records a swipe, so a post that Android hasn't listed yet isn't taken for one, and a real swipe still counts.
- `paused()`: when it posted, it checks whether the notification still shows. If not, it sets `swiped`. Then it takes the notification away and clears `posted`. So a swipe just before the run gave way still counts.
- A post, a check or a removal that fails is logged with constant text and the run goes on, as `SpaceWaitNotice.show` does. Only the calls to Android sit in the try, and a CancellationException is never caught: the shade's calls aren't suspend functions, so none can come from them, and the notice's own suspend `progress` lets one through.

The notice talks to Android through a `ProgressShade` seam (post, is shown, cancel), so its rules are tested on the JVM with a fake, as `BackupNotice`'s are.

- Alternative: reuse `BackupNotice`. It knows only the percent, and it has no notion of a turn that takes the notification away and posts it again.

### 4. The notification itself

`AndroidProgressShade` builds it: the small icon `stat_sys_download`, the title "Downloading new videos", the text from a plural-free string "Video %1$d of %2$d, %3$d%%" or "Video %1$d of %2$d", `setProgress(100, percent, percent == null)`, the "Downloads" channel, `setOnlyAlertOnce(true)`, `CATEGORY_PROGRESS`, not ongoing, `VISIBILITY_PRIVATE` with a public version that holds only the title, and a content intent from `AppScreens.downloads`. The channel and its creation are shared with the other two.

- Not ongoing: below Android 14 an ongoing notification can't be swiped away, and a plain one left by an ended process would stay stuck. On Android 14 and later, a non-foreground ongoing notification can be swiped anyway.
- The text names counts only. The strings carry translator comments saying so.

### 5. A leftover notification goes at the process's start

`DewfallApplication.onCreate` calls `clear()` on a new injected class, `LeftoverProgress`, which cancels ID 2003 through the `ProgressShade` at once, on the main thread, and logs a failure. A cancel is one quick call to the system. `onCreate` runs before WorkManager can start the worker in the new process, so the cancel can't take away a notification of a run in this process.

- Alternative: leave it until the next run. That could be a whole day of a stale "Video 3 of 6, 45%".

### 6. Docs and the privacy exception

The count and the percent are new data in a notification, which the coordinating session accepted as a third exception to the user-data rule on December 8, 2026. AGENTS.md's user-data rule and openspec/config.yaml's context gain it, worded like the second. PRIVACY.md's "The download notification" section replaces "show no notification while they run" with what the notification shows and the lock-screen behavior, in the same true words as "Downloads paused": by default Android may show the whole notification on the lock screen; with sensitive content hidden, only "Downloading new videos"; a setting may hide silent notifications there; apps that read notifications can read it. ADR 0012 gets a dated note: the worker stays a plain job, the run posts a plain notification, ID 2003. ADR 0010 gets a dated note too: its line that Phase 7's onboarding decides whether to ask for the notification permission is settled by the coordinating session's permission answer of December 8, 2026, and the app never asks. docs/architecture.md's downloads section describes the notice.

## Risks / Trade-offs

- [The notification stays after Android ends the process] → Decision 5 takes it away at the next start. It is swipeable meanwhile.
- [The total is one too high in a rare case] → Decision 2's edge: it lasts until the video that went back to waiting is claimed again, which is the next claim, since it keeps its place at the head of the app's rows.
- [`activeNotifications` doesn't show a notification that Android rate-limited] → Updates come at most once a second, by the notice's own pace, under Android's limit of a few per second, and the first post is never shed (`BackupNotice`'s comment cites NotificationManagerService). An update that Android sheds leaves the earlier one showing, which still counts as shown.
- [A post on the download dispatcher blocks for a binder call] → Once a second at most, next to file writes that already block.
- [The user lets the app's run give way often] → Each turn takes the notification away and posts it again, which Android shows without a sound, because of the silent channel and `setOnlyAlertOnce`.

## Migration Plan

No data migration and no schema change: the new query reads the existing `downloads` table. Rollback is a revert.
