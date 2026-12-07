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

`:core:model` gets `WatchedCleanup`, an enum of NEXT_NIGHT, RIGHT_AWAY, AFTER_A_WEEK and NEVER in the order the card shows, with `DEFAULT = NEXT_NIGHT`, and `CleanupSettings(watched: WatchedCleanup, clearUnwatched: Boolean)` with `DEFAULT = CleanupSettings(NEXT_NIGHT, false)`. A pure function in `:core:model`, `cleanupCutoffs(settings, now, overnight: Boolean)`, returns the two cutoffs the query takes:

| Setting | Overnight run | Right-away watcher |
|---|---|---|
| NEXT_NIGHT | watched at or before now − 12 h | none |
| AFTER_A_WEEK | watched at or before now − 7 days | none |
| RIGHT_AWAY | watched at or before now | watched at or before now |
| NEVER | none | none |
| clearUnwatched on | finished and last touched at or before now − 14 days | none |

A cutoff of "none" is null. JVM tests check every cell.

- **Why 12 hours for "the next night":** the overnight work runs every 12 hours whenever the phone charges on an unmetered network, so a calendar rule ("watched before today") would delete a video watched at 23:00 in a run at 01:00. 12 hours means a video watched in the day is gone by morning, and one watched late stays through the next day, which is the "day to rewatch" that ADR 0005 gives. It needs no time zone.
- **Why from the first mark:** `watched_at` keeps the first time, so a rewatch doesn't put deletion off, as ADR 0005 and docs/architecture.md's "Watch state" planned.

### Where the settings are stored

CleanupSettingsRepository in `:core:data`'s `cleanup` package, with DataStoreCleanupSettingsRepository, keeps two keys in the settings store:

- `delete_watched`, a String: `next_night`, `right_away`, `after_a_week` or `never`, fixed names, not the enum's `name`, so a rename in code can't change what a stored file means.
- `clear_unwatched`, a Boolean.

It has `settings: Flow<CleanupSettings>`, for the screen, with the defaults for a missing key, an unknown value or an IOException; `settingsForCleanup: Flow<CleanupSettings?>`, null for an IOException and also for an unknown stored value, because cleanup must not guess; `setWatched(choice)` and `setClearUnwatched(on)`, written in the `@ApplicationScope` scope and awaited, which log "Cleanup setting changed" with no value, and log a failed write as a warning without throwing. The read-with-retry part of DataStoreStorageLimitRepository moves to a shared internal function in the `settings` package, so both repositories read the same way; the storage limit's tests stay as they are and still pass.

### Picking and deleting in one transaction

DownloadDao gets:

- `cleanupCandidates(watchedBefore: Instant?, unwatchedBefore: Instant?, held: String?)`, one SELECT of DOWNLOADED rows LEFT JOINed with `watch_state`, with `video_id NOT IN (SELECT video_id FROM kept_videos)`, `(:held IS NULL OR video_id <> :held)`, and either `watched_at <= :watchedBefore`, or `watched_at IS NULL AND downloads.updated_at <= :unwatchedBefore AND (watch_state.updated_at IS NULL OR watch_state.updated_at <= :unwatchedBefore)`. A null cutoff turns its side off.
- `@Transaction removeForCleanup(...)`, which runs that SELECT and deletes the rows it returns by ID, and returns them, so a Keep, an unmark or a new download that lands in between is either before the whole transaction or after it.
- `watchedFinishedIds(): Flow<List<String>>`, the IDs of DOWNLOADED, watched, not kept rows, for the watcher below.

RoomCleanup in `:core:data` implements `Cleanup` with `runOvernight(): Int` and `runRightAway(): Int`. Each reads `settingsForCleanup.first()` and returns 0 for null, reads the held video, takes the cutoffs, calls `removeForCleanup` and deletes each returned row's folder through DownloadFiles on the files dispatcher, in NonCancellable, and logs "Cleanup deleted downloads" with only the count when it is above 0. One Mutex keeps the two from running at once. Any exception from the database propagates to the caller, which logs it; nothing is deleted then. A folder whose delete fails, or a process that ends after the transaction, leaves a folder that no row names, which the runner's sweep deletes at the start of its next run, as it already does.

- **Why not reuse `remove` per row:** reading candidates first and removing them one by one would read the Keep marks outside the delete, which #65's notes warn against.
- **No schema change:** every rule reads columns that exist.

### The video the player holds

`:core:data` gets an interface `HeldVideo { val video: StateFlow<VideoId?> }`, which `:core:playback` binds to WatchProgress, the same way `:core:download` binds DownloadScheduler. WatchProgress sets it in `itemChanged`, so it is the player's current video while the service lives and null after `onDestroy`. Stopping from the mini player clears the player's items, which reaches `itemChanged(null)`. A JVM test in `:core:playback` checks it follows `itemChanged`.

### The overnight hook

`overnightRun` gets a `cleanup: Cleanup` and calls it between the check step and the downloads: `runCleanup` logs "Cleanup failed" with the error for any exception but a cancel, which it throws on, and the downloads run either way. OvernightWorker and DownloadWorkerFactory pass it. It runs in every run, not once a period, because it is cheap and a run that frees space helps the downloads after it. The change to OvernightWork.kt is these few lines, and I tell #61's session before I push it.

### The "Right away" watcher

RightAwayCleanup in `:core:data`, started once from DewfallApplication's `onCreate` in the app-wide scope, collects `combine(settingsForCleanup, held.video, watchedFinishedIds())`. When the choice is RIGHT_AWAY and any ID differs from the held video, it calls `runRightAway()`, with `collectLatest`. Room's Flow runs the query again after each write to `downloads`, `watch_state` or `kept_videos`, and `distinctUntilChanged` drops the progress writes' repeats. A Flow that throws is logged once and collected again after 30 s, as the settings reads are. DewfallTestApplication doesn't start it; the emulator test that needs it starts it itself.

- **Why outside the overnight job:** "Right away" means right away. It only deletes local files and rows, sends nothing, and runs only while the app's process runs, which a mark always needs. ADR 0005's note records that this bends "Cleanup still runs only in the overnight job".
- **Why wait for the player:** a deleted file stays readable through an open handle, but Media3 opens the file again on a seek, which then fails with "This video stopped playing." (docs/architecture.md, "Downloaded files that go away"). Waiting until the player lets go avoids that.

### The Settings screen

SettingsState gets `cleanup: CleanupSettings?`, null until read. SettingsIntent gets `CleanupRead(settings)`, `ChooseWatched(choice)` and `SetClearUnwatched(on)`. The reducer only stores the read; a choice or a toggle changes no state, the ViewModel writes it, and the card shows the new value when the phone answers, so a failed write leaves it as the phone holds it, as the limit does. The reducer ignores a choice while `cleanup` is null.

The card follows the "Settings" frames: the section title in the same style as "Overnight downloads", "Delete watched videos" in the row title style with heading semantics, then four rows of Material 3 RadioButton and label inside `Modifier.selectableGroup()`, each row `selectable(role = Role.RadioButton)` with the button's `onClick` null, then the switch row, `toggleable(role = Role.Switch)` with the Switch's `onCheckedChange` null, so each row is one item for a screen reader. No Dewfall component exists for these, so they use Material 3's own with MaterialTheme's colors. Strings go in `:feature:settings-ui`'s resources.

### ADR 0005

A dated note: the four timings and the switch as built, "The next night" as 12 hours, "Right away" running outside the overnight job once the player lets go, the video in the player and a kept video never deleted, nothing deleted while anything can't be read, and the known risk below.

## Risks / Trade-offs

- **A damaged settings file means the defaults.** ADR 0013's corruption handler replaces a file it can't parse with empty settings, so a user who chose "Never" would get "The next night" again, and watched downloads would go the next night. Kept videos stay. The risk is rare, and a separate handler for cleanup would need a second store. The approval question names it.
- **"Right away" waits for the mini player.** A minimized video that is never closed keeps its file until another video opens or the app's process ends. That is the cost of never breaking playback.
- **A clock that jumps** forward deletes sooner, and backward later. Times in the future count as not yet due.
- **#61 in the same file.** A merge conflict in `overnightRun` is possible; the hook is small, and whoever merges second rebases.

## Testing

- `:core:model`: `cleanupCutoffs` for every setting, both callers, and the edges (exactly 12 h, 7 days, 14 days).
- `:core:data`: the repository on a DataStore in a temporary file (defaults, each value, unknown value, corrupt file, failed read gives null to cleanup, a write that outlives its caller); RoomCleanup with FakeDownloadDao and a fake HeldVideo (null settings deletes nothing, the held video is passed, folders deleted for returned rows only, a throwing DAO deletes no folder, the count logged); RightAwayCleanup with fakes (runs only for RIGHT_AWAY, again when the held video changes, not for the held video alone).
- `:core:database` DAO tests on an emulator, Android 10 and 17: each rule's selection, kept rows left out, the held video left out, unfinished rows left out, exact cutoffs, and `removeForCleanup` deleting exactly what it returns.
- `:core:download`: `overnightRun` calls cleanup before the downloads, and runs the downloads when cleanup throws.
- `:feature:settings-logic` and `-ui`: reducer tests for every intent in every state, ViewModel tests, previews and screenshot tests of the card before the read, with each choice, and with the switch on, in light, dark, large font and dynamic color.
- An emulator test: with "Right away", a watched downloaded video leaves the Downloads screen once the player lets go; and a hand check of the card with TalkBack's merged nodes.
