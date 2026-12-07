# Proposal

## Why

Phase 7 downloads new videos every night, and nothing deletes them yet, so the downloads only grow until the storage limit stops them. docs/roadmap.md's "Decisions already made", item 6, and [ADR 0005](../../../docs/adr/0005-download-deletion-rules.md) set the rules: a video counts as watched at about 90 percent, and the following night's cleanup deletes it; the user can switch this to right away, after a week or never; a kept video is never deleted; and clearing unwatched videos after two weeks is an optional setting. The roadmap's Phase 7 task "Deletion rules and settings" ([#64](https://github.com/dewfallapp/dewfall/issues/64)) asks for them. The phase is done when "yesterday's watched videos are gone".

## What Changes

- **A Cleanup card on the Settings screen**, under "Overnight downloads", as the "Settings" frames show. Its section title is "Cleanup". The card's first part is "Delete watched videos" with four choices in a radio group, in this order: "The next night", "Right away", "After a week" and "Never". "The next night" is chosen until the user chooses another. Its second part is a switch, "Clear unwatched videos after two weeks", with "Removes downloads you haven't opened in 14 days." under it, off until the user turns it on. Both stay in the settings file on the phone (ADR 0013).
- **What cleanup deletes.** Only finished downloads, the user's and the app's own alike: the video's files, its saved thumbnail and its row, the same as the Downloads screen's "Remove". The video's watch state and its Keep mark stay, and the app never downloads it again by itself, as the background-sync spec already says of any video that had a download. A waiting, paused or failed download is never deleted by cleanup.
- **When a watched video's download is deleted.** "Watched" is the mark that playback sets at about 90 percent, or that the user sets by hand, and the time counts from when it was set.
  - "The next night": by the app's overnight work, in its first run at least 12 hours after the video was marked watched. So a video watched in the day is gone the next morning, and one watched late at night stays through the next day.
  - "After a week": by the app's overnight work, in its first run at least 7 days after the mark.
  - "Never": cleanup never deletes a watched video.
  - "Right away": as soon as the video is marked watched and the player no longer holds it: when another video opens, the mini player is closed, or playback ends with the app. Today only the video screen marks a video watched by hand, and its video is the player's, so a mark by hand also waits until the player lets go. Choosing "Right away" deletes every watched download that the player doesn't hold, at once. This runs whenever the app runs, not only overnight, which bends ADR 0005's note that cleanup runs only in the overnight job, so ADR 0005 gets a dated note.
- **Clearing unwatched videos.** When the switch is on, the app's overnight work also deletes a finished download whose video isn't marked watched, that finished at least 14 days ago, and that wasn't played or marked in the last 14 days. The video stays in the inbox, and streams when tapped.
- **What is never deleted.** A kept video. The video that the player holds, whatever the rule. Anything at all while the settings can't be read, or while the Keep marks or the watch states can't be read: a failed read deletes nothing, and the next run tries again.
- **Cleanup runs before the night's downloads**, in every run of the overnight work, so the space it frees counts for that night's downloads under the storage limit.
- **Nothing tells the user that cleanup ran.** The download leaves the Downloads screen as a removed one does. The overnight notification (#62) may count it later.

Left for other changes:

- The Subtitles, Your data, Updates and Help cards of the "Settings" frames (Phase 8, #68, after release).
- Saving subtitles before a watched video's files go (Phase 8). Today a watched video has no saved subtitles, so cleanup loses none.
- The overnight notification's words (#62) and the "waiting for space" words (#310).
- Retries of the overnight work (#61), which runs in the same worker.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `cleanup`: the deletion rules, when each runs, what it deletes and what it never deletes, and that cleanup stays private. Its Purpose says the rules join it with #64, which this change does.
- `settings`: the Cleanup card, its radio group and its switch, their defaults, and what the screen shows while the settings can't be read.

## Impact

- `:core:model`: the four choices of "Delete watched videos".
- `:core:data`: a repository for the two cleanup settings in the settings store, with a read for the screen that falls back to the defaults and a read for cleanup that says when they can't be read; a Cleanup class that picks and deletes the downloads, in one transaction with the Keep marks and the watch states.
- `:core:database`: DownloadDao queries that select and delete the downloads each rule allows, inside one transaction. No schema change: the rules read `downloads.updated_at`, which is a finished download's finish time, and `watch_state`.
- `:core:playback`: WatchProgress exposes the video the player holds, so cleanup can leave it alone. Nothing else in playback changes.
- `:core:download`: the overnight run calls cleanup before its downloads. #61 works in the same file, so the hook stays one call.
- `:app`: starts the "Right away" cleanup in the app-wide scope at each start of the process.
- `:feature:settings-logic` and `-ui`: the Cleanup card, its state, intents, reducer and tests, previews and screenshot tests.
- No new dependency. Nothing is sent anywhere.
- docs/architecture.md (the settings store's keys, cleanup in "Downloads and cleanup", the overnight work's steps), a dated note in ADR 0005, docs/testing.md's hand check.
- One pull request that closes #64 and archives this change as its last commit.

## The maintainer's answers

Answered by the coordinating session under the maintainer's delegation of December 1, 2026, on December 7, 2026, in a cross-session message, about this change at fd9f4d32.

1. Question: "(Users would see) Settings gets a "Cleanup" section under "Overnight downloads", as the Settings frames show: heading "Delete watched videos", radio group "The next night" (default) / "Right away" / "After a week" / "Never"; then a switch row "Clear unwatched videos after two weeks" with "Removes downloads you haven't opened in 14 days.", off by default. Until the settings are read: no choice marked, switch off, nothing tappable. Unreadable settings file: screen shows the defaults. Accept the words and defaults? Recommended: yes." Answer: "Yes, accept." The words and defaults match the design brief's Settings line.
2. Question: "(Users would see) "The next night" = the overnight run deletes a watched video's finished download in its first run at least 12 h after the video was first marked watched (watched in the day: gone by morning; watched at 23:00: stays through the next day). "After a week" = first overnight run at least 7 days after the mark. Time counts from the first mark (a rewatch doesn't postpone; unmark+mark restarts it). Accept? Recommended: yes." Answer: "Yes, accept." "The next night" means the first overnight run at least 12 h after the first mark, and "After a week" the first run at least 7 days after it. A rewatch doesn't postpone; unmarking and marking again restarts the count.
3. Question: "(Changing ADR 0005's note "Cleanup still runs only in the overnight job") "Right away" = deleted as soon as the video is marked watched AND the player no longer holds it (another video opens, the mini player is closed, or playback ends with the process), any time, any network, charging or not; it only deletes local files/rows, sends nothing. It waits for the player because Media3 reopens the file on a seek, which would fail mid-video. Choosing "Right away" deletes every watched finished download not in the player at once. Dated note in ADR 0005. Accept? Recommended: yes." Answer: "Yes, accept." "Right away" deletes as soon as the video is marked watched and the player no longer holds it, at any time and on any network, because it only deletes local data and sends nothing. Choosing it deletes all such downloads at once. Add the dated note.
4. Question: "(Users would see) "Clear unwatched videos after two weeks", when on: the overnight run deletes a finished download whose video isn't marked watched, that finished >= 14 days ago, and that wasn't played, position-saved or marked/unmarked in the last 14 days. The video stays in the inbox and streams; the app never re-queues it (existing download-history rule). Accept? Recommended: yes." Answer: "Yes, accept." The two-week rule as defined, off by default. The video stays in the inbox, and the app never queues it again.
5. Question: "Scope of deletion: only finished downloads, the user's tapped ones and the app's own alike; deleting = files + thumbnail + row, like Downloads "Remove"; watch state and Keep mark stay. Never deleted: a kept video (marks read inside the same transaction as the delete, per #65's notes), the video the player holds, anything while the settings / Keep marks / watch states can't be read (an unknown stored value counts as unreadable). Cleanup runs before the downloads in every overnight run; a failing cleanup doesn't stop the downloads. Nothing tells the user it ran (until #62). Logs only the count. Accept? Recommended: yes." Answer: "Yes, accept." The scope, what is never deleted, cleanup before the downloads with no block on them, no notice to the user until #62, and logging the count only.
6. Question: "(Weaker safety, known risk) ADR 0013's corruption handler replaces an unparseable settings file with empty settings, so a user who chose "Never" would get "The next night" back and watched (not kept) downloads would go the next night. Rare; avoiding it needs a second store. Accept the risk, named in ADR 0005's note and the PR? Recommended: yes." Answer: "Yes, accept the risk", named in ADR 0005's note and the pull request. A follow-up issue is drafted: cleanup could skip a run right after ADR 0013's handler has replaced the settings file, for example with a marker the handler writes. It isn't built here.
7. Question: "(Other sessions' areas) Two small touches outside my listed files: (a) OvernightWork.kt's overnightRun gets one cleanup call between the check and the downloads, plus OvernightWorker/DownloadWorkerFactory passing it; #61 works in that file, and I'll tell #61's session before pushing. (b) :core:playback's WatchProgress exposes the player's current video as a StateFlow (bound to a new HeldVideo interface in :core:data); no other session is in :core:playback. OK? Recommended: yes." Answer: "Yes, OK" to (a) and (b). For (a), #61's session is told now, so the two agree on the shape of `overnightRun`. Whoever merges second rebases.
8. Question: "Approve the change as a whole (proposal, cleanup + settings deltas, design, tasks; validates --strict)? Recommended: approve." Answer: "Approve."
