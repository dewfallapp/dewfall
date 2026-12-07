# Proposal

## Why

#63 made the app's own downloads stop at the storage limit and wait for space, and #60 made the app download by itself overnight. Nothing tells the user when those downloads wait. ADR 0005 says "When downloads stop because of the storage limit, the app always tells the user. It never fails silently.", and its note of December 2, 2026 accepts the silence only until [#310](https://github.com/dewfallapp/dewfall/issues/310) lands, before any release. Today the Downloads screen's storage card speaks only at or above the limit. A download of the app's that waits while the space is still below the limit, because the rest of its files doesn't fit, or while the space or the limit can't be read, is told nowhere (#310's two scope comments).

## What Changes

- **The queue remembers a wait for space.** When a download that the app started by itself stops to wait for space, its row records when. The app's own downloads then "wait for space" until the download that waits writes new bytes, one of the app's own downloads finishes, the download that waits is paused, cancelled, removed or fails, the user chooses a higher storage limit, or a download is cancelled or removed, by the user or by #64's cleanup. The app's later tries, which #61 runs after 15 minutes, 30 minutes and up to 4 hours, and on later nights, don't end the wait while they find no room, so the rows, the banner and the notification stay as they are. The record holds no more than a time, on the phone.
- **Row words.** While the app's own downloads wait for space, each of the app's own waiting downloads says "Waiting for space" with the `pause_circle` glyph, instead of "Waiting to download" with the `schedule` glyph, in the inbox's rows and wherever else a video row shows its download (the channel page and Search YouTube), as the "Inbox, downloads paused at the limit" frame has it. The video screen's download chip says the same, and isn't clickable, as the waiting chip isn't (answer 4). It has no button there, as a waiting row has none. On the Downloads screen its status line says "Waiting for space" with the same glyph, and keeps "Pause" and "Cancel". A download the user tapped never waits for space.
- **The inbox banner.** While the app's own downloads wait for space, the inbox shows the design system's storage-limit banner above its cards, with the `pause_circle` glyph and no close button. Its words follow the space now:
  - At or above the limit, the design's words: "Downloads paused at your 10 GB limit. 3 new videos are waiting for space."
  - Below the limit: "Downloads paused near your 10 GB limit. 3 new videos are waiting for space."
  - While the space or the limit can't be read: "Downloads paused because Dewfall can't check its storage right now. 3 new videos are waiting."
  - With one video, "1 new video is waiting for space." and "1 new video is waiting."

  The first two offer "Raise limit", a text button that opens Settings, and "Manage downloads", a tonal button that opens the Downloads screen. The third offers only "Manage downloads", because the limit isn't the cause. The design system's Banner shows one banner at a time, so a check's banner ("Couldn't check for new videos ...") goes first, and the storage banner shows when it is gone. The banner leaves by itself when the wait ends.
- **The notification.** When one of the app's own downloads starts to wait for space, the app posts one notification in the "Downloads" channel, which makes no sound: "Downloads paused", with "Storage is full at your 10 GB limit. 3 new videos are waiting for space." (the "Download notification, paused at the limit" frame), "Storage is nearly full at your 10 GB limit. 3 new videos are waiting for space." below the limit, or "Dewfall can't check its storage right now. 3 new videos are waiting." while it can't be read. It has the banner's actions, "Raise limit" and "Manage downloads", or only "Manage downloads". A tap on the rest opens the app, as the download notification does. It goes when the wait ends. A notification that the user swiped away stays away until a later wait begins, and the app's tries during one wait never post it again. The app still doesn't ask for the notification permission. On the lock screen it shows only "Downloads paused" (answer 3).
- **The storage card.** The card's message gets the design system's `pause_circle` glyph, which #63 left out (the merge desk's note 1 on PR #314). It also shows below the limit while the app's own downloads wait for space, with the limit read, since they won't download overnight then either: "New videos won't download overnight until there's room." and "Raise limit".
- **The background-sync spec's "The app's downloads work quietly"** allows this one notification. The app's downloads still run with none.

Left for other changes:

- #62's progress notification for the app's overnight downloads. This change's notification is separate and small, and #62 may fold it in.
- A way to download a waiting video now, past the limit, other than the existing one: pausing it and tapping "Resume" makes it the user's download, which ignores the limit, as the background-sync spec already says.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `downloads`: the space wait, the Downloads rows' words, the storage card's glyph and its message below the limit, and the notification.
- `inbox`: the storage-limit banner, and the rows' "Waiting for space".
- `background-sync`: the app's downloads may show the notification that says they wait for space.
- `player`: the video screen's download chip says "Waiting for space".

## Impact

- `:core:database`: a nullable column on `downloads` for the time a download began to wait for space, and the queries that set and clear it. The database stays at version 1 before the first release, as AGENTS.md says, so the schema file changes with no migration.
- `:core:data`: DownloadQueue's call that puts a download back to wait for space, the space wait as a Flow on DownloadsRepository, the clears on a limit change and on a removal. `:core:model`: the space wait and `DownloadStatus.Waiting`'s mark.
- `:core:download`: DownloadOutcomes' `waitForSpace` calls the queue's new call instead of `backToWaiting`, a one-line change. No run logic changes. The notification, a copy of the `pause_circle` drawable for its small icon, and the class that posts and takes it away, started at the process's start.
- `:core:ui`: the rows' words and glyph. `:core:designsystem`: the `pause_circle` glyph and the Banner's second, tonal action.
- `:feature:downloads-logic` and `-ui`: the rows and the card. `:feature:player-logic` and `-ui`: the chip's new state. `:feature:inbox-logic` and `-ui`: the banner, its intents and its actions.
- `:app`: the inbox's two new actions, and opening Settings or Downloads from the notification's actions.
- Strings, previews, screenshot tests and their reference images; reducer, ViewModel, repository and DAO tests.
- docs/architecture.md, a dated note in ADR 0005 that #310 now tells the user, a dated note in ADR 0012 that this notice is separate from #62's and doesn't make the overnight job a foreground one, PRIVACY.md's notification sections, docs/testing.md's hand check, and AGENTS.md's product rule "User data stays on the device", which names the notification's limit and count as a second exception, quoting answer 3. openspec/config.yaml's copy of that rule gets the same.
- No new dependency. Nothing is sent anywhere.
- One pull request that closes #310 and archives this change as its last commit.

## The maintainer's answers

Answered by the coordinating session under the maintainer's delegation of December 1, 2026, on December 7, 2026, in a cross-session message, about this change at 50f83215.

1. Question: "(users see; words) [the row, banner, notification and storage card words listed in proposal.md] Accept the words? Recommended: yes." Answer: "Yes, accept": "the words, as listed, for the rows, the banner, the notification and the storage card. The at-limit message also covers #318's new case (phone full and limit reached)."
2. Question: "(bending a spec rule): background-sync's "The app's downloads work quietly" says they show no notification. It becomes: no notification while they run; the one silent "Downloads paused" notification when they wait for space. Posted once per wait, by a process-long observer started in DewfallApplication; gone when the wait ends; a swiped one stays away until a later night's wait; opening the app never reposts it. Accept? Recommended: yes." Answer: "Yes, accept": "the background-sync bend. There is still no notification while the app's downloads run, and one silent "Downloads paused" notification once per wait."
3. Question: "(privacy): the notification shows the limit and the count of waiting videos, never a title. Apps with notification access can read those two numbers. Lock screen shows only "Downloads paused" (VISIBILITY_PRIVATE + public version). PRIVACY.md's notification section says so. Accept? Recommended: yes. (Alternative: no numbers in the notification at all.)" Answer: "Yes, accept": "the limit and the count in the notification, never a title, and only "Downloads paused" on the lock screen. PRIVACY.md says so."
4. Question: "(scope): the video screen's download chip (:feature:player-logic/-ui, not my files) keeps "Waiting to download" for such a video; the inbox, Downloads, channel page and Search YouTube rows say "Waiting for space". OK to leave the chip, with a drafted follow-up issue in the notes folder? Recommended: yes." Answer: "Include it here instead": "no other session is in `:feature:player-logic`/`-ui`, and #310 must land before release anyway, so make the video screen's chip say "Waiting for space" too, rather than leaving a follow-up. If it turns out bigger than a small change, tell me and draft the follow-up instead."
5. Question: "(scope): the notification's two actions need :app to open Settings/Downloads from an intent extra (MainActivity onCreate/onNewIntent). Include them here (design has them) rather than leaving to #62? Recommended: include." Answer: "Include": "the two notification actions and `:app`'s intent handling."
6. Question: "approve the change as a whole. Recommended: approve." Answer: "Approve" "the change as a whole."

Question 1 listed these words: rows "Waiting for space"; inbox banner "Downloads paused at your 10 GB limit. 3 new videos are waiting for space.", "Downloads paused near your 10 GB limit. 3 new videos are waiting for space.", "Downloads paused because Dewfall can't check its storage right now. 3 new videos are waiting.", "1 new video is waiting for space." / "1 new video is waiting.", "Raise limit", "Manage downloads"; notification "Downloads paused", "Storage is full at your 10 GB limit. 3 new videos are waiting for space.", "Storage is nearly full at your 10 GB limit. 3 new videos are waiting for space.", "Dewfall can't check its storage right now. 3 new videos are waiting."; the storage card's existing message with the `pause_circle` glyph, also below the limit while the wait holds.

7. Asked on December 7, 2026, after agreeing #61's tries with its session, about this change after 4cb57702. Question: "(a) A wait that goes on across nights is one wait. A notification the user swiped away doesn't come back on the next night if nothing freed room or changed the limit. It shows again only after the wait ended (a finished app download, a pause/cancel/remove/failure of the waiting download, a cancel or removal of any download including #64's cleanup, or a limit chosen) and a new one began. Your Q2 answer said a swiped one "stays away until a later night's wait". (b) If a try finds room with no user action, the banner and notification keep saying "Downloads paused" until that download finishes, while its row says "Downloading". [...] New scenarios: "Tries that find no room" [...] "A try that finds room" [...] Accept (a) and (b)? Recommended: yes." Answer: "Yes, accept (a) and (b)", with the two new scenarios, and: "(a) One wait across nights is better for users: the banner still shows, and a swiped notification doesn't nag every night. Reword my Q2 quote in the PR to match the new behavior and cite this answer. (b) Accepted as a rare case. One suggestion, only if it's cheap and stays out of VideoDownloader: end the wait when the marked row's stored bytes grow past what they were when it was marked. That is a sign its file really started, which the observer or the DAO can see without a write in VideoDownloader. If it isn't clean, keep (b) as you proposed and name it in the design." Answered by the coordinating session under the maintainer's delegation of December 1, 2026, in a cross-session message.

Answer 7 replaces answer 2's "until a later night's wait": a swiped notification stays away until a later wait begins, and one wait may span several nights. The change takes answer 7's suggestion, so a try that finds room ends the wait with its first new bytes, and the scenario "A try that finds room" says so.

8. Asked on December 7, 2026, after the first plan check, about this change at f15f0e50. Question: "(1) Only a HIGHER limit chosen in Settings ends the wait for space. A lower or equal one keeps it, because it can't make room. Before, any limit chosen ended it, so lowering 10 GB to 5 GB with 8 GB in use hid the banner, the notification and the row words until the next night, though nothing could download. New scenario "Lowering the limit": WHEN the app's downloads wait for space at a 10 GB limit and the user chooses 5 GB THEN they still say "Waiting for space", and the banner and the notification stay. Accept? Recommended: yes." Answer: "Yes, accept". "Only a higher limit chosen in Settings ends the wait for space; a lower or equal one keeps it, with the new scenario "Lowering the limit"." Answered by the coordinating session under the maintainer's delegation of December 1, 2026, in a cross-session message. With it, the coordinating session said that AGENTS.md's second exception names exactly the limit and the count in the "Downloads paused" notification, and quotes answer 3 with its date, as the media session exception does.

The chip in answer 4 takes one new state in `:feature:player-logic`, so it stays here.
