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

### The record: one wait, marked on the rows that met it

`downloads` gets two nullable columns: `space_wait_at`, when the wait began (an Instant, as `updated_at` is), and `space_wait_bytes`, the row's `downloaded_bytes` when it last met the limit. A row with `space_wait_at` set is **marked**. Every marked row carries the same time, the time of the one wait.

The wait **holds** while some row is marked, no marked `by_app` row holds more bytes than its `space_wait_bytes`, and some `by_app` row is WAITING or DOWNLOADING. The rows that wait for space are then the WAITING `by_app` rows, and the banner's count is the WAITING or DOWNLOADING `by_app` rows. The wait doesn't depend on the marked row's own state: pausing it, resuming it as the user's download, or its failure frees no room, so the others still wait, and the wait goes on while any of the app's downloads is left to wait. A marked row that became the user's (`by_app` false) no longer counts for growth, since its new bytes take room instead of showing that room came back.

DownloadQueue gets `waitForSpace(videoId, tries)`. DownloadQueueDao's `@Transaction` does what `backToWaiting` does and marks the row. If the wait already held just before, the row takes its time, and a later try that meets the limit again changes nothing that anyone sees. Otherwise, it clears every mark first and takes now, so a wait that begins after another ended is a new one. It sets `space_wait_bytes` to the row's `downloaded_bytes` in both cases. `DownloadOutcomes.waitForSpace` calls it instead of `backToWaiting`. That is the only line that changes in `:core:download`'s run code.

The wait ends in two ways:

- **Room came back, and every mark is cleared** through one DAO query, `clearSpaceWaits()`, which takes no parameters:
  - `DownloadQueueDao.finish` of a `by_app` row, in a transaction with its UPDATE: the app's run got past the limit. DownloadQueueDao gets the same clear query as DownloadDao's, since a DAO can't call another's inside its transaction.
  - `DownloadDao.remove`, in its transaction, when the removed row held bytes: a cancel or a removal that frees room. A cancel of a download with no bytes frees none and leaves the wait. #64's `removeForCleanup` calls the same `clearSpaceWaits()` in its transaction when it deleted a row, which always holds bytes, as agreed with #64's session on December 7, 2026: whichever pull request merges second adds that call.
  - A higher limit chosen in Settings: DataStoreStorageLimitRepository's `set` reads the stored limit inside its `edit` block, and after an `edit` that returned and raised it, calls `DownloadDao.clearSpaceWaits()`. It catches anything but CancellationException from the clear and logs it as a warning, as it does a failed write, so `set` keeps its contract: it returns Unit and throws nothing. A failed write clears nothing. A lower or equal limit leaves the wait, since it can't make room.
- **A file of a marked row of the app's started:** its progress writes, which VideoDownloader already makes, raise its `downloaded_bytes` past its `space_wait_bytes`, so the wait stops holding with no new write. The coordinating session suggested it with answer 7. Any marked row of the wait counts, so when a newer video that joined the wait finds room on a later try, the wait ends too.

A claim doesn't clear the marks. #61 (retry-overnight-work) runs the overnight work again after 15 minutes, 30 minutes, 1, 2 and 4 hours while an app download waits, and each try claims the newest waiting row, which meets the same budget check within milliseconds. The wait holds through the claim, since DOWNLOADING counts, and the row keeps the wait's time, so a try that finds no room changes nothing that the rows, the banner or the notification show. Agreed with #61's session on December 7, 2026.

- **Why a column, not a flag in the settings store:** the marks live with the rows, and Room's Flows over `downloads` already wake every screen that shows downloads. A settings key would need a second source kept in step with the queue.
- **Why a time, not a boolean:** the notification posts once per wait, and the time tells a new wait from one it already posted (below).
- **Why these clears instead of comparing the limit and the space live:** a live rule would have to copy the engine's budget, which counts a download's files on disk, its known rest and its thumbnail, and would drift from it. The record says only what happened. The clears cover the ways room comes back, and a later try either writes, which ends the wait, or meets the limit again, which keeps it.
- **Why the bytes, not a write when a file starts:** that point is inside VideoDownloader, which #61 and #318 change. Its progress writes already raise `downloaded_bytes`.

### What the screens read

`:core:model` gets `SpaceWait(videos: Int, room: SpaceRoom, since: Instant)`, with `SpaceRoom` one of `AT_LIMIT`, `BELOW_LIMIT` and `UNREADABLE`, and the limit for the first two. `DownloadsRepository.spaceWait(): Flow<SpaceWait?>` combines three reads: a DAO query for the count of WAITING or DOWNLOADING `by_app` rows and the wait's time, null when the wait doesn't hold; `bytesInUse()`, caught as unreadable; and `StorageLimitRepository.limitForDownloads`, whose null is unreadable. `videos` counts every waiting row of the app's, since the run stops at the first.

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

It creates DownloadNotifications' channel, "downloads", before it posts, as `running()` does, since a phone that never ran a tapped download has none yet. It uses that channel, its own ID, 2002, the same small icon as the download notification, `android.R.drawable.stat_sys_download`, which the "Download notification, paused at the limit" frame's download glyph shows too, `setVisibility(VISIBILITY_PRIVATE)` with a public version that says only "Downloads paused", which Android shows on the lock screen only when the user hides sensitive notification content (AOSP's default, `def_lock_screen_allow_private_notifications`, is true, so by default the whole notification shows there), and no progress. Its tap uses SessionActivity, as the download notification's does.

Its two actions are immutable PendingIntents (FLAG_IMMUTABLE, as SessionActivity's) for MainActivity that `:app` provides through a small interface in `:core:download`, `AppScreens`, as it provides SessionActivity. Each has its own action, `io.github.dewfallapp.action.OPEN_SETTINGS` or `...OPEN_DOWNLOADS`, and its own request code, 1 and 2, because PendingIntent equality ignores extras ([PendingIntent](https://developer.android.com/reference/android/app/PendingIntent)), and SessionActivity's intent, ACTION_MAIN with request code 0, must stay apart. MainActivity turns an intent into a destination with a pure function in `:app`, `destinationOf(action, flags, restored)`: one of the two known actions gives its destination, anything else none, and so does an intent with FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY or one seen again after the activity was recreated (`savedInstanceState != null`). MainActivity calls it in `onCreate` and in `onNewIntent`, and the navigation selects the destination as a tap on the navigation bar does.

- **Why an observer, not a post from `waitForSpace`:** the notification must also go when the wait ends, which happens in Settings, on the Downloads screen and in the next run. One reader of the same Flow covers them all, and the run code doesn't change.
- **Why compare with the process's start:** a wait recorded by an earlier process was already posted then. A try of #61's in a later process keeps the same `since`, so it posts nothing.

## Risks / Trade-offs

- [The count in a posted notification can go stale, such as when a waiting video leaves the inbox] → Its words are those of the moment the wait began, and the inbox's banner, which follows the queue, has the count now. Removing or cancelling ends the wait and takes the notification away.
- [A wait recorded while the space couldn't be read keeps "near your limit" words once the space reads again below the limit] → It lasts until the next night's run, or until the user changes the limit or removes a download. It is rare, and the words still say the downloads wait.
- [A try that finds room still shows "Downloads paused" from its claim until its first progress write, a links call and up to about a second of writing] → Short, and the row itself says "Downloading".
- [A newer video that a later night's check queued, which the run tries first and which fits, was never marked, so the wait holds while it downloads, until its `finish` clears the marks] → Its row says "Downloading", and the wait was true when it began. Seeing its growth would need a baseline for every row, or a write in VideoDownloader.
- [A waiting download whose formats change starts its files again from 0 bytes, so the wait holds until it passes its old bytes] → The formats change only when YouTube no longer offers them, which is rare, and its `finish` ends the wait in any case.
- [A marked row whose video left the inbox still counts in the banner until the app's next run removes it, and that removal, AppDownloadDao's `removeLeftInbox`, frees its bytes without clearing the marks] → The count is off by one for a few hours at most. The removal is part of the run, which #61 and #60 own, and a later try either finds room and writes, which ends the wait, or still finds none.
- [Room runs the space wait query again after every write to `downloads`, progress writes included, in a process-long collector] → The query is one indexed count, the Flow is distinct until changed, and the notice does nothing unless the wait changes.
- [#61, #318 and #64 touch `:core:download` and the DAOs in parallel] → The run code changes by one call, and the DAO changes are a new query and additions to `finish` and `remove`. `claimNextForApp` doesn't change. The coordinating session told their sessions, and #64 and #61 agreed the seams.

## Migration Plan

None. The database stays at version 1 and its schema file is written again by the build.
