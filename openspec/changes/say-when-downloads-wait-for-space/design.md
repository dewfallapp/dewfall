# Design

## Context

- `DownloadOutcomes.waitForSpace` in `:core:download` logs "Download waits for space", puts the row back to WAITING with its bytes and tries through `DownloadQueue.backToWaiting`, and returns `Step.WAIT_FOR_SPACE`, which ends `runForApp` with RETRY, as docs/architecture.md says. #61 changes when the overnight work runs again after that. The row then looks like any other waiting row: nothing records that it waited for space. VideoDownloader reaches it in three places: before a file, when FormatWriter's budget stops a range, and before `finish` when the thumbnail no longer fits. Each also covers a limit or a space that can't be read, because the budget is then negative.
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

### The record: one wait of its own, and the rows that met the limit

A new table, `space_wait`, holds at most one row, the **wait**: a fixed primary key, `id`, always 1, so a second insert can't add a row, and one column, `notified`: whether its notification was posted. The row's presence is the wait; nothing reads when it began, so the table doesn't keep it. `downloads` gets one nullable column, `space_wait_bytes`: a row that met the limit during this wait has its `downloaded_bytes` of that moment there, and every other row has null. Both stay on the phone, and nothing logs them.

The wait **holds** while the wait's row exists, some `by_app` row is WAITING or DOWNLOADING, and no `by_app` row holds more bytes than its `space_wait_bytes`. The rows that wait for space are then the WAITING `by_app` rows, and the banner's count is the WAITING or DOWNLOADING `by_app` rows. The wait doesn't depend on the state, or the presence, of the row that met the limit: pausing it, resuming it as the user's download, its failure, or its cancel while it holds no bytes, leaves the others waiting; a cancel of it with bytes frees room and ends the wait, as any cancel with bytes does. A row that became the user's (`by_app` false) no longer counts for growth, since its new bytes take room instead of showing that room came back.

DownloadQueue gets `waitForSpace(videoId, tries)`. DownloadQueueDao's `@Transaction` first checks that the row is still DOWNLOADING. If not, because the user paused it while the run met the limit, it changes nothing, as `backToWaiting` would match no row, and begins no wait. A DOWNLOADING row that isn't `by_app`, one the user asked for or resumed as theirs, goes back to WAITING like `backToWaiting`, with no wait, so a run never leaves a row DOWNLOADING. Otherwise it does three steps, in this order:

1. If a wait's row exists but the wait doesn't hold, judged before this row's bytes are recorded, it ends that wait (below). So a row that met the limit, wrote new bytes on a later try and then met it again ends the old wait here, whether or not SpaceWaitNotice saw the growth first.
2. If no wait's row exists now, it inserts one with `id` 1 and `notified` false, with an insert that ignores a conflict. If the wait holds, it changes nothing in it, so a later try that meets the limit again with no new bytes, the same night or a later one, and a newer video that a later night queued and that meets it too, change nothing that anyone sees.
3. It does what `backToWaiting` does, and sets the row's `space_wait_bytes` to its `downloaded_bytes`.

Recording the bytes last means an end in step 1, which sets every `space_wait_bytes` to null, never clears this row's, and this row's own new bytes are judged before they become its baseline.

`DownloadOutcomes.waitForSpace` calls it instead of `backToWaiting`. That is the only line that changes in `:core:download`'s run code.

To **end** the wait is to delete the wait's row and set every `space_wait_bytes` to null, in one transaction, with one DAO query pair, `endSpaceWait()`, which takes no parameters. A wait ends in two ways:

- **Room came back.** These writes end it in their own transactions:
  - `DownloadQueueDao.finish` of a `by_app` row: the app's run got past the limit. DownloadQueueDao gets its own copy of the queries, since a DAO can't call another's inside its transaction.
  - `DownloadDao.remove` of a row that held bytes: a cancel or a removal that frees room. A cancel of a download with no bytes frees none and leaves the wait. #64's `removeForCleanup` calls the same `endSpaceWait()` in its transaction when it deleted a row, which always holds bytes, as agreed with #64's session on December 7, 2026 for the query then named `clearSpaceWaits()`: whichever pull request merges second adds that call.
  - A higher limit chosen in Settings: DataStoreStorageLimitRepository's `set` reads the stored limit inside its `edit` block, the default when none is stored, and after an `edit` that returned and raised it, calls `DownloadDao.endSpaceWait()`. It catches anything but CancellationException from it and logs a constant warning, as it does a failed write, so `set` keeps its contract: it returns Unit and throws nothing. A failed write ends nothing. A lower or equal limit leaves the wait, since it can't make room.
- **The wait stopped holding** without one of those writes: a row that met the limit wrote new bytes, which VideoDownloader's progress writes already record, as the coordinating session suggested with answer 7; or no download of the app's is left to wait, after a pause, a Resume as the user's, a failure, or a removal of a video that left the inbox. The screens see that at once, since they read whether it holds. To make the end final, so that a video that a later check queues doesn't bring the old wait back, SpaceWaitNotice (below), which follows the same read in every process, calls `endSpaceWaitIfOver()` when it sees a wait's row that doesn't hold: a conditional delete, in one transaction, that ends the wait only if it still doesn't hold. `waitForSpace`'s first step does the same, so a wait that stopped holding is never continued.

A claim changes nothing in the record. #61 (retry-overnight-work) runs the overnight work again after 15 minutes, 30 minutes, 1, 2 and 4 hours while an app download waits, and each try claims the newest waiting row as DOWNLOADING, asks YouTube for the video's links, and only then meets the same budget check (VideoDownloader's `streamLinks` comes before `writeAll`). The wait holds through the claim, since DOWNLOADING counts, so a try that finds no room changes nothing that the banner or the notification show. The claimed row says "Downloading" for the length of the links call, a few seconds at most, and then "Waiting for space" again, as the scenario "Tries that find no room" says (answer 15). The rows read DOWNLOADING as it is, rather than guessing which claimed row will meet the limit. Agreed with #61's session on December 7, 2026.

- **Why a record of its own, not a mark on the row that met the limit:** that row can be paused, resumed, failed or cancelled while the others still can't fit, and a cancel deletes it. The wait belongs to the queue, not to one row. The third and fourth plan checks found both.
- **Why a table in the database, not the settings store:** the wait's writes must be in the same transactions as the queue's, such as `finish` and `remove`, and Room's Flows over the two tables wake every reader together.
- **Why `notified` in the record:** the notification posts once per wait, from whichever process first sees the wait hold, and never again after a swipe, even when the night's process ended before it could post.
- **Why these ends instead of comparing the limit and the space live:** a live rule would have to copy the engine's budget, which counts a download's files on disk, its known rest and its thumbnail, and would drift from it. The record says only what happened. The ends cover the ways room comes back, and a later try either writes, which ends the wait, or meets the limit again, which keeps it.
- **Why the bytes, not a write when a file starts:** that point is inside VideoDownloader, which #61 and #318 change. Its progress writes already raise `downloaded_bytes`.

### What the screens read

`:core:model` gets `SpaceWait(videos: Int, room: SpaceRoom)`, with `SpaceRoom` one of `AT_LIMIT`, `BELOW_LIMIT` and `UNREADABLE`, and the limit for the first two. It carries only what the screens and the notification's words show: the wait's `notified` stays in the database, where SpaceWaitNotice reads and sets it through `:core:data`'s SpaceWaitRecord (below). `DownloadsRepository.spaceWait(): Flow<SpaceWait?>` combines three reads: a DAO query, over `space_wait` and `downloads`, for whether the wait holds and the count of WAITING or DOWNLOADING `by_app` rows; `bytesInUse()`, caught as unreadable; and `StorageLimitRepository.limitForDownloads`, whose null is unreadable. `videos` counts every waiting row of the app's, since the run stops at the first.

`DownloadStatus.Waiting` gets `forSpace: Boolean = false`, true for a WAITING `by_app` row while the wait holds. Whether the wait holds lives in `space_wait` and in every row's bytes, so the `downloads` list alone can't say it: when the row that met the limit had no bytes and was cancelled, no row has `space_wait_bytes` left, yet the wait goes on. So RoomDownloadsRepository's `statuses()` and `downloads()` combine the list they already read with the space wait query's `holds`, and `status(videoId)` does the same, so every reader agrees: the rows, the chip, the banner and the notification.

### The rows

`DownloadStatusWords` in `:core:ui` shows the `pause_circle` glyph and "Waiting for space" for `Waiting(forSpace = true)`. The inbox, the channel page and Search YouTube get it from there. The Downloads screen's status line gets the same words, with the glyph before them, as the failed row has its error glyph. Its buttons stay "Pause" and "Cancel".

### The video screen's chip

`:feature:player-logic`'s DownloadChip gets `WaitingForSpace`, a data object next to `Waiting`, which `chipOf` gives for `Waiting(forSpace = true)`. DownloadChipView draws it as the waiting chip, a static chip, with "Waiting for space" and the `pause_circle` glyph.

- **Why a new object, not a field on `Waiting`:** `Waiting` is a data object that nine places name, and a chip with no other data reads more plainly as its own state.

### The inbox's banner

InboxState gets `spaceWait: SpaceWait?`, from a `SpaceWaitRead` intent that InboxViewModel dispatches from `spaceWait()`, with a read that throws caught as null, so the inbox works as before. The screen shows the check's banner when there is one, else the storage banner, in the same first item of the list, so the saved scroll position holds as it does today. "Raise limit" and "Manage downloads" change no state, so they go straight to `:app`'s navigation as two new actions of the inbox's public composable, `onRaiseLimit` and `onManageDownloads`, which select the Settings and Downloads destinations at their first screens, through AppNavigation's `select` with `firstScreen`, closing any screen the user had opened there, such as the battery setting or a video, so the screen the button names shows.

The design system's Banner has one text action today. It gets an optional second action, drawn as a FilledTonalButton after the text button, as the Banner's README has it for the storage-limit kind. The `pause_circle` glyph comes from Material Symbols Rounded at the commit the other glyphs came from.

The inbox's "No channels yet" composable isn't touched, so #311's change to its words doesn't meet this one.

### The storage card

DownloadsState gets the space wait too. The card shows its message when the space is at or above the limit, as now, or when the wait's room is `BELOW_LIMIT`. The message row gets the `pause_circle` glyph, with no description, as the words say it.

### The notification

`SpaceWaitNotice` in `:core:download`, started by DewfallApplication's `onCreate` next to `downloadsAfterStop.check()`, follows the space wait for the life of the process, in the app-wide scope. It reaches the database only through `:core:data`, since only `:core:data` depends on `:core:database` (docs/architecture.md): `:core:data` gets an interface, `SpaceWaitRecord`, with `state(): Flow<SpaceWaitState>`, where `SpaceWaitState(exists: Boolean, holds: Boolean, notified: Boolean, wait: SpaceWait?)`, where `wait` is the same `SpaceWait` the screens read, built from the same three reads, and two calls, `markNotified()` and `endIfOver()`, which run DownloadDao's `markSpaceWaitNotified()` and `endSpaceWaitIfOver()`. RoomSpaceWaitRecord implements it, and Hilt binds it in `:core:data`'s module, as the other repositories are. On each change the notice:

- posts the notification when the wait holds and isn't `notified`, then sets `notified`, so it posts once per wait, from whichever process first sees it, and never again after a swipe. It sets `notified` whether or not Android shows it: without the notification permission, or with the channel or the app's notifications turned off, Android drops the post, the app still doesn't ask, and the inbox's banner and the rows tell the user. It posts through the platform's `NotificationManager.notify`, as BackupNotice's job notification goes through the platform's JobService, which carries no `@RequiresPermission`, so lint's MissingPermission check doesn't apply; NotificationManagerCompat's `notify` would need the check. If lint flags the call all the same, a guard with `areNotificationsEnabled()` changes nothing that users see;
- takes it away, and calls `endSpaceWaitIfOver()`, when a wait's row exists but doesn't hold;
- takes it away when there is no wait.

It catches anything but CancellationException from the read, the writes and `notify`, logs a constant warning, and posts nothing, as the other work in the app-wide scope does (DownloadsAfterStop, QueueScheduler, OvernightWork), because that scope has no exception handler, and an error there would end the process, downloads included. A read that failed is tried again after 30 seconds, as the limit's read is.

It creates DownloadNotifications' channel, "downloads", before it posts, as `running()` does, since a phone that never ran a tapped download has none yet. It uses that channel, its own ID, 2002, the same small icon as the download notification, `android.R.drawable.stat_sys_download`, which the "Download notification, paused at the limit" frame's download glyph shows too, `setVisibility(VISIBILITY_PRIVATE)` with a public version that says only "Downloads paused", which Android shows on the lock screen only when the user hides sensitive notification content (AOSP's default, `def_lock_screen_allow_private_notifications` in [SettingsProvider's defaults.xml](https://android.googlesource.com/platform/frameworks/base/+/refs/heads/main/packages/SettingsProvider/res/values/defaults.xml), checked December 7, 2026, is true, so by default the whole notification may show there, answer 13), and no progress. Android also has a lock-screen setting for silent notifications, which can keep this low-importance notification off the lock screen entirely. Its default isn't settled, so PRIVACY.md says the whole notification "may" show there by default, which errs toward more exposure, and the hand check records what the emulator shows. Its tap uses SessionActivity, as the download notification's does.

Its two actions are immutable PendingIntents (FLAG_IMMUTABLE, as SessionActivity's) whose intents carry SessionActivity's FLAG_ACTIVITY_NEW_TASK and FLAG_ACTIVITY_SINGLE_TOP, so an open app gets them in `onNewIntent`, for MainActivity that `:app` provides through a small interface in `:core:download`, `AppScreens`, as it provides SessionActivity. Each has its own action, `io.github.dewfallapp.action.OPEN_SETTINGS` or `...OPEN_DOWNLOADS`, and its own request code, 1 and 2, because PendingIntent equality ignores extras ([PendingIntent](https://developer.android.com/reference/android/app/PendingIntent)), and SessionActivity's intent, ACTION_MAIN with request code 0, must stay apart. MainActivity turns an intent into a destination with a pure function in `:app`, `destinationOf(action, flags, restored)`: one of the two known actions gives its destination, anything else none, and so does an intent with FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY or one seen again after the activity was recreated (`savedInstanceState != null`). MainActivity calls it in `onCreate` and in `onNewIntent`, and the navigation selects the destination at that destination's first screen, as the banner's buttons do. MainActivity is exported, as a launcher activity must be, so any app could send it these actions. That only shows Settings or Downloads at that destination's first screen, closing the screens the user had opened there, as a tap on the selected destination would, which loses no user data, so it needs no guard.

- **Why an observer, not a post from `waitForSpace`:** the notification must also go when the wait ends, which happens in Settings, on the Downloads screen and in the next run. One reader of the same Flow covers them all, and the run code doesn't change.
- **Why the record, not the process's start:** a process that ended between recording the wait and posting would lose the notification for good, and a later process couldn't tell a posted wait from one never posted.

## Risks / Trade-offs

- [The count in a posted notification can go stale, such as when a waiting video leaves the inbox] → Its words are those of the moment it was posted, and the inbox's banner, which follows the queue, has the count now.
- [A wait recorded while the space couldn't be read keeps "near your limit" words once the space reads again below the limit] → It lasts until a later try writes, or the user raises the limit or removes a download. It is rare, and the words still say the downloads wait.
- [A try that finds room still shows "Downloads paused" from its claim until its first progress write, a links call and up to about a second of writing] → Short, and the row itself says "Downloading".
- [Only the budget's stop writes the row's bytes before `waitForSpace`. The checks before a file and before `finish` don't, so after a process ended in the middle of a file, the row's stored bytes can be lower than its part file. A later try's first progress write then looks like new bytes, ends the wait with no room come back, and the next meeting of the limit posts the notification again] → Rare, since it needs a process end mid-file and then the limit met before the next file, and it errs toward telling the user. Recording the bytes there would change VideoDownloader, which #61 and #318 own.
- [A cancel or a removal of a download with bytes ends the wait even when the room it frees is too little for the next video, such as a 50 MB partial download at 10.2 GB of a 10 GB limit. The banner and the notification go, and the rows say "Waiting to download", until the next try meets the limit again, which may be the next night] → The approved scenario "Removing a download" decides it. The Downloads screen's card still says the limit is reached, and a later wait posts a new notification. Keeping the wait while the space reads at or above the limit would change what users see, so it would need its own answer.
- [SpaceWaitNotice starts in DewfallApplication's `onCreate`, so any process start may post the notification or write the `space_wait` row: the boot receiver, a backup job, #299's check alarm] → This is the usual start-up work that AGENTS.md's #299 note allows. The alarm itself still writes nothing, and docs/architecture.md's notice section says so.
- [A higher limit ends the wait even when the space in use is still above it, which the user's own downloads can cause. The banner and the notification go, and the rows say "Waiting to download", until the next try meets the limit again] → The approved scenario "Raising the limit" decides it, as "Removing a download" decides a small removal. The Downloads screen's card still says the limit is reached.
- [If the user pauses the app's running download at the moment the run meets the limit, `waitForSpace` finds the row PAUSED and begins no wait, so the app's other waiting downloads stay "Waiting to download" until the next try] → The window is the instant between the budget check and the transaction, and the next try meets the limit again and begins the wait.
- [SpaceWaitNotice posts, then sets `notified`. If the process ends between the two, the next process posts the notification again, even after a swipe] → The gap is one database write, and it errs toward telling the user.
- [The app's own downloads could wait before onboarding ends, such as after a Takeout import subscribed channels and an overnight run met the limit] → The notification's actions select Settings or Downloads in `:app`'s navigation, which `Onboarding(app)` draws only once onboarding ends. Until then the app opens on onboarding, as a tap on its icon does, and the destination shows after it.
- [#324 (#311) also changes openspec/specs/inbox/spec.md, in other requirements] → Whichever of #324 and this change merges second checks that the archived inbox spec merges cleanly.
- [A newer video that a later night's check queued, which the run tries first and which fits, never met the limit, so the wait holds while it downloads, until its `finish` ends it] → Its row says "Downloading", and the wait was true when it began. Seeing its growth would need a baseline for every row, or a write in VideoDownloader.
- [A failure that deletes its files (`fail` without `keepBytes`), and AppDownloadDao's `removeLeftInbox`, free room without ending the wait] → The wait over-reports until the next try, which either writes, which ends it, or meets the limit again. Both are in the run, which #60, #61 and #318 own.
- [A row that met the limit and whose formats change starts its files again from 0 bytes, so the wait holds until it passes its old bytes] → The formats change only when YouTube no longer offers them, which is rare, and its `finish` ends the wait in any case.
- [A wait that stopped holding is made final only by SpaceWaitNotice, or by the next `waitForSpace`. If the process ends between the write that stopped it and the notice's next read, a later process's first read finishes it] → The notice starts in `onCreate`, long before a run's check can queue a new video, so the old wait can't meet a new row first.
- [Room runs the space wait query again after every write to `downloads`, progress writes included, in a process-long collector] → The query is one indexed count and a lookup of one row, the Flow is distinct until changed, and the notice does nothing unless the wait changes. The space in use and the limit, which add `bytesInUse`'s two queries, are read only while the wait holds, when the app's downloads have stopped.
- [#61, #318 and #64 touch `:core:download` and the DAOs in parallel] → The run code changes by one call, and the DAO changes are new queries and additions to `finish` and `remove`. `claimNextForApp` and `queueForApp` don't change. The coordinating session told their sessions, and #64 and #61 agreed the seams.

## Migration Plan

None. The database stays at version 1, with one new table and one new column, and its schema file is written again by the build.
