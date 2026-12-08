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
  - a channel the phone doesn't subscribe to is subscribed, with the file's time of subscribing, so the inbox shows the same videos once a check saves them;
  - for a video in both, the watch state that changed last wins;
  - a kept video stays kept, with the earlier of the two times;
  - the list of videos that had a download gains the file's;
  - the file's settings replace the phone's.
  Then the screen says "Data imported.". A file that isn't a Dewfall export, is damaged or is too large changes nothing, and the screen says it can't read the file. A file from a newer version of Dewfall changes nothing, and the screen says to update the app.
- **A file format with a version of its own** from the start, number 1, apart from the database's version. A later Dewfall reads every older version and refuses a newer one. Because later versions must keep reading these files, the format gets ADR 0014 (question 5).
- **Privacy.** The file goes only where the user picks, through Android's file picker, which may be a folder on the phone or a cloud drive app the user chooses. Dewfall sends it nowhere else and reads it only when the user picks it. The file isn't encrypted: whoever has it can read the user's channels and history. PRIVACY.md says so, and its line about the list of videos that had a download, which waited for this task, now says the export carries it.

## Capabilities

### New Capabilities

- `data-export`: what the export file holds, how the app writes it, how it reads a picked file and merges it into the phone's data, the file's version, and what stays private. The roadmap's and the OpenSpec config's list of spec areas already names `data-export`.

### Modified Capabilities

- `settings`: the Settings screen shows the "Your data" card, and the screen's privacy requirement allows the export file.
- `subscriptions`: "What Dewfall keeps stays on the phone" allows the export file the user picks as the one place, besides YouTube, that subscriptions and watch state go.
- `background-sync`: "The app never queues a video that had a download" allows the export to carry the list, and says an import adds to it.

## Impact

- A new plain Kotlin/JVM module, `:core:exportfile`: the file's format, its version, the writer and the reader with their limits, and their tests. It has no Android imports, like `:core:takeout`. It uses kotlinx.serialization's JSON, which already ships through `:core:database`, so no new dependency.
- `:core:database`: reads of every row the file carries, and one transaction that merges an import, with DAO tests. No schema change.
- `:core:data`: a repository that writes the export to a picked file and reads and imports a picked file, through ContentResolver, and that reads and writes the three settings through the repositories that own them.
- `:feature:settings-logic` and `-ui`: the "Your data" card, the pickers, the "Import data?" dialog and the messages, with reducer tests, previews and screenshot tests.
- docs/adr/0014 (new), docs/architecture.md (modules, the export and import), AGENTS.md's module list, PRIVACY.md, docs/testing.md's hand check.
- Two pull requests: the first adds `:core:exportfile`, the database reads and the import transaction, and the repository, with no screen, and says "Part of #68"; the second adds the Settings card, PRIVACY.md and the hand check, closes #68 and archives this change as its last commit.
