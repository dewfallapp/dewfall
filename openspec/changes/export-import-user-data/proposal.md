# Proposal

## Why

Dewfall has no account, and its data stays on the phone: Android's backups and phone transfers leave all of it out (PRIVACY.md). So a lost or replaced phone means lost subscriptions, watch history and Keep marks. The roadmap's Phase 7 task "Export and import of all user data to a single file" ([#68](https://github.com/dewfallapp/dewfall/issues/68)) is the planned way to move them, and its guide says why: "Without it, a lost phone means lost subscriptions, notes and history." The design brief lists "Data export and import" among the settings, and the "Settings" frames have its card.

## What Changes

- **A "Your data" card on the Settings screen**, after the "Cleanup" card, as the "Settings" frames have it: "Export data", "Save Dewfall's data to a file.", and "Import data", "Restore from an exported file.". The frames' other cards, "Subtitles", "Updates" and "Help", stay for their own tasks.
- **Export.** Tapping "Export data" opens Android's file picker to create a file, named like `dewfall-data-2026-12-08.json`, in a place the user picks. Dewfall writes one JSON file there with:
  - the subscriptions: each channel's ID, name and time of subscribing;
  - the watch state: each video's resume position, the time it was marked watched, if it was, and the time of the last change;
  - the Keep marks: each kept video's ID and the time it was kept;
  - the list of videos that had a download, which stops the app from downloading them again by itself, except the videos whose download is on the phone or waits or runs, so a new phone can download them again overnight (question 1);
  - the settings: the storage limit, when watched videos are deleted, and whether unwatched videos are cleared after two weeks.
  When the file is written, the screen says "Data exported.". When it can't be, the screen says so, and nothing on the phone changes.
- **Left out of the file**: downloaded videos and their thumbnails, the channels' saved pictures, the saved details of videos (titles, lengths, thumbnail links), the download queue, whether onboarding ended, and the wait for space. A check for new videos fills the details and pictures again on the new phone. Downloaded files are large and belong to that phone.
- **Import.** Tapping "Import data" opens the file picker. Dewfall reads the file the user picks and, before it changes anything, asks "Import data?" with what the file holds, such as "42 channels, 310 videos you watched or started and 5 kept videos", and says what importing does. Importing adds what the file holds to what the phone has and removes nothing (question 3):
  - a channel the phone doesn't subscribe to is subscribed, with the file's time of subscribing, so the inbox shows that channel's videos since then once a check saves them, though older videos the user had started may not come back, because a check saves only each channel's latest uploads;
  - for a video in both, the watch state that changed last wins;
  - a kept video stays kept, with the earlier of the two times;
  - the list of videos that had a download gains the file's;
  - the file's settings replace the phone's.
  Then the screen says "Data imported.". A file that isn't a Dewfall export, is damaged or is too large changes nothing, and the screen says it can't read the file. A file from a newer version of Dewfall changes nothing, and the screen says to update the app.
- **A file format with a version of its own** from the start, number 1, apart from the database's version. A later Dewfall reads every older version that a public release wrote, and refuses a newer one. Because later versions must keep reading these files, the format gets ADR 0014 (question 5).
- **Privacy.** The file goes only where the user picks, through Android's file picker, which may be a folder on the phone or a cloud drive app the user chooses. Dewfall sends it nowhere else and reads it only when the user picks it. The file isn't encrypted: whoever has it can read the user's channels and history. PRIVACY.md says so, and its line about the list of videos that had a download, which waited for this task, now says the export carries it.

## Capabilities

### New Capabilities

- `data-export`: what the export file holds, how the app writes it, how it reads a picked file and merges it into the phone's data, the file's version, and what stays private. The roadmap's and the OpenSpec config's list of spec areas already names `data-export`.

### Modified Capabilities

- `settings`: the Settings screen shows the "Your data" card, and the screen's privacy requirement allows the export file.
- `subscriptions`: "What Dewfall keeps stays on the phone" allows the export file the user picks as the one place, besides YouTube, that subscriptions and watch state go.
- `player`: "Video details stay private" allows the export file the user picks to hold a video's ID with its watch state, Keep mark and whether it had a download.
- `background-sync`: "The app never queues a video that had a download" allows the export to carry the list, and says an import adds to it.

## Impact

- A new plain Kotlin/JVM module, `:core:exportfile`: the file's format, its version, the writer and the reader with their limits, and their tests. It has no Android imports, like `:core:takeout`. It uses kotlinx.serialization's JSON, which already ships through `:core:database`, so no new dependency.
- `:core:database`: reads of every row the file carries, and one transaction that merges an import, with DAO tests. No schema change.
- `:core:data`: a repository that writes the export to a picked file and reads and imports a picked file, through ContentResolver, and that reads and writes the three settings through the repositories that own them.
- `:feature:settings-logic` and `-ui`: the "Your data" card, the pickers, the "Import data?" dialog and the messages, with reducer tests, previews and screenshot tests.
- docs/adr/0014 (new), docs/architecture.md (modules, the export and import), AGENTS.md's module list, PRIVACY.md, docs/testing.md's hand check.
- Two pull requests: the first adds `:core:exportfile`, the database reads and the import transaction, and the repository, with no screen, and says "Part of #68"; the second adds the Settings card, PRIVACY.md and the hand check, closes #68 and archives this change as its last commit.

## The maintainer's answers

Answered by the coordinating session under the maintainer's delegation of December 1, 2026, on December 8, 2026, in a cross-session message, about this change at 4cec33a9.

1. Question: "(Users would see; privacy) What the file holds: subscriptions (channel ID, name, time subscribed), every watch_state row (position, watched at, last change), Keep marks with kept_at, download_history, and the 3 settings (storage limit, delete watched, clear unwatched). Left out: downloaded files, thumbnails, channel pictures, saved video details (a check refills them), the download queue, onboarding_ended, space_wait. download_history rule: export it EXCEPT videos whose download row is DOWNLOADED/WAITING/DOWNLOADING, so a new phone may download those again overnight; PAUSED/FAILED/removed stay in the list. Accept? Recommended: yes. (Alt: whole history, or none.)" Answer: "Yes, accept the contents as listed, including the download_history rule."
2. Question: "Format: one UTF-8 JSON file, not zipped, {"format":"dewfall-export","version":1,...}, suggested name dewfall-data-YYYY-MM-DD.json, 32 MiB read cap, strict body (unknown/duplicate/invalid -> not readable), stable names for settings values. App reads its own and every older version, refuses a newer one. Accept? Recommended: yes." Answer: "Yes, accept the format."
3. Question: "Import MERGES, never removes: channel not subscribed -> subscribed with file's name and time; for watch state the later change wins (phone's on a tie); Keep keeps the earlier time; history union; the file's settings replace the phone's. Idempotent, DB in one transaction, settings in one DataStore edit after it. Asked first with "Import data?" dialog and counts. Accept merge over replace? Recommended: yes." Answer: "Yes, merge, never remove. The file's settings replace the phone's, and the dialog says so."
4. Question: "(Users would see) Words. Card from the Settings frames: section "Your data", rows "Export data" / "Save Dewfall's data to a file." and "Import data" / "Restore from an exported file.". Dialog "Import data?" / "This file has 42 channels, 310 videos you watched or started and 5 kept videos. Dewfall adds them to what this phone has and removes nothing. The file's settings replace this phone's." / "Import" "Cancel". Snackbar messages: "Data exported.", "Couldn't save the file. Try again.", "Data imported.", "Couldn't import everything. Try again.", "Couldn't read this file. Pick a file that Dewfall exported.", "This file is from a newer version of Dewfall. Update Dewfall to import it.". Accept? Recommended: yes." Answer: "Yes, accept the words."
5. Question: "(ADR) A new ADR 0014 for the format (versioned, every older version readable forever, any format change raises the version). Accept? Recommended: yes." Answer: "Yes, write ADR 0014."
6. Question: "Onboarding: the "Bring your channels" step offers only Takeout (as its frames show), so a new-phone user finds Dewfall import only in Settings. File a follow-up issue (After release or Phase 9 onboarding polish) to offer "Import Dewfall data" in onboarding? Recommended: yes, I draft it in the notes folder." Answer: "Yes. Draft the onboarding follow-up in the notes folder with milestone "After release", and I'll file it."
7. Question: "(Privacy) The file is plain text, not encrypted; via the system picker it may go to a cloud drive app the user picks. PRIVACY.md says what it holds, that it isn't encrypted, and that Dewfall reads a file only when the user picks it; its download_history line changes to say the export carries the list. Accept? Recommended: yes." Answer: "Yes, accept that the file is plain and unencrypted, with PRIVACY.md saying so."
8. Question: "Approve the change as a whole, in 2 PRs: PR1 data layer (new plain JVM module :core:exportfile, UserDataDao snapshot+merge, UserDataRepository, ADR 0014, architecture/AGENTS module list), "Part of #68", no user-visible change; PR2 Settings card, dialog, snackbars, PRIVACY.md, hand check, archive, closes #68. Recommended: approve." Answer: "Approve. This approves the OpenSpec change export-import-user-data as a whole at 4cec33a9, in 2 PRs: PR1 says "Part of #68", and PR2 closes #68 and archives the change."

## Changes since approval

The maintainer plan check of December 8, 2026 found these, which the approved commit 4cec33a9 doesn't have:

- The player spec's "Video details stay private" said a video's ID goes nowhere but YouTube, and listed the only copies kept outside the screen. The export writes video IDs to a file, so the change now modifies that requirement too, and lists `player` under Modified Capabilities.
- "The file says what it is and its version" now reads every older version "that a public release of Dewfall wrote", so the format can still change before the first release without keeping a reader for each draft, as the database's version 1 does.
- "A file that can't be read changes nothing" adds a list of more than 500,000 entries, which caps the objects a file of tiny entries could make.

## Answers after approval

9. Asked on December 8, 2026, after the first maintainer plan check, about this change at 09e5857f, in a cross-session message. Answered by the coordinating session under the maintainer's delegation of December 1, 2026, the same day, in a cross-session message.

   Question:

   > #68: the maintainer plan check (Fix first) changed the spec of export-import-user-data; approve the three changes at 09e5857f? Recommended: approve all.
   >
   > (a) New MODIFIED delta of the player spec's "Video details stay private", which said a video's ID goes nowhere but YouTube. It gains: "...and the ID, which an export the user starts SHALL write to the file the user picks, as the data-export spec says." and "Besides these copies, an export the user starts SHALL write the video's ID, with its watch state, its Keep mark and whether it had a download, to the file the user picks, and nothing else of the video.", plus scenario "An export": WHEN the user watched a video and exports, THEN the file holds the video's ID and its watch state, and none of its title, channel name, description, links or files.
   >
   > (b) Versions: "The app SHALL read a file of its own version and of every older version that a public release of Dewfall wrote" (was "every older version"), so the format may change before the first release without keeping a reader for each draft, like the database's version 1. Every format change still raises the version. This narrows answer 2's "App reads its own and every older version".
   >
   > (c) "A file that can't be read changes nothing" adds "has a list of more than 500,000 entries", so a 32 MiB file of tiny IDs (~2.4 million strings) can't exhaust the heap; same "Couldn't read this file..." message. 500,000 is 5x a heavy user's watch states.
   >
   > Other plan-check items were design/tasks only (no duplicate-key claim, @UserDataDispatcher, Espresso-Intents for the pickers, hand-check step). The onboarding follow-up draft is in the notes folder: 68-followup-issue-onboarding-import.md.

   Answer:

   > #68: I approve all three changes, (a), (b) and (c), which approves the revised OpenSpec change export-import-user-data as a whole at 09e5857f. It was answered by the coordinating session under the maintainer's delegation of December 1, 2026, on December 8, 2026, by cross-session message. (b) narrows answer 2, and I accept that.
   >
   > For (b), use AGENTS.md's definition of "public release": the first GitHub release, a pre-release included, published from a version tag. Nightly APKs and test-only tags don't count. Say it in the spec or ADR 0014, so files from nightly builds aren't promised a reader.

10. Asked on December 8, 2026, after the reviewer's first round on the first pull request, in a cross-session message. Answered by the coordinating session under the maintainer's delegation of December 1, 2026, the same day, in a cross-session message. It approves the data-export spec's two scenarios on the wait for space, "A higher limit ends the wait for space" and "A lower or equal limit leaves the wait", and the requirement that holds them, "A higher limit from a file ends the wait for space".

   Question:

   > #68 question (reviewer found it isn't in the approved change): when an imported file's storage limit is higher than the phone's, the import ends the wait for space, as a higher limit chosen in Settings does. That clears the "Downloads paused" notification and the banners, so the waiting downloads try again with the new limit. Accept it? I'd add one line to design.md's "The settings: one DataStore edit" and keep ADR 0013's note from implying the earlier approval covered it. Options: "Yes, accept (Recommended)" / "No, leave the wait as it is".

   Answer:

   > #68: "Yes, accept (Recommended)". It was answered by the coordinating session under the maintainer's delegation of December 1, 2026, on December 8, 2026, by cross-session message. Users see this, so also put it in the data-export spec as a scenario, not only in design.md. For example: WHEN the app's downloads wait for space at a 10 GB limit and the user imports a file whose limit is 20 GB, THEN the wait ends, "Downloads paused" and the banners go, and the waiting downloads try again. That spec addition is approved with this answer. A lower or equal limit leaves the wait as it is. Add a test for the raise case, and keep ADR 0013's note honest about when this was approved.

11. Asked on December 8, 2026, after the reviewer's second round on the first pull request, in a cross-session message. Answered by the coordinating session under the maintainer's delegation of December 1, 2026, the same day, in a cross-session message. It approves the reworded scenario "Cleanup after an import" and the new scenario "An imported mark older than the download" in the data-export spec.

   Question:

   > #68 question (reviewer round 2 found a spec conflict): the data-export scenario "Cleanup after an import" says an imported watched mark makes "Right away" delete the phone's download. But the cleanup spec's "A watched video downloaded again stays" applies the watched rules only to marks made after the download was asked for, and the merge keeps the file's watched_at. So when the old phone's mark is older than this phone's download request (e.g. watched on the old phone, downloaded on the new one before importing), the download stays. Options: (a) "Keep the cleanup rule (Recommended)": reword the scenario to "...imports a file that marks it watched after the download was asked for", and add a scenario "An imported mark older than the download": WHEN the file marks a video watched before this phone asked for its download, THEN the download stays, as "A watched video downloaded again stays" says. No code change. (b) "Count imported marks at import time": cleanup treats an imported mark as made at the import, which changes the cleanup spec and needs a new column or rule. Which?

   Answer:

   > #68: (a) "Keep the cleanup rule (Recommended)". It was answered by the coordinating session under the maintainer's delegation of December 1, 2026, on December 8, 2026, by cross-session message. Reword the scenario and add "An imported mark older than the download" as you proposed. That spec change is approved with this answer. Keeping a download is the safe side, because nothing is deleted by surprise. #330, which deletes a re-downloaded watched video after the user watches it again, already tracks the related case, so link it from the new scenario's design note. Add a test that an imported older mark leaves the download in place.

12. Asked on December 8, 2026, after CodeRabbit's review of the first pull request, in a cross-session message. Answered by the coordinating session under the maintainer's delegation of December 1, 2026, the same day, in a cross-session message. It approves the data-export spec's line on the file's settings during cleanup and the scenario of a failed save after the settings.

   Question:

   > #68 question (PR #338, CodeRabbit finding at FileUserDataRepository.kt:211): today an import saves the watched marks first and the file's settings second. "Right away" cleanup reacts to the marks and reads the cleanup setting at that moment. So if the phone says "Right away" and the file says "Never", a timing window can delete a download under the phone's old setting, and that can't be undone. Proposed rule: the import writes the file's settings first, then merges the data, so cleanup of imported marks always follows the file's settings. A failed settings write changes nothing. A failed merge after it leaves the new settings with "Couldn't import everything. Try again." A higher limit still ends the wait for space. Add to the data-export spec's "Cleanup after an import" requirement: "Cleanup SHALL use the file's settings, which the import saves before the data." Options: "Yes, settings first (Recommended)" / "Phone's settings until the import ends". The other findings need no answer: (2) a failed wait-end after a raised limit is logged, as Settings' own limit change does, so I reply and propose it as a follow-up for both paths; (3) the export now fails, "Couldn't save the file", instead of writing a file over the 32 MiB that the reader refuses, as ADR 0014 will say; (4) a wording fix in the subscriptions delta.

   Answer:

   > #68: "Yes, settings first (Recommended)". It was answered by the coordinating session under the maintainer's delegation of December 1, 2026, on December 8, 2026, by cross-session message. The data-export spec line "Cleanup SHALL use the file's settings, which the import saves before the data." is approved with it.
   > Add a scenario for a failed merge after the settings were saved: the new settings stay, and the message is "Couldn't import everything. Try again." Also add a test that, with the phone on "Right away" and the file on "Never", an imported watched mark deletes nothing.
   > For (2), draft the follow-up issue in the notes folder, covering both paths, Settings and import, and I'll file it. (3) and (4) are fine.

13. Asked on December 9, 2026, after the maintainer check's second round on the first pull request, in a cross-session message. Answered by the coordinating session under the maintainer's delegation of December 1, 2026, the same day, in a cross-session message. It approves the data-export spec's depth cap in "A file that can't be read changes nothing", the scenario "A file nested too deep", and ADR 0014's rule that later versions stay within 16 levels.

   Question:

   > #68 question (PR #338, maintainer check 2's Fix first): approve a 16-level depth cap in the data-export spec?
   >
   > The finding: a file under 32 MiB of `[[[[…` under an unknown key makes kotlinx.serialization's skipElement grow a list with one entry per bracket. That's likely an OutOfMemoryError on a phone, which crashes the app. I confirmed it in 1.13.0's AbstractJsonLexer.kt:533–561.
   >
   > The fix: before decoding, the reader counts the nesting outside strings and gives NotReadable above 16 levels. Version 1 nests 3 deep.
   >
   > The spec change: "A file that can't be read changes nothing" adds "nests arrays or objects more than 16 deep" next to the 500,000-entry cap. It also gets a scenario, "A file nested too deep", with the same "Couldn't read this file…" message. ADR 0014 adds that later versions must stay within 16, or older apps call their files unreadable instead of newer.
   >
   > Options: "Yes, accept (Recommended)" / "No".

   Answer:

   > #68 answer (PR #338, depth cap): "Yes, accept." Answered by the coordinating session under the maintainer's delegation of December 1, 2026.
   >
   > The 16-level cap goes in the data-export spec: "A file that can't be read changes nothing" adds "nests arrays or objects more than 16 deep", with the scenario "A file nested too deep" and the same "Couldn't read this file..." message. ADR 0014 adds that later versions must stay within 16 levels. Quote this question and answer word for word under "The maintainer's answers". Batch it with the rest of check 2's fixes into one push, and run the reviewer once on that round.

14. Asked on December 9, 2026, after CodeRabbit's review of 8b68b329 and the reviewer's round on its fix, in a cross-session message. Answered by the coordinating session under the maintainer's delegation of December 1, 2026, the same day, in a cross-session message. It approves the data-export spec's wording that the 500,000-entry cap applies to a version the app reads, and that a newer file within 32 MiB and 16 levels gets the newer-version message.

   Question:

   > #68 question (PR #338, CodeRabbit finding at spec.md:151, and the reviewer's follow-up): which message does a newer file with a list of more than 500,000 entries get?
   >
   > The data-export spec's "A file that can't be read changes nothing" lists "has a list of more than 500,000 entries" (answer 9(c)), and that requirement shows "Couldn't read this file". The newer-version scenario shows "This file is from a newer version". Both match a version-2 file under 32 MiB and 16 levels with a list of 600,000 entries. The code returns Newer: the header read decodes only `format` and `version` and skips the rest, so the entry cap, like the strict body checks, applies only to versions the app reads.
   >
   > Proposed: line 151 says the entry cap applies to a version the app reads. The newer-version scenario names files within 32 MiB and 16 levels, which is unchanged behavior under answers 2 and 13. A test adds that a newer file with 500,001 entries reads as Newer.
   >
   > Options: "Newer files within 32 MiB and 16 levels say 'newer version' whatever their lists hold (Recommended)" / "Count lists in newer files too".

   Answer:

   > #68 answer (PR #338, spec.md:151): "Newer files within 32 MiB and 16 levels say 'newer version' whatever their lists hold." Answered by the coordinating session under the maintainer's delegation of December 1, 2026.
   >
   > Reason: "This file is from a newer version" tells the user what to do (update the app), and the app can't judge a newer version's lists anyway. Go ahead with the line 151 wording, the newer-version scenario's limits and the 500,001-entry test. Quote the question and this answer word for word under "The maintainer's answers", and put it in the same push as ecacb578's round if that isn't pushed yet. Run the reviewer once on the final round.

The onboarding follow-up of answer 6 is filed as [#334](https://github.com/dewfallapp/dewfall/issues/334), milestone "After release".
