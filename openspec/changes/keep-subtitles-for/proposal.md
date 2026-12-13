# Proposal

## Why

Since #70, Dewfall keeps the subtitles of every video the user watches or downloads, with the video's title and channel, and nothing ever deletes them. The roadmap's Phase 8 task "Setting to keep subtitles only for the last few months" ([#75](https://github.com/dewfallapp/dewfall/issues/75)) lets the user choose to keep them for a while only, and the design brief asks for "How long to keep subtitles, forever by default" on the Settings screen. The Settings design already shows the row: a "Subtitles" card with "Keep subtitles for", "Saved subtitles make watched videos searchable." and the value "Forever".

## What Changes

- **The Settings row.** A new "Subtitles" section sits between "Cleanup" and "Your data", with one card and one row: "Keep subtitles for", "Saved subtitles make watched videos searchable." under it, and the chosen value at its end, as the design shows. It works like the "Storage limit" row, because the design draws it the same way, a row with its value at the end, and not as the Cleanup card's radio group. Tapping it opens a dialog titled "Keep subtitles for" with "3 months", "6 months", "1 year" and "Forever", in that order, the chosen one marked, and "Cancel". The choice is "Forever" until the user picks another (question 1).
- **What the age counts from.** When the subtitles were saved, the time #70 already keeps with every saved video for this purpose. That is when the video was watched or its download finished, whichever saved them first (question 2).
- **The lengths.** "3 months" is 90 days, "6 months" 180 days and "1 year" 365 days, counted back from the start of the overnight run that deletes (question 1).
- **When old subtitles are deleted.** Only in the overnight work, right after its cleanup of downloads, on its conditions, while the phone charges on an unmetered network. A shorter choice in Settings deletes nothing at once: the next overnight run deletes what is older than it, so a mistaken tap can be taken back the same day. Nothing of it runs outside the overnight conditions, so no product or architecture rule bends (question 3).
- **What is deleted.** A saved video's whole record: its lines and the record that holds its title, channel, track and time of saving, so the phone no longer holds that the video's subtitles were ever saved. The records of videos found to have no subtitles, or to be unavailable, go too once their last try is older than the choice, because they also name a watched video. A save that still waits for a try stays, whatever its age; a waiting save whose tries ran out goes once its last try is older than the choice (question 4).
- **Watching a deleted video again.** It is a video with no saved subtitles again, so marking it watched, or downloading it again, saves its subtitles anew, with a new time of saving. Nothing else fetches them again (question 5).
- **The export file.** It carries the choice, like the other three settings, because it is a choice the user made and the file exists to move their choices to a new phone. Adding a key raises the file's version to 2, as ADR 0014 asks. Dewfall still reads version 1 files, which nightly builds wrote; a version 1 file says nothing of the choice, so its import leaves the phone's choice as it is (question 6). Saved subtitles themselves stay out of the file, as before.
- **Privacy.** The choice stays on the phone, in the settings store, and leaves it only in an export file. Deleting sends nothing. The log may say how many videos' subtitles a run deleted, never which, and never the choice.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `settings`: the "Subtitles" card and its dialog; the default when the settings can't be read; "Your data" now sits under the "Subtitles" card; the log holds no subtitle choice.
- `transcript-search`: saved subtitles and the records without subtitles are deleted when they are older than the choice; a deleted video is saved again when watched or downloaded again; the export-file requirement no longer promises an unchanged version.
- `background-sync`: each overnight run deletes old subtitles right after its cleanup.
- `data-export`: the file holds the subtitle choice; version 2; a version 1 file keeps the phone's choice.

## Impact

- `:core:model`: the choice and its lengths.
- `:core:data`: the setting in the settings store, its repository, the deletion step, and the import's write of the file's choice.
- `:core:database`: one delete-by-age query in SubtitlesDao, and its DAO test. No table or schema changes.
- `:core:download`: the overnight run calls the deletion step after cleanup.
- `:core:exportfile`: version 2 of the file, and a reader for version 1.
- `:feature:settings-logic` and `:feature:settings-ui`: the card, the dialog, their intents, the reducer and the ViewModel, strings, previews and screenshot tests.
- Docs: docs/architecture.md (the settings store's keys, the overnight run's steps, the export file), ADR 0014's format example with a dated note, ADR 0012's list of the run's steps with a dated note, and PRIVACY.md's settings and export lines.
- No new dependency. No new permission. No request leaves the phone.

## The maintainer's answers

On December 13, 2026, by cross-session message, the coordinating session was asked "#75: approve the OpenSpec change keep-subtitles-for, with the six choices below?", with questions 1 to 6 as design.md gives them and the options "Accept all (Recommended)" / or answer per question. It answered: "#75: "Accept all (Recommended)". The OpenSpec change keep-subtitles-for is approved with Q1-Q6 as you proposed them. Answered by the coordinating session under the maintainer's delegation of December 1, 2026, on 2026-12-13, by cross-session message."

Answered by the coordinating session under the maintainer's delegation of December 1, 2026.
