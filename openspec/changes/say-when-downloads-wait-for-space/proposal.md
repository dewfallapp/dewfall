# Proposal

## Why

#63 made the app's own downloads stop at the storage limit and wait for space, and #60 made the app download by itself overnight. Nothing tells the user when those downloads wait. ADR 0005 says "When downloads stop because of the storage limit, the app always tells the user. It never fails silently.", and its note of December 2, 2026 accepts the silence only until [#310](https://github.com/dewfallapp/dewfall/issues/310) lands, before any release. Today the Downloads screen's storage card speaks only at or above the limit. A download of the app's that waits while the space is still below the limit, because the rest of its files doesn't fit, or while the space or the limit can't be read, is told nowhere (#310's two scope comments).

## What Changes

- **The queue remembers a wait for space.** When a download that the app started by itself stops to wait for space, its row records when. The app's own downloads then "wait for space" until that download leaves the queue's wait: the app's next overnight run tries it again, the user pauses, cancels or removes it, or the user frees room or changes the limit, by changing the storage limit or by cancelling or removing any download. The record holds no more than a time, on the phone.
- **Row words.** While the app's own downloads wait for space, each of the app's own waiting downloads says "Waiting for space" with the `pause_circle` glyph, instead of "Waiting to download" with the `schedule` glyph, in the inbox's rows and wherever else a video row shows its download (the channel page and Search YouTube), as the "Inbox, downloads paused at the limit" frame has it. It has no button there, as a waiting row has none. On the Downloads screen its status line says "Waiting for space" with the same glyph, and keeps "Pause" and "Cancel". A download the user tapped never waits for space.
- **The inbox banner.** While the app's own downloads wait for space, the inbox shows the design system's storage-limit banner above its cards, with the `pause_circle` glyph and no close button. Its words follow the space now:
  - At or above the limit, the design's words: "Downloads paused at your 10 GB limit. 3 new videos are waiting for space."
  - Below the limit: "Downloads paused near your 10 GB limit. 3 new videos are waiting for space."
  - While the space or the limit can't be read: "Downloads paused because Dewfall can't check its storage right now. 3 new videos are waiting."
  - With one video, "1 new video is waiting for space." and "1 new video is waiting."

  The first two offer "Raise limit", a text button that opens Settings, and "Manage downloads", a tonal button that opens the Downloads screen. The third offers only "Manage downloads", because the limit isn't the cause. The design system's Banner shows one banner at a time, so a check's banner ("Couldn't check for new videos ...") goes first, and the storage banner shows when it is gone. The banner leaves by itself when the wait ends.
- **The notification.** When one of the app's own downloads starts to wait for space, the app posts one notification in the "Downloads" channel, which makes no sound: "Downloads paused", with "Storage is full at your 10 GB limit. 3 new videos are waiting for space." (the "Download notification, paused at the limit" frame), "Storage is nearly full at your 10 GB limit. 3 new videos are waiting for space." below the limit, or "Dewfall can't check its storage right now. 3 new videos are waiting." while it can't be read. It has the banner's actions, "Raise limit" and "Manage downloads", or only "Manage downloads". A tap on the rest opens the app, as the download notification does. It goes when the wait ends. A notification that the user swiped away stays away until a later wait begins. The app still doesn't ask for the notification permission. On the lock screen it shows only "Downloads paused" (see question 4).
- **The storage card.** The card's message gets the design system's `pause_circle` glyph, which #63 left out (the merge desk's note 1 on PR #314). It also shows below the limit while the app's own downloads wait for space, with the limit read, since they won't download overnight then either: "New videos won't download overnight until there's room." and "Raise limit".
- **The background-sync spec's "The app's downloads work quietly"** allows this one notification. The app's downloads still run with none.

Left for other changes:

- The video screen's download chip keeps "Waiting to download" for such a video (question 5). It has its own chip states in `:feature:player-logic`, which this change doesn't touch.
- #62's progress notification for the app's overnight downloads. This change's notification is separate and small, and #62 may fold it in.
- A way to download a waiting video now, past the limit, other than the existing one: pausing it and tapping "Resume" makes it the user's download, which ignores the limit, as the background-sync spec already says.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `downloads`: the space wait, the Downloads rows' words, the storage card's glyph and its message below the limit, and the notification.
- `inbox`: the storage-limit banner, and the rows' "Waiting for space".
- `background-sync`: the app's downloads may show the notification that says they wait for space.

## Impact

- `:core:database`: a nullable column on `downloads` for the time a download began to wait for space, and the queries that set and clear it. The database stays at version 1 before the first release, as AGENTS.md says, so the schema file changes with no migration.
- `:core:data`: DownloadQueue's call that puts a download back to wait for space, the space wait as a Flow on DownloadsRepository, the clears on a limit change and on a removal. `:core:model`: the space wait and `DownloadStatus.Waiting`'s mark.
- `:core:download`: DownloadOutcomes' `waitForSpace` calls the queue's new call instead of `backToWaiting`, a one-line change. No run logic changes. The notification and the class that posts and takes it away, started at the process's start.
- `:core:ui`: the rows' words and glyph. `:core:designsystem`: the `pause_circle` glyph and the Banner's second, tonal action.
- `:feature:downloads-logic` and `-ui`: the rows and the card. `:feature:inbox-logic` and `-ui`: the banner, its intents and its actions.
- `:app`: the inbox's two new actions, and opening Settings or Downloads from the notification's actions.
- Strings, previews, screenshot tests and their reference images; reducer, ViewModel, repository and DAO tests.
- docs/architecture.md, a dated note in ADR 0005 that #310 now tells the user, PRIVACY.md's notification section, and docs/testing.md's hand check.
- No new dependency. Nothing is sent anywhere.
- One pull request that closes #310 and archives this change as its last commit.
