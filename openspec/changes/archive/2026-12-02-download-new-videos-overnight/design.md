# Design

## Context

- The overnight work exists (#59, [ADR 0012](../../../../docs/adr/0012-overnight-work.md)): one periodic unique WorkManager work, `overnight`, every 12 hours from the end of a run, with `NetworkType.UNMETERED` and `setRequiresCharging(true)`. OvernightWorker in `:core:download` runs UploadsChecker's `runInBackground()` and always returns success. ADR 0012 planned that #60 runs the download runner in the same worker after the check.
- The download engine ([ADR 0010](../../../../docs/adr/0010-download-engine.md) and its notes) runs the `downloads` table's queue with DownloadRunner, one video at a time, under DownloadRunState's `runLock`. Its schedulers are the user's: job 54 (a UIDT job) and backups 55 and 56 on Android 14 and later, DownloadWorker below, BootReceiver's `resumeAfterBoot`, and the check alarm of #299. QueueScheduler's `startNow` and `resumeAfterBoot`, and the check alarm, decide whether "a download waits" from `queuedStates()`. RunPhase (IDLE, SCHEDULED, RUNNING) and `askedDuringRun` track the user's runs in the process. DownloadsAfterStop pauses every WAITING and DOWNLOADING row after a stop by the user.
- AGENTS.md: work the app starts by itself runs only on unmetered networks while charging, and a tapped download runs at once on any connection. So no scheduler of the user's may ever start a download that the app queued, and the app's run must never hold back the user's.
- The inbox's videos are VideoDao's `inboxVideos(kind)`: unwatched videos of subscribed channels that can be watched from start to end and that are new or were started since subscribing.

## Goals / Non-Goals

**Goals:**

- The app's downloads share the table, the runner, the writer, the thumbnail and the Downloads screen with the user's, so they look and play like any download.
- No path of the user's schedulers can start an app's download on a metered network or while not charging.
- A tap, or a user's download that goes on by itself, never waits for a whole run of the app's.
- A long night takes many runs, and each run after the first goes straight to the downloads.

**Non-Goals:**

- WorkManager's jobless race, which can leave the overnight work running with no JobScheduler job after its process restarts, so that a second end of the process leaves the app's downloads until the next start of the process. It is #288's, which this change narrows to that race: the swipe it also names stops pausing anything here, see "A stop by the user doesn't pause the app's downloads". When #288 fixes the race, its change removes the background-sync requirement "A second end of the process can hold the app's downloads until #288", whose sentence reads "After WorkManager's race at a new process's start, which #288 fixes, a second end of the app's process during that run MAY leave the app's downloads until the app's process next starts."
- Retries (#61): the 12-hour wait after a download of the app's sees its connection drop first, and after YouTube blocks it, is the case #61's retries should fix.
- Three more screens with the interim inbox words, #311.
- A notification (#62), the storage limit (#63), the "Queued for tonight" and "Missed last night" row states and the morning's offer (#67), WorkManager's test helpers (#69).
- A per-channel setting for overnight downloads. Nothing in the roadmap or the design asks for one.

## Decisions

### Which videos: the inbox's, once

The app queues exactly what the inbox shows, by the same SQL as `inboxVideos(VIDEO)`, less the videos that are in `download_history`. The inbox is the user's list of what to watch, so its videos are the ones worth having offline; a new subscription or a Takeout import brings each channel's 2 latest videos, which matches the design's first-run inbox, "every video queued for tonight" ([docs/design/screens.md](../../../../docs/design/screens.md)), and answers the design brief's open question "How far back the first overnight run reaches after an import".

- **`download_history`**, a new table with one column, `video_id`, the primary key. DownloadDao's `request`, the one insert of a download row, and the app's queueing write it in the same transaction as the row. Nothing deletes from it, and nothing prunes it before the first release. Phase 7's export and import task, #68, decides whether it goes in the export. It holds YouTube video IDs, user data that stays on the phone and only grows; PRIVACY.md names it.
- Not chosen: only videos published after subscribing, which would leave an import's inbox without offline videos, against the design. A flag in `videos`, which a save of uploads rewrites. Remembering only the app's own picks, which would download again a video the user had downloaded and removed.
- **Newest first.** The app's claim reads `ORDER BY published_at DESC, requested_at, rowid` over all of the app's waiting rows, whichever night queued them, so a new upload never waits behind an import's backlog. SQLite sorts NULL below every value, so a video with no publish time goes last. The user's claim keeps `ORDER BY requested_at, rowid`. The freshest videos are ready first when the night is short, and #63's limit then stops at the oldest.

- **One SQL for the inbox.** The inbox's query, the queueing and the removal share the inbox's selection as one `const val` in VideoDao, so the three can't drift apart.
- **Rows that leave the inbox.** Before each claim, `runForApp` deletes the app's own WAITING rows whose video isn't among the inbox's videos and isn't in `kept_videos`, in one statement under the run lock, and logs the count; their `download_history` rows stay, so the app never queues them again. The run's folder cleanup, which already runs under the lock before the first claim, and again after a removal, deletes their folders, as after a user's remove. PAUSED and FAILED rows of the app's stay: the user touched those, or they say why they failed. This doesn't bend [ADR 0005](../../../../docs/adr/0005-download-deletion-rules.md)'s rule that the app doesn't delete unwatched videos to make room: a WAITING row of the app's holds at most partial bytes that the app fetched by itself, for a video that is no longer in the user's inbox, so removing it deletes nothing the user chose to keep, and it never happens to make room. A video the user keeps is left out of the removal, so a kept video that left the inbox still downloads, as ADR 0005's "cleanup never deletes it" asks.
- **Folders.** The app's rows get their folder names from FolderNames in Kotlin, a random UUID each, as a user's row does, never from SQL or the video's ID, so the queueing reads the inbox's videos, builds the rows in Kotlin and inserts them with their history rows in one transaction.
- **The Downloads screen's order.** DownloadDao's `downloads()` orders `by_app, CASE WHEN by_app = 1 THEN published_at END DESC, requested_at, rowid`, so "Downloading" lists the user's rows in the order asked, then the app's in the order they run, newest first, as the downloads spec's MODIFIED "The Downloads screen lists every download" says. "On this phone" keeps its own order, by when each finished, which the reducer sorts.

### Who asked: a `by_app` column

`downloads` gets `by_app INTEGER NOT NULL DEFAULT 0`. The database stays at version 1, so the build rewrites its schema JSON and no migration is needed.

- The user's queries read only `by_app = 0`: the claim of a user's run, `queuedStates()` behind `hasQueued()` (startNow, resumeAfterBoot, the check alarm). So no scheduler of the user's ever starts for, or claims, an app's row.
- The app's run claims only `by_app = 1` rows.
- `requeue`, the write behind going on with a paused download and trying a failed one again, sets `by_app = 0`, so the row becomes the user's, as the spec says.
- `pause`, the user's pause of one row, covers both kinds. `pauseQueued`, a Stop's pause, reads only `by_app = 0`, as the next section says.
- QueueScheduler's reset outside the run lock, in `scheduleWaiting`, resets only the user's rows while an app's run is active in the process, so it never takes the app's running row; otherwise it resets both, so an app's row that an ended process left DOWNLOADING doesn't say "Downloading" until the next night. The runner's own reset, under the run lock, resets both, as no other run can hold the lock then.
- DownloadsAfterStop's `hasDownloading()` is built on `queuedStates()`, so it reads only the user's rows too, which the next section needs. DownloadQueueTest and the DAO tests cover both.
- Not chosen: a separate table for the app's queue, which would need its own progress, folder and thumbnail handling and a second Downloads screen source.

### A stop by the user doesn't pause the app's downloads

DownloadsAfterStop pauses the queue at a process's start when the last exit was REASON_USER_REQUESTED and a download of the user's was running, from a DOWNLOADING row or the run record. On Android 14 and later it can't tell a swipe of a plain job's process from Force stop (ADR 0010's notes for #269 and #281, and #288). The app's run is such a plain job on every version, so a swipe at night would pause, and every waiting row of the app's would then stay paused for good, because the app never restarts a paused row.

So the app's downloads stay out of the stop check altogether, as the background-sync spec says:

- `runForApp` writes no run record, and `hasDownloading()` reads only the user's rows, so an exit during an app's run never pauses.
- `pauseQueued` pauses only the user's rows, so a Stop during a user's run leaves the app's waiting rows for the next night.
- `runForApp` takes no `stoppedByUser`: a stop by the user ends its run like any stop, with the row back to WAITING and its bytes.
- Force stop still stops the app's downloads: Android cancels every job of a force-stopped app, WorkManager's included, and runs none until the user opens the app; WorkManager then schedules its work again (ForceStopRunnable, ADR 0010's note for #281), and the app's downloads go on the next time the conditions hold. The app's downloads run in a plain job with no notification, so Android's Task Manager doesn't list them and its Stop can't target them.
- Not chosen: telling a swipe from a Stop for the app's run, by an exit description on Android 14 and later or a marker plus a job check, as #288 lists. The description isn't promised stable, and WorkManager cancels and schedules its jobs again after any REASON_USER_REQUESTED exit, so a job check races it. Pausing the app's rows on a Stop buys nothing the user needs: the app's downloads already wait for the charger and an unmetered network.

### The app's run yields to the user's

DownloadRunner gains `runForApp()`. It shares the stop check, the run lock, `downloadOne`, the folder cleanup and the reset with `run()`, but not RunPhase or the run record: phase and `askedDuringRun` stay the user's, so QueueScheduler's logic for the user's runs doesn't change.

- DownloadRunState gains `userRunsWaiting`, a StateFlow of how many of the user's runs wait for the run lock or hold it. `run()` raises it before it takes the lock and lowers it once its run ends, also when it is cancelled while it waits.
- `runForApp` takes the lock only while no user's run waits; before each claim it checks again; and while a download runs, it watches `userRunsWaiting > 0` beside the pause and folder watches. When a user's run comes, the app's attempt is cancelled, its row goes back to WAITING with its bytes and tries, and the app's run gives up the lock and waits for `userRunsWaiting == 0` before it takes it again. kotlinx's Mutex is fair: its `lock` says "suspended callers are resumed in first-in-first-out order" ([Mutex.lock](https://kotlinlang.org/api/kotlinx.coroutines/kotlinx-coroutines-core/kotlinx.coroutines.sync/-mutex/lock.html), checked on December 2, 2026), so the waiting user's run gets the lock first anyway.
- So a tap at night starts job 54 or the worker as today: QueueScheduler sees phase IDLE, schedules the run, and the run takes the lock within one buffer of the app's download.
- A user's run that is cancelled while it waits for the lock waits again for it, under NonCancellable, only when the stop was the user's, and `userRunsWaiting` stays raised during that wait, so the app's run yields to it, so its pause can't cross a later claim; otherwise it leaves at once. Today it always waits, which an app's run holding the lock for hours would turn into a stuck SCHEDULED phase.
- `runForApp` returns DONE when no app's row waits, RETRY when its download waits for a connection or for YouTube, or fails with NO_SPACE: a full phone would fail every later row the same way, each after a links call, and the app never queues a failed row again, so each would need the user's tap. It reads the failure from the row after the attempt. #63's WAIT_FOR_SPACE ends it the same way.
- It sets `appRunActive` under `runState.mutex` before its first claim, and clears it under the mutex after its last row write, so `scheduleWaiting`'s reset can never cross a claim or a write of the app's. Task 3.3's test covers both ends.
- Not chosen: the app's run claiming the user's rows too, user's first. A tap during it would then download in a plain job, with no notification, no Task Manager entry and no backup, and a process that ends would leave the user's download to the app's constraints.

### The overnight worker: check once a night, then download

OvernightWorker's run becomes:

1. Unless its own check and queueing ended less than 12 hours ago, run the check as today. A check stopped midway resumes from its progress file, as ADR 0012 says.
2. Only in a run whose check ran and ended, however it ended, except by a stop (a check that throws counts as ended, as `overnightRun` logs it and goes on today), including a run whose `runInBackground()` waited for a check the user started, which the background-sync spec counts as the app's own: queue the inbox's videos that never had a download, in one transaction, log the count, and write the time into `overnight-check-ended` in noBackupFilesDir. Both run under NonCancellable, so a stop can't fall between them. A run that skipped the check queues nothing, so a video that the user's daytime check found waits for the app's next check, as the spec's "A morning charge after a stopped night" says.
3. `runForApp()`.
4. Return success, whatever the outcome, so the next period starts 12 hours later. A cancel is thrown on, so WorkManager runs the work again when the conditions hold, and the next run skips to step 3.

- **Why the file.** JobScheduler gives a plain job "a general execution time of 10 minutes" ([JobInfo.PRIORITY_DEFAULT](https://developer.android.com/reference/android/app/job/JobInfo#PRIORITY_DEFAULT)), and from Android 12 jobs "may continue running longer than 10 minutes" when the system isn't busy ([JobScheduler](https://developer.android.com/reference/android/app/job/JobScheduler), both checked on December 2, 2026). When it stops the job, WorkManager runs it again at once in the same period. A check of several hundred channels can take 10 minutes, so without the file each run would spend its time on the check. 12 hours is the period: a new period starts 12 hours or more after a successful run, which came after its check, so a check that ended less than 12 hours ago belongs to this period. A time in the future, after a clock change, counts as no check. A read or write that fails counts as no check, and costs one more check and queueing, which adds no video twice.
- **A lost connection.** Leaving an unmetered network can end the run two ways: WorkManager stops the worker because its constraint ended, and the work runs again when the conditions hold; or the writer sees the connection drop first, DownloadOutcomes turns it into RETRY, and the worker returns success, which starts a new period. Which comes first isn't settled, so the spec says both. #61's retries replace the second with a retry of the work.
- **Why after any outcome.** A failed check waits for the next period, as the spec says, but what it saved is in the inbox, and rows from an earlier night may still download. A download that can't reach YouTube ends the run as RETRY at once.
- **When a run after a stop starts.** WorkManager adds its backoff to the work's last enqueue time, `min(30 s * 2^(attempts - 1), 5 h)` (WorkSpec.calculateNextRunTime in [WorkSpec.kt](https://github.com/androidx/androidx/blob/androidx-main/work/work-runtime/src/main/java/androidx/work/impl/model/WorkSpec.kt)). In a later period that time is 12 hours or more ago, so each run after a stop starts at once. In the first period after the work was enqueued, it is the enqueue time, so after about 10 stopped runs soon after install a run can wait an hour or more.
- The request doesn't change, so the schedule stays KEEP, with no UPDATE.
- DownloadWorkerFactory passes the runner, the queue and the check file to OvernightWorker.

### The channel page's words

`channel_page_subscribed_body` and `channel_page_not_subscribed_body` take the SubscriptionCard README's words, as #47's plan and its comment on #60 asked. The unsubscribe dialog keeps "Its new videos stop showing in your inbox." because the design's "Videos you've already downloaded stay until cleanup." needs cleanup, #64.

## Risks / Trade-offs

- [A Stop or Force stop no longer pauses the app's downloads, unlike the user's] → The spec says so; Force stop still stops them until the app is opened, because Android runs no job of a force-stopped app.
- [A plain job can end after about 10 minutes, so a night of many long videos takes many runs, each with a restart of a 10 MiB range] → The run goes straight to its downloads after the first, and the writer loses at most one range.
- [An import queues 2 videos for every channel, which can be many gigabytes] → The storage limit, #63, stops downloading at the limit; until then, the phone's own free space check fails the download with "Not enough space on this phone".
- [`download_history` grows by one row per download, never pruned] → A few bytes per video; #68 decides whether the export carries it.
- [The user can't start one of the app's waiting downloads at once from the inbox or the video screen, whose chip says "Waiting to download" and isn't clickable] → Pausing and going on from the Downloads screen does it today; #67 adds the design's "Download now".
- [Until #63 lands, a full phone fails one of the app's downloads each night with NO_SPACE, and the app never queues a failed row again] → The run ends at that failure, so only one row a night fails; #63's limit stops before the phone is full.
- [Standby buckets] → Their job limits don't apply while the phone charges, except the restricted bucket: from Android 13, an app the user hasn't opened for 8 days runs its jobs once a day in a 10-minute session, even while charging ([App Standby Buckets](https://developer.android.com/topic/performance/appstandby), checked on December 2, 2026). #66's battery step covers it.
- [WorkManager's jobless race after a process ends] → The overnight work then runs again only at the next start of the process, as ADR 0012 says; #288.

## Migration Plan

None: the database stays at version 1, and the overnight work's request is unchanged. Installs with this change start queueing at their next overnight run.
