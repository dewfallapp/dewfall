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
