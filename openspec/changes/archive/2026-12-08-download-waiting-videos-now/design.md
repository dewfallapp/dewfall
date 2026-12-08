# Design

## Context

- A download that the app queued by itself is a `downloads` row with `by_app = 1`, as docs/architecture.md says. The user's queue never reads such a row, and the app's run claims the newest one first.
- `DownloadsRepository.download(video)` builds a WAITING row and calls `DownloadDao.request`, then starts a run through the scheduler, which runs the user's queue in the user-initiated job on Android 14 and later, and in a WorkManager worker below, on any connection (ADR 0010). `request` inserts the row unless the video has one, and otherwise calls `requeue`, which puts a PAUSED or FAILED row back to WAITING with `by_app = 0`, `requested_at` now, no failure and no YouTube tries, keeping its folder, formats and bytes. That is how a paused or failed download of the app's becomes the user's today. For a WAITING row of the app's, `requeue` matches nothing, so asking changes nothing, and AppDownloadsQueryTest's `askingForAnAppsWaitingRowChangesNothing` checks that.
- `request` first ends a wait for space that stopped holding, so a row that becomes the user's never leaves a stale wait behind. The wait holds only while some `by_app` row waits or runs, and its count is those rows, so a row that becomes the user's drops out of both, as the downloads spec's wait already says.
- `DownloadStatus.Waiting` carries the progress and `forSpace`, which `toStatus` sets from the wait and `by_app`. Nothing else tells the screens who queued a waiting row.
- The inbox's rows show `DownloadStatusControl` from `:core:ui`, which shows nothing for a waiting row. Its download button calls the inbox's `Download` intent, whose ViewModel calls `DownloadsRepository.download`. The channel page and Search YouTube show only `DownloadStatusWords`, with no control.
- The video screen's chip comes from `chipOf` in `:feature:player-logic`. `Waiting` and `WaitingForSpace` are static chips in DownloadChipView. The other clickable chips call `onDownload`, which already reaches `DownloadsRepository.download`.

## Goals / Non-Goals

**Goals:**

- A tap on an app's waiting download, in the inbox or on the video screen, makes it the user's download through the one write that already does so for a paused or failed one.
- The rows and the chip say only what is true, and the offer goes by itself once the download is the user's.

**Non-Goals:**

- A banner, a dialog or anything to dismiss.
- New words for the rows, such as the design's "Missed last night", and the design's card line, footer and offline inbox.
- The Downloads screen, which keeps "Pause" and "Cancel" for the app's waiting rows.
- Any change to how the app's run claims, downloads, waits or retries.

## Decisions

### The write: `requeue` also takes the app's waiting rows

`requeue`'s WHERE becomes `state IN ('PAUSED', 'FAILED') OR (state = 'WAITING' AND by_app = 1)`, still for the one video. So an app's waiting row gets what a paused one gets: `by_app = 0`, `requested_at` now, which puts it after the user's other waiting downloads, no failure and no YouTube tries, with its folder, formats and bytes kept. `request` returns true for it, and the repository starts a run as it does for every request. A user's waiting row, a DOWNLOADING row of either kind and a DOWNLOADED row still match nothing.

A run of the app's that claimed the row between the screen's read and the tap has made it DOWNLOADING, so the tap matches nothing, and `request` returns false. The row then says "Downloading" with its ring, as the app's, and the download goes on under the app's conditions. The repository still calls the scheduler's `start()`, as it does after every request, so a user's waiting download that Android refused to schedule starts. `start()` schedules a run only when a download of the user's waits (QueueScheduler's `scheduleWaiting` reads `hasQueued()`, which reads only `by_app = 0` rows), so with none, the tap starts nothing. With one, that run raises `userRunsWaiting`, so the app's run yields for a moment: it stops that download within a buffer and puts the row back to WAITING with its bytes, and the row shows "Waiting to download" and its button until the app's run claims it again once the user's run has ended. Either way, when the app's run stops, such as at an unplug, the row says "Waiting to download" with its button again. The alternative was a write that also took a DOWNLOADING row of the app's, which the running job would then have to notice and hand over, for a race of a moment. The spec's "The app's run starts it first" scenario records the choice.

The row's `space_wait_bytes`, if it met the limit, stays. A row with `by_app = 0` no longer counts in the wait, as the say-when-downloads-wait-for-space design already decided for a row resumed as the user's, so its new bytes never end the wait for the others. When it was the last `by_app` row that waited or ran, the wait stops holding, the banner and the notification go through SpaceWaitNotice as they do today, and the next `request` or `queueForApp` deletes the stale wait's row, as they already do.

No new query, column or table, so the schema file doesn't change.

### The status: `Waiting.byApp`

`DownloadStatus.Waiting` gains `byApp: Boolean = false`, which `toStatus` sets from the row's `by_app`. `forSpace` keeps its meaning and is only ever true with `byApp`: `Waiting`'s init block requires `!forSpace || byApp`, so a waiting-for-space status without the app's mark, which would show no button, can't be built. The previews and tests that build `Waiting(..., forSpace = true)` today, in `:feature:inbox-ui`'s InboxSpacePreviews, `:feature:downloads-ui`'s DownloadsPreviews, `:feature:player-logic`'s DownloadChipTest and `:core:data`'s RoomDownloadsRepositoryTest, pass `byApp = true`, so the inbox's storage previews show the rows' button. A Boolean, not a new state, so every screen that only shows the words, the Downloads screen, the channel page and Search YouTube, needs no change. `byApp` isn't user data.

### The inbox's control

`DownloadStatusControl` shows the outlined download button for `Waiting` with `byApp`, with the content description "Download now", a new string in `:core:ui`, and calls `onDownload`. A `Waiting` without `byApp` still shows nothing. The words beside it stay `DownloadStatusWords`'s. The inbox needs no new intent: its `Download` intent and the ViewModel's call to `DownloadsRepository.download` already do the work. The button's 48dp touch target and its focus order are the ones the other download buttons have.

### The video screen's chip

`DownloadChip.Waiting` becomes a data class, `Waiting(downloadNow: Boolean)`, and `chipOf` sets it from `byApp`. `WaitingForSpace` stays an object, since only the app's downloads wait for space, so it is always clickable. DownloadChipView draws a clickable `Waiting(true)` and `WaitingForSpace` as an assist chip, like the other clickable chips, with the same words and glyph as the static ones, the glyph in `primary`, as the design system's README gives an assist chip's glyph and as on the other clickable chips, "Download" and "Paused, 42%", because the static chip has the same outline, so only the glyph's color and the brighter label tell a sighted user that the chip can be tapped (answer 8), and an `onClick` semantics label "Download now", so a screen reader hears the words and the action. It calls `onDownload`, which the screen already wires to the player's download intent. Its label stays the status words, not the design system's Chip README example "Download now", as the other clickable chips, "Paused, 42%" and "Download failed", carry their status words and do their action on a tap; the action's name is for a screen reader. `Waiting(false)` stays the static chip.

### Words

The rows and the chip keep "Waiting to download" and "Waiting for space" rather than the design's "Missed last night", because the app's check also queues during a daytime charge on an unmetered network (answer 2). The design's "Download now, 820 MB" loses its size, because a download that hasn't chosen its formats has none. The one new string is "Download now", for the inbox's button and the chip's action.

### Logging and privacy

No new log line. The tap sends nothing new: the download then sends what any tapped download sends, to YouTube through the YouTube layer.

## Risks / Trade-offs

- [The chip's words don't say that a tap downloads] → Its glyph is in `primary`, as on the other clickable chips, while the static chips' glyph is in `onSurfaceVariant`, it ripples when pressed, and a screen reader hears "Download now" as its action. The design has no other words for this state, and the answer chose to keep the true words.
- [A user who taps "Download now" on mobile data uses their data] → It is the user's own tap, as for any "Download", which already starts on any connection.
- [The change reverses an existing DAO test] → `askingForAnAppsWaitingRowChangesNothing` checked the old rule, which this change replaces on purpose. It becomes `askingForAnAppsWaitingRowMakesItTheUsers`, and the pull request says so.

## Migration Plan

None. No schema change, and nothing stored changes meaning.

## Open Questions

None.
