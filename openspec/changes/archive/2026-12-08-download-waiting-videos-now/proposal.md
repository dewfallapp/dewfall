# Proposal

## Why

Phase 7's roadmap asks for a "Fallback when the app opens: offer to download missing videos now or to stream them" (#67). The design brief says the inbox should "Offer to download now, or stream, videos the overnight run missed."

When the user opens the app in the morning, some of the videos that the app queued by itself may still wait: the phone was unplugged before the night's downloads ended, the Wi-Fi dropped, YouTube didn't load, or the app's own downloads wait for space. Today their rows say "Waiting to download" or "Waiting for space" and offer no button, in the inbox and on the video screen. The only way to download one now is to pause it on the Downloads screen and then resume it, which the background-sync spec already makes the user's download. A video the app never queued, such as one that the user's daytime check found, already shows the "Download" button. Every row already streams on a tap.

## What Changes

- **What counts as missing.** A video that the inbox shows, whose download the app queued by itself, and that still waits: "Waiting to download", or "Waiting for space" while the app's own downloads wait for space (answer 1). Videos that the app never queued keep today's "Download" button.
- **The inbox's rows.** Such a row keeps its true words, "Waiting to download" or "Waiting for space", and gains the design system's outlined download button at the end of its meta line, which a screen reader hears as "Download now" (answer 2). No size shows, because the size is unknown before the formats are chosen. No banner, dialog or anything to dismiss: the offer sits on the rows, calm, and goes when the download starts.
- **What "Download now" does.** The download becomes the user's, as the background-sync spec's "A download of the app's that the user touches becomes the user's" already says for a paused or failed one (answer 3). It goes after the user's other downloads, starts right away on any connection, charging or not, as a tapped download does (ADR 0010), keeps the bytes it has, and ignores the storage limit, as any tapped download does. A row that waited for space then no longer counts in the storage banner's count, and when it was the last one, the banner and the "Downloads paused" notification go, as the downloads spec already says for "none of the app's own downloads is left to wait".
- **Streaming.** No new UI (answer 4). A tap on the row opens the video screen, which streams the video in the existing player, as today. The app's download stays queued. If the user watches the video to the end, it leaves the inbox, and the app removes its waiting download, as the background-sync spec's "A queued video that leaves the inbox isn't downloaded" already says.
- **The video screen's chip.** For a download that the app queued and that waits, the chip keeps its words, "Waiting to download" or "Waiting for space", and becomes clickable with the same result, so a missed video opened from the inbox can be downloaded there (answer 5). A screen reader hears its words and the action "Download now". A waiting download that the user asked for keeps its chip that isn't clickable.
- **The downloads spec's "The user can download a video"** says that asking again for a waiting video changes nothing. It now says so only for a download the user asked for.

### Why the rows don't say "Missed last night"

The design's Inbox frame shows "Missed last night" on such a row, with "Download now, 820 MB". This change keeps the row's own words instead, because they are always true, and "last night" isn't: the app's check, which queues its downloads, runs whenever the phone charges on an unmetered network, so it can also queue them during a daytime charge, such as on office Wi-Fi at 09:00, as the background-sync spec's "A morning charge after a stopped night" shows. The size is left out because a download that hasn't chosen its formats has no size yet. The coordinating session chose this on December 8, 2026 (answer 2).

The design system's VideoRow gives "Waiting for space" no control, and the inbox spec that #310 merged says "and no button". This change gives such a row the "Download now" button too, because a tapped download ignores the limit, so it is the one way to download that video before the wait ends, other than pausing and resuming it on the Downloads screen (answer 1).

Left for other changes:

- The design's card line "2 of 2 downloaded" and "Not downloaded yet", where the inbox now shows "2 videos".
- The design's footer "That's everything from last night." with "Next downloads tonight, on Wi-Fi while charging", where the inbox now says "That's everything for now."
- The design's offline inbox: "You're offline. Downloaded videos still play." and a row's "Can't stream right now".
- The Downloads screen, which keeps "Pause" and "Cancel" for the app's waiting downloads.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `background-sync`: the app's waiting downloads offer "Download now" in the inbox and on the video screen, and a tap makes them the user's.
- `downloads`: asking for a video whose download the app queued and that waits makes it the user's, instead of changing nothing.
- `inbox`: the waiting rows' download button for the app's downloads.
- `player`: the video screen's chip for the app's waiting downloads is clickable.

## Impact

- `:core:database`: DownloadDao's `requeue`, the write behind a tap on a paused or failed download, also takes a WAITING row that the app queued. No schema change.
- `:core:model`: `DownloadStatus.Waiting` says whether the app queued the download. `:core:data`: `toStatus` fills it in.
- `:core:ui`: `DownloadStatusControl` shows the download button, heard as "Download now", for the app's waiting downloads, and its new string.
- `:feature:player-logic` and `-ui`: the chip's waiting states say whether a tap downloads now, and DownloadChipView makes them clickable.
- `:feature:inbox-ui`: previews and screenshot tests of the rows. The inbox's ViewModel already sends a row's download tap to `DownloadsRepository.download`, which needs no change.
- Tests: DAO tests on an emulator, repository, `chipOf` and reducer tests, previews and screenshot tests.
- docs/architecture.md's "The user's touch", and a hand check in docs/testing.md.
- No new dependency. Nothing is sent anywhere that a tapped download doesn't already reach. No new log line.
- One pull request that closes #67 and archives this change as its last commit.

## The maintainer's answers

Answered by the coordinating session under the maintainer's delegation of December 1, 2026, on December 8, 2026, in a cross-session message.

1. Question: "Q1 What counts as missing: (A, Recommended) inbox videos whose download the app queued by itself and that still wait, including "Waiting for space". Never-queued videos keep today's Download button. (B) A only, without "Waiting for space" rows." Answer: "A. Missing means the inbox videos whose download the app queued itself and which still wait, including "Waiting for space"."
2. Question: "Q2 How it is offered: (A, Recommended) per row, calm, nothing to dismiss: the row keeps its true words "Waiting to download" / "Waiting for space" and gains the outlined download button, heard as "Download now". No size (unknown before formats are chosen). (B) Row words "Missed last night" as the design shows; but the app's check can also queue at a 09:00 office charge, so "last night" is sometimes false. (C) An inbox banner on open, "3 videos didn't download last night", with "Download all now" and "Not now"." Answer: "A. Per row, the row keeps its true words and gains the outlined button, heard as "Download now". No size, no banner. Record in the spec why it departs from the design's "Missed last night": the check can also queue during a daytime charge."
3. Question: "Q3 What "Download now" does: (Recommended) the download becomes the user's, as the background-sync spec's "touches becomes the user's" rule: it goes behind the user's other downloads and starts right away on any connection, charging or not, in the user-initiated job (ADR 0010), and ignores the storage limit like any tap. A row that waits for space drops out of the banner's count. OK?" Answer: "OK, as you described."
4. Question: "Q4 Stream: (Recommended) no new UI: a row tap streams in the existing player, as today; the app's download stays queued, and if the user watches it to the end, the existing rule removes it from the queue. OK?" Answer: "OK. No new UI."
5. Question: "Q5 The video screen's chip for such a download, now "Waiting to download", not clickable: (A, Recommended) make it clickable with the same "Download now" result, so a missed video opened from the inbox can be downloaded there. (B) Inbox only." Answer: "A. The video screen's chip becomes clickable with the same result."
6. Question: "Out of scope unless you say otherwise: the design's card line "N of M downloaded"/"Not downloaded yet", the footer "That's everything from last night", the offline "Can't stream right now", and the Downloads screen (it keeps pause/cancel). Plan: one PR (data + inbox + chip), well under 1500 lines." Answer: "Out of scope: OK as you listed. If you think the design's card line, its footer or the offline "Can't stream right now" are worth building later, draft follow-up issues in the notes folder and I'll file them. One PR is fine."
7. Question: "Q1 (the race): The design said a tap that lands just after the app's run claims the row makes the app's run yield for a moment. That is wrong. `start()` schedules a run only when a download of the user's waits (QueueScheduler.scheduleWaiting reads hasQueued(), which reads only by_app=0 rows). With no such download, the tap starts nothing: the row says "Downloading" with its ring as the app's and goes on under the app's conditions. If the app's run stops (for example an unplug), the row shows "Download now" again. The spec's "may stop for a moment" scenario still holds. I corrected design.md, architecture.md, ADR 0010 and testing.md to match the code; no code changes. Does your approval stand with this wording?" Answer: "Yes, stands (Recommended)", with: "The approval at ae4d53e3 stands with the wording corrected to match the code. Keep a test that pins it: a tap on a row the app's run already claimed leaves by_app=1 and schedules nothing."
8. Question: "Q2 (the chip's look): The clickable "Waiting to download" / "Waiting for space" chip has the same outline as the static chip. Only its label is brighter (onSurface instead of onSurfaceVariant). So a sighted user can't tell it can be tapped; the design's "outline and ripple" claim was wrong." Answer: "Primary glyph (Recommended)", with: "This replaces my earlier acceptance of an onSurfaceVariant glyph. Update design.md's reason, re-record the chip screenshots, and look at every changed image before you commit it."
