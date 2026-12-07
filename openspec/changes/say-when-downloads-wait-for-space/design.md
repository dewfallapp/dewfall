# Design

## Context

- `DownloadOutcomes.waitForSpace` in `:core:download` logs "Download waits for space", puts the row back to WAITING with its bytes and tries through `DownloadQueue.backToWaiting`, and returns `Step.WAIT_FOR_SPACE`, which ends `runForApp` for that night. The row then looks like any other waiting row: nothing records that it waited for space. VideoDownloader reaches it in three places: before a file, when FormatWriter's budget stops a range, and before `finish` when the thumbnail no longer fits. Each also covers a limit or a space that can't be read, because the budget is then negative.
- #318 (check-limit-before-clearing-cache, approved December 7, 2026) checks the limit's budget before the phone's free space for the app's downloads. So a download that doesn't fit under the limit waits for space even when the phone is full too, and only one that fits under the limit can still fail with NO_SPACE. This change's words name the limit, which is what holds such a download, so they stay true then.
- The app's run claims the newest of the app's rows first, through `AppDownloadDao.claimNextForApp`, and ends at the first that doesn't fit, so every row of the app's behind it waits too.
- The Downloads screen's StorageCard shows its message and "Raise limit" at or above the limit, without the `pause_circle` glyph that the design system's README lists.
- The inbox's banner slot holds the check's banner (`CheckBanner`, from the design system's `Banner`, one text action). The rows' words come from `DownloadStatusWords` in `:core:ui`, which the inbox, the channel page and Search YouTube share.
- The download notification lives in `:core:download` (`DownloadNotifications`, channel "downloads", low importance, so it makes no sound). Its tap opens the app through `SessionActivity`.
- The database is still at version 1, before the first release, so a new column needs no migration (AGENTS.md).

## Goals / Non-Goals

**Goals:**

- One fact, recorded where the wait happens, that every place reads: the rows, the banner, the card and the notification.
- No change to how a run claims, downloads, waits or retries. #61 and #318 own that.

**Non-Goals:**

- #62's progress notification.
- A new way to download a waiting video now.

## Decisions

### The record: `space_wait_at` on the download's row

`downloads` gets a nullable column, `space_wait_at` (an Instant, as `updated_at` is). DownloadQueue gets `waitForSpace(videoId, tries)`, which does what `backToWaiting` does and also sets `space_wait_at` to now, in one UPDATE. `DownloadOutcomes.waitForSpace` calls it instead of `backToWaiting`. That is the only line that changes in `:core:download`'s run code.

Three writes clear every row's `space_wait_at`, through one DAO query, `clearSpaceWaits()`, which takes no parameters:

- `AppDownloadDao.claimNextForApp`, in its transaction, when it claims a row: the app's run tries again.
- `DownloadDao.remove`, in its transaction, when it removed a row: a cancel or a removal frees room. #64's `removeForCleanup` calls the same `clearSpaceWaits()` in its transaction when it deleted a row, as agreed with #64's session on December 7, 2026: whichever pull request merges second adds that call.
- A limit chosen in Settings: `StorageLimitRepository.set` clears them after a write that succeeded.

The app's own downloads **wait for space** while some row with `space_wait_at` set is WAITING and `by_app`. So a pause, a cancel or a removal of that row ends the wait without its own write, and so does the row becoming the user's on Resume, which sets `by_app` to false.

- **Why a column, not a flag in the settings store:** the wait belongs to a row, and Room's Flows over `downloads` already wake every screen that shows downloads. A settings key would need a second source kept in step with the queue, and a removed row would leave it behind.
- **Why a time, not a boolean:** the notification posts once per wait, and the time tells a new wait from one it already posted (below).
- **Why clear on these writes instead of comparing the limit and the space live:** a live rule would have to copy the engine's budget, which counts a download's files on disk, its known rest and its thumbnail, and would drift from it. The record says only what happened. The clears cover the ways the user can make room, and the next night either downloads or records a new wait.
- **Why every row's mark, not only the claimed one's:** a later night may claim another row first, a newer video, and the old mark must not keep the banner up while that run downloads.

### What the screens read

`:core:model` gets `SpaceWait(videos: Int, room: SpaceRoom, since: Instant)`, with `SpaceRoom` one of `AT_LIMIT`, `BELOW_LIMIT` and `UNREADABLE`, and the limit for the first two. `DownloadsRepository.spaceWait(): Flow<SpaceWait?>` combines three reads: a DAO query for the count of WAITING `by_app` rows and the latest `space_wait_at` among them, null when no such row has one; `bytesInUse()`, caught as unreadable; and `StorageLimitRepository.limitForDownloads`, whose null is unreadable. `videos` counts every waiting row of the app's, since the run stops at the first.

`DownloadStatus.Waiting` gets `forSpace: Boolean = false`, true for a WAITING `by_app` row while the wait holds. RoomDownloadsRepository's `statuses()` and `downloads()` compute it from the whole list they already read, and `status(videoId)` from a second small query, so every reader agrees.

### The rows

`DownloadStatusWords` in `:core:ui` shows the `pause_circle` glyph and "Waiting for space" for `Waiting(forSpace = true)`. The inbox, the channel page and Search YouTube get it from there. The Downloads screen's status line gets the same words, with the glyph before them, as the failed row has its error glyph. Its buttons stay "Pause" and "Cancel".

### The video screen's chip

`:feature:player-logic`'s DownloadChip gets `WaitingForSpace`, a data object next to `Waiting`, which `chipOf` gives for `Waiting(forSpace = true)`. DownloadChipView draws it as the waiting chip, a static chip, with "Waiting for space" and the `pause_circle` glyph.

- **Why a new object, not a field on `Waiting`:** `Waiting` is a data object that nine places name, and a chip with no other data reads more plainly as its own state.

### The inbox's banner

InboxState gets `spaceWait: SpaceWait?`, from a `SpaceWaitRead` intent that InboxViewModel dispatches from `spaceWait()`, with a read that throws caught as null, so the inbox works as before. The screen shows the check's banner when there is one, else the storage banner, in the same first item of the list, so the saved scroll position holds as it does today. "Raise limit" and "Manage downloads" change no state, so they go straight to `:app`'s navigation as two new actions of the inbox's public composable, `onRaiseLimit` and `onManageDownloads`, which select the Settings and Downloads destinations as the navigation bar does.

The design system's Banner has one text action today. It gets an optional second action, drawn as a FilledTonalButton after the text button, as the Banner's README has it for the storage-limit kind. The `pause_circle` glyph comes from Material Symbols Rounded at the commit the other glyphs came from.

The inbox's "No channels yet" composable isn't touched, so #311's change to its words doesn't meet this one.

### The storage card

DownloadsState gets the space wait too. The card shows its message when the space is at or above the limit, as now, or when the wait's room is `BELOW_LIMIT`. The message row gets the `pause_circle` glyph, with no description, as the words say it.

### The notification

`SpaceWaitNotice` in `:core:download`, started by DewfallApplication's `onCreate` next to `downloadsAfterStop.check()`, collects `spaceWait()` in the app-wide scope for the life of the process. It remembers the time the process started it, and:

- posts the notification when a wait's `since` is later than that time and differs from the last wait it posted;
- takes it away when the wait is null.

So the night's process, which records the wait, posts it, and a process that starts later, such as when the user opens the app, never posts it again, which keeps a swiped notification away. A wait that ends takes it away in any process, because ending it is a write in that process.

It uses DownloadNotifications' channel, its own ID, 2002, the `pause_circle` glyph as its small icon, `setVisibility(VISIBILITY_PRIVATE)` with a public version that says only "Downloads paused", and no progress. Its actions and its tap are PendingIntents for MainActivity with an extra naming the destination, `settings` or `downloads`, or none for the tap. `:app` provides them through a small interface in `:core:download`, as it provides SessionActivity, and MainActivity reads the extra in `onCreate` and `onNewIntent` and selects that destination.

- **Why an observer, not a post from `waitForSpace`:** the notification must also go when the wait ends, which happens in Settings, on the Downloads screen and in the next run. One reader of the same Flow covers them all, and the run code doesn't change.
- **Why compare with the process's start:** a wait recorded by an earlier process was already posted then. Room may merge the next night's clear and set into one emission, but the new `since` still differs from the last one posted.

## Risks / Trade-offs

- [The count in a posted notification can go stale, such as when a waiting video leaves the inbox] → Its words are those of the moment the wait began, and the inbox's banner, which follows the queue, has the count now. Removing or cancelling ends the wait and takes the notification away.
- [A wait recorded while the space couldn't be read keeps "near your limit" words once the space reads again below the limit] → It lasts until the next night's run, or until the user changes the limit or removes a download. It is rare, and the words still say the downloads wait.
- [Room runs the space wait query again after every write to `downloads`, progress writes included, in a process-long collector] → The query is one indexed count, the Flow is distinct until changed, and the notice does nothing unless the wait changes.
- [#61, #318 and #64 touch `:core:download` and the DAOs in parallel] → The run code changes by one call, and the DAO changes are additions inside existing transactions. The coordinating session tells their sessions.

## Migration Plan

None. The database stays at version 1 and its schema file is written again by the build.
