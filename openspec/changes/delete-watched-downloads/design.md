# Design

## Context

- A finished download is a `downloads` row in state DOWNLOADED. Its `updated_at` is when it finished, because no write changes a DOWNLOADED row after `finish` (DownloadDao's KDoc, a DAO test). Its files live in its own folder under the downloads root, which DownloadFiles knows. DownloadsRepository's `remove` deletes the row in a transaction, then the folder. The runner's sweep deletes, at the start of each run, every folder that no row names.
- `watch_state.watched_at` is when the video was first marked watched (`COALESCE` keeps the first time), and null when it isn't. `watch_state.updated_at` is the last save of the position or the last mark. Playback marks a video at 90 percent; only the video screen marks by hand.
- `kept_videos` holds one row per kept video (#65). #65's notes ask cleanup to read the marks inside its delete selection, so a mark is never read stale, and to treat an unreadable mark as no permission to delete.
- Small settings live in the Preferences DataStore `settings` (ADR 0013). DataStoreStorageLimitRepository shows the pattern: one read for the screens that falls back to the default, one for the engine that is null while the file can't be read, retried every 30 s.
- OvernightWorker's `overnightRun` runs the check (once a period), the queueing, then the app's downloads, every 12 hours while charging on an unmetered network. #61 is changing its retries in a parallel session.
- WatchProgress, a singleton in `:core:playback`, knows the player's current video (`current`), which PlaybackService sets at each item change and clears in `onDestroy`.
- The database stays at version 1 until the first release.

## Goals / Non-Goals

**Goals:**

- The rules of the cleanup spec, picked and deleted in one place in `:core:data`, which the overnight work and the "Right away" watcher call.
- The Cleanup card of the "Settings" frames.

**Non-Goals:**

- Telling the user that cleanup ran (#62).
- Subtitles (Phase 8), and Settings' other cards.
- Deleting unfinished downloads of watched videos. The overnight run already drops the app's own waiting rows that left the inbox, which watched videos do (`removeLeftInbox`), and the user's own unfinished downloads stay theirs.

## Decisions

### The model

`:core:model` gets `WatchedCleanup`, an enum of NEXT_NIGHT, RIGHT_AWAY, AFTER_A_WEEK and NEVER in the order the card shows, with `DEFAULT = NEXT_NIGHT`, and `CleanupSettings(watched: WatchedCleanup, clearUnwatched: Boolean)` with `DEFAULT = CleanupSettings(NEXT_NIGHT, false)`. A pure function in `:core:model`, `cleanupCutoffs(settings, now, nightRun: Boolean, overnight: Boolean)`, returns the two cutoffs the query takes. `isNightRun(localTime)`, another pure function, says whether a run's local time of day is at or after 18:00 and before 06:00. RoomCleanup computes it at the start of each run from the clock and the phone's time zone at that moment (`ZoneId.systemDefault()` through an injected provider, so tests fix it; Animal Sniffer checks `:core:model`'s java.time calls against minSdk 29):

| Setting | Overnight run | Right-away watcher |
|---|---|---|
| NEXT_NIGHT, a night run | watched at or before now − 3 h | none |
| NEXT_NIGHT, any other run | watched at or before now − 24 h | none |
| AFTER_A_WEEK | watched at or before now − 7 days | none |
| RIGHT_AWAY | watched at or before now | watched at or before now |
| NEVER | none | none |
| clearUnwatched on | finished and last touched at or before now − 14 days | none |

A cutoff of "none" is null. JVM tests check every cell.

- **Why 3 hours for "the next night" (answer 9):** ADR 0012's work runs every 12 hours counted from the last run, with no flex, so it usually starts soon after the phone is plugged in, such as at 23:00, not in the small hours. A 12-hour wait would keep a video watched at 15:00 through the whole next day. With 3 hours, a video watched in the day goes the night after, as the roadmap's "the following night's cleanup deletes it" says, and one watched just before plugging in stays a day, so a video never goes just after it ends.
- **Why only night runs use 3 hours (answer 11):** a daytime charge on unmetered Wi-Fi also runs the work, as ADR 0012 expects, and with 3 hours at any hour a video watched at 08:00 would go at noon the same day, against the label "The next night". A run at another hour uses 24 hours, so a phone that only ever charges in the day still cleans up, a day later. A time zone change between the mark and the run only moves which rule a run uses; the marks are instants. A calendar rule ("watched before today") would delete a video watched at 23:00 in a run at 01:00, and needs a time zone.
- **"Watched" for cleanup (answer 10)** means `watched_at` is set and not before the download's `requested_at`. A download asked for after the mark, a watched video downloaded again, counts as unwatched: the watched rules never delete it, and only the two-week switch can. Watching a video while its own download still runs still counts as watched, because the mark comes after the request. Edge case: `requested_at` moves when a paused or failed download goes on, so a download paused, then watched by streaming, then resumed, counts as asked for again and stays like a re-download.
- **"Haven't opened":** the switch's words come from the frames. The rule counts plays, saved positions and marks, which `watch_state.updated_at` records; opening a video starts its playback, so an opened video has one.
- **Why from the first mark:** `watched_at` keeps the first time, so a rewatch doesn't put deletion off, as ADR 0005 and docs/architecture.md's "Watch state" planned.

### Where the settings are stored

CleanupSettingsRepository in `:core:data`'s `cleanup` package, with DataStoreCleanupSettingsRepository, keeps two keys in the settings store:

- `delete_watched`, a String: `next_night`, `right_away`, `after_a_week` or `never`, fixed names, not the enum's `name`, so a rename in code can't change what a stored file means.
- `clear_unwatched`, a Boolean.

It has `settings: Flow<CleanupSettings>`, for the screen, with the defaults for a missing key, an unknown value or an IOException; `settingsForCleanup: Flow<CleanupSettings?>`, null for an IOException and also for an unknown stored value, because cleanup must not guess; `setWatched(choice)` and `setClearUnwatched(on)`, written in the `@ApplicationScope` scope and awaited, which log "Cleanup setting changed" with no value, and log a failed write as a warning without throwing. The read-with-retry part of DataStoreStorageLimitRepository moves to a shared internal function in the `settings` package, so both repositories read the same way; the storage limit's tests stay as they are and still pass.

### Picking and deleting in one transaction

CleanupDao, a DAO of its own over the `downloads` table as AppDownloadDao and DownloadFolderDao are, so DownloadDao stays within detekt's limit on functions, gets:

- `cleanupCandidates(watchedBefore: Instant?, unwatchedBefore: Instant?, held: String?)`, one SELECT of DOWNLOADED rows LEFT JOINed with `watch_state`, with `video_id NOT IN (SELECT video_id FROM kept_videos)`, `(:held IS NULL OR video_id <> :held)`, and either `watched_at >= downloads.requested_at AND watched_at <= :watchedBefore`, or `(watched_at IS NULL OR watched_at < downloads.requested_at) AND downloads.updated_at <= :unwatchedBefore AND (watch_state.updated_at IS NULL OR watch_state.updated_at <= :unwatchedBefore)`. A null cutoff turns its side off.
- `@Transaction removeForCleanup(...)`, which runs that SELECT, deletes the rows it returns by ID, and, when it deleted at least one, ends #310's wait for space in the same transaction, as `remove` does, and returns them. Agreed with #310's session on December 7, 2026: whoever merges second adds it. #310 names it `endSpaceWait()` in DownloadDao, which deletes the `space_wait` row and nulls every `space_wait_bytes`, so CleanupDao runs the same two statements. It is one transaction so that a Keep, an unmark or a new download that lands in between is either before the whole transaction or after it.
- `watchedFinishedIds(): Flow<List<String>>`, the IDs of DOWNLOADED, not kept rows watched at or after their `requested_at`, for the watcher below.

RoomCleanup in `:core:data` implements `Cleanup` with `runOvernight(): Int` and `runRightAway(): Int`. Each reads `settingsForCleanup.first()` and returns 0 for null, reads the held video, takes the cutoffs, calls `removeForCleanup` and deletes each returned row's folder through DownloadFiles on the files dispatcher, in NonCancellable, and logs "Cleanup deleted downloads" with only the count when it is above 0. One Mutex keeps the two from running at once. Any exception from the database propagates to the caller, which logs it; nothing is deleted then. A folder whose delete fails, or a process that ends after the transaction, leaves a folder that no row names, which the runner's sweep deletes at the start of its next run, as it already does.

- **Why not reuse `remove` per row:** reading candidates first and removing them one by one would read the Keep marks outside the delete, which #65's notes warn against.
- **No schema change:** every rule reads columns that exist.

### The video the player holds

`:core:data` gets an interface `HeldVideo { val video: StateFlow<VideoId?> }`, which `:core:playback` binds to WatchProgress, the same way `:core:download` binds DownloadScheduler. WatchProgress sets it in `itemChanged`, so it is the player's current video while the service lives and null after `onDestroy`. Stopping from the mini player clears the player's items, which reaches `itemChanged(null)`. A JVM test in `:core:playback` checks it follows `itemChanged`.

### The overnight hook

`overnightRun` gets a `cleanup: Cleanup`. Its first line, before the check, is `val night = cleanup.startNight(runStart)`, which records the night's reference as the next section says and returns it, or null when the file failed; it throws only a cancel. Then, between the check step and the downloads, `runCleanup(cleanup, night, log)` calls `runOvernight(night)`, which deletes nothing for a null `night`. `runCleanup` logs "Cleanup failed" with the error for any exception but a cancel, which it throws on, and the downloads run either way. OvernightWorker and DownloadWorkerFactory pass it. It runs in every run, not once a period, because it is cheap and a run that frees space helps the downloads after it, such as one whose video the player held before. The change to OvernightWork.kt is these few lines. Agreed with #61's session on December 7, 2026: in #61's reshaped `overnightRun`, `startNight` is its first line and `runCleanup` sits between the check line and `runDownloads`; #61's tries run the whole of `overnightRun` again, so cleanup runs at each try, which is cheap, and the night's reference below keeps a try from deleting more than the night's first run would have; a cleanup failure asks for no try; whoever merges second rebases.

### The night's reference time

ADR 0012 says WorkManager runs a stopped job again at once in the same period, and a night of many downloads takes many runs; #61 adds tries. Counting each run from its own start would let a run at 00:30 delete a video watched at 21:00 that the 23:00 run kept. Counting from the period's first run instead would let a daytime run stopped at 12:30 make the 23:00 run a day run, keeping a video watched at 15:00 (the fourth plan check). So the reference follows the night window, not the period:

- A run's own local time decides whether it is a night run: at or after 18:00 and before 06:00, in the phone's time zone at the run.
- A day run counts back from its own start, with 24 hours, and doesn't touch the file.
- A night run belongs to the night that starts at 18:00 on the local date of (its start − 18 h), the night's key. CleanupNight, in `:core:data`, keeps the start of the night's first night run in milliseconds in the file `cleanup-night` in noBackupFilesDir, as FileCheckEnded keeps `overnight-check-ended`. It holds no user data. A stored time with the same key, not after the run's start, is the reference; otherwise the run's own start is, and it is written. `startNight` does this at the very start of `overnightRun`, before the check and before the settings are read, so a first night run that is stopped during its check, or that finds the settings unreadable, still marks when the night began. A missing file, as on the first night ever, means no stored time, not a failure. The key subtracts 18 hours from the local date-time, not from the instant, so a night with a daylight-saving change gets the right key.
- The reference is the "now" of every cutoff of that run: 3 hours for "The next night", 7 days, and 14 days.
- A file that exists but can't be read, or can't be written, makes that night run delete nothing and log "Cleanup night not read" or "Cleanup night not written", as the spec's "A night's start that can't be kept" asks. The downloads still run. A run that couldn't read the file writes the earliest start the night can have, 18:00 local on its key's date and never after the run's start, so the night's next run counts from a time no later than its first run's and deletes no more than that run would have. A known risk: after a failed write the file still holds an older night, so the night's next run records its own start; only a full or failing disk fails the write. Two faults in a row, a failed read and then a failed save of 18:00, leave the file as it was. When the failing run was a later run of the night, the file still holds the first run's start, and the next run counts from it. When it was the night's first run, the file holds an older night, so the next run records its own start, as after a failed save, and can delete a video that the first run would have kept; the spec's "A night's start that can't be kept" allows it, as answer 20 accepted. A next run whose read fails again deletes nothing.
- "Right away" doesn't use it: it counts from the moment it runs.

The key and the reference are pure functions in `:core:model` (`nightKey`, `nightReference(stored, start, zone)`), with JVM tests: a second night run at 00:30 and at 05:59 uses the 23:00 start and keeps a video the first kept; a night run the next evening sets a new reference; a day run uses its own time and leaves the file; the daytime run stopped at 12:30 then a 23:00 run that deletes a video watched at 15:00; a stored time after the run's start is replaced; a time zone change, which only changes the key's local date; and nights with the spring and autumn daylight-saving changes in Europe/London. CleanupNight's tests check that a missing file is no stored time, and RoomCleanup's that a failed read or write deletes nothing. `overnightRun`'s tests check that `startNight` runs before the check, also when the check is cancelled, and that a run cancelled during its check followed by a later run keeps a video the first run's time would keep.

### The "Right away" watcher

RightAwayCleanup in `:core:data`, started once from DewfallApplication's `onCreate` in the app-wide scope, collects `settingsForCleanup` and, through `flatMapLatest`, only while the choice is RIGHT_AWAY, `combine(held.video, watchedFinishedIds())`, so the database is read only while "Right away" is chosen. When any ID differs from the held video, it calls `runRightAway()`, with `collectLatest`. Room's Flow runs the query again after each write to `downloads`, `watch_state` or `kept_videos`, and `distinctUntilChanged` drops the progress writes' repeats. A Flow that throws, or a `runRightAway()` that throws inside `collectLatest`, which the same `retryWhen` catches, is logged once and collected again after 30 s, then after each next wait doubled up to 30 minutes, and the wait starts again at 30 s after a read succeeds. DewfallTestApplication doesn't start it; the emulator test that needs it starts it itself.

- **Why outside the overnight job:** "Right away" means right away. It only deletes local files and rows, sends nothing, and runs only while the app's process runs, which a mark always needs. ADR 0005's note records that this bends "Cleanup still runs only in the overnight job".
- **Why wait for the player:** a deleted file stays readable through an open handle, but Media3 opens the file again on a seek, which then fails with "This video stopped playing." (docs/architecture.md, "Downloaded files that go away"). Waiting until the player lets go avoids that.

### The Settings screen

SettingsState gets `cleanup: CleanupSettings?`, null until read. SettingsIntent gets `CleanupRead(settings)`, `ChooseWatched(choice)` and `SetClearUnwatched(on)`. The reducer only stores the read; a choice or a toggle changes no state, the ViewModel writes it, and the card shows the new value when the phone answers, so a failed write leaves it as the phone holds it, as the limit does. The reducer ignores a choice while `cleanup` is null.

The card follows the "Settings" frames: the section title in the same style as "Overnight downloads", "Delete watched videos" in the row title style with heading semantics, then four rows of Material 3 RadioButton and label inside `Modifier.selectableGroup()`, each row `selectable(role = Role.RadioButton)` with the button's `onClick` null, then the switch row, `toggleable(role = Role.Switch)` with the Switch's `onCheckedChange` null, so each row is one item for a screen reader. No Dewfall component exists for these, so they use Material 3's own with MaterialTheme's colors. Strings go in `:feature:settings-ui`'s resources.

### ADR 0005

A dated note: the four timings and the switch as built, "The next night" as 3 hours in a run between 18:00 and 06:00 local time and 24 hours in any other run, a watched video downloaded again left to the two-week switch, a download that was watched by streaming while it ran deleted under "Right away" as soon as it finishes, the night's later runs counting from its first, "Right away" running outside the overnight job once the player lets go, Android stopping the player of a paused video counting as letting go, the video in the player and a kept video never deleted, nothing deleted while anything can't be read, and the known risk below.

## Risks / Trade-offs

- **A damaged settings file means the defaults.** ADR 0013's corruption handler replaces a file it can't parse with empty settings, so a user who chose "Never" would get "The next night" again, and watched downloads would go the next night. Kept videos stay. The risk is rare, and a separate handler for cleanup would need a second store. The approval question names it.
- **"Right away" waits for the mini player.** A minimized video that is never closed keeps its file until another video opens or the app's process ends. That is the cost of never breaking playback.
- **Android stopping the player of a paused video (answer 15).** The player spec lets Android stop the player of a video paused in the background: the mini player goes away, and a video screen waits at its position. HeldVideo turns null in `onDestroy`, so under "Right away" such a download is deleted, and the next play streams, or fails offline. The overnight rules treat it the same way. The coordinating session accepted it because "Right away" is opt-in and the video is past 90 percent; the spec names it, and ADR 0005's note says so. Keeping a hold for an open video screen would also have to survive process death, which a hold in memory can't.
- **A video opened and closed before any save.** The two-week rule counts "opened" from `watch_state.updated_at`. The hand check opens a downloaded video for a few seconds and closes it, and checks that it has a watch state; if it has none, the pull request says so and a follow-up issue is drafted.
- **The player's first moment.** Between PlaybackService finding a download's files and `itemChanged`, the video isn't held yet, so a cleanup that runs in that moment can delete the files the player is about to open. The outcome is the existing one of docs/architecture.md's "Downloaded files that go away": "This video stopped playing.", and "Try again" streams. The window is a few milliseconds, and only a video already due for deletion can fall in it.
- **A stored value this version doesn't know**, which only a downgrade can leave: the screen shows "The next night" marked, while cleanup counts it as unreadable and deletes nothing until the user chooses again.
- **A clock that jumps** forward deletes sooner, and backward later. Times in the future count as not yet due.
- **#61 in the same file.** A merge conflict in `overnightRun` is possible; the hook is small, and whoever merges second rebases.

## Testing

- `:core:model`: `cleanupCutoffs` for every setting, both callers, and the edges (exactly 3 h, 24 h, 7 days, 14 days), and `isNightRun` at 17:59, 18:00, 05:59 and 06:00.
- `:core:data`: the repository on a DataStore in a temporary file (defaults, each value, unknown value, corrupt file, failed read gives null to cleanup, a write that outlives its caller); RoomCleanup with a fake CleanupDao and a fake HeldVideo (null settings deletes nothing, the held video is passed, folders deleted for returned rows only, a throwing DAO deletes no folder, the count logged); RightAwayCleanup with fakes (runs only for RIGHT_AWAY, again when the held video changes, not for the held video alone).
- `:core:database` DAO tests on an emulator, Android 10 and 17: each rule's selection, kept rows left out, the held video left out, unfinished rows left out, exact cutoffs, a watched video downloaded again (mark before `requested_at`) left by the watched rules and cleared by the two-week rule, a mark during the download counted as watched, and `removeForCleanup` deleting exactly what it returns.
- `:core:download`: `overnightRun` calls cleanup before the downloads, and runs the downloads when cleanup throws.
- `:feature:settings-logic` and `-ui`: reducer tests for every intent in every state, ViewModel tests, previews and screenshot tests of the card before the read, with each choice, and with the switch on, in light, dark, large font and dynamic color.
- An emulator test: with "Right away", a watched downloaded video leaves the Downloads screen once the player lets go; and a hand check of the card with TalkBack's merged nodes.
