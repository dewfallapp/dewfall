# Tasks

The work lands in two pull requests. The first holds groups 1 to 4: the setting's storage, the deletion and the export file, which users can't reach yet, so the setting stays "Forever". The second holds group 5, the Settings row and dialog, and closes #75, with this change archived as its last commit.

## 1. The setting

- [x] 1.1 Add `SubtitleRetention` to `:core:model` with its four choices, their lengths (90, 180 and 365 days, none for Forever) and `DEFAULT = FOREVER`; verify with a JVM test of the lengths.
- [x] 1.2 Add `SubtitleRetentionRepository` and its settings-store version in `:core:data`, under the key `keep_subtitles` with fixed stored names, a screen Flow that shows Forever while unreadable, a nullable Flow for the deletion, and writes under `CleanupSettingsWrites`; verify with JVM tests modeled on the cleanup settings repository's: default, each stored name, an unknown name, an unreadable store, a failed write logged with no value.

## 2. The deletion

- [x] 2.1 Add the one delete-by-age query to `SubtitlesDao`, returning the count; verify with DAO tests in `core/database/src/androidTest` on Android 10: a SAVED row older than the cutoff goes with its lines, a newer one stays, an equal time stays, NONE and UNAVAILABLE rows go by `tried_at`, WAITING rows with tries left stay however old, WAITING rows with tries run out go, a never-tried WAITING row stays, and other videos' lines stay. If #71 has merged, also check that a deleted video no longer matches a search.
- [x] 2.2 Add the deletion step in `:core:data` (`OldSubtitles`): nothing for null or Forever, `runStart` minus the length otherwise, a count logged with no ID or choice; verify with JVM tests with a fake DAO and fake settings: each choice's cutoff, Forever, unreadable settings, an unknown stored name.
- [x] 2.3 Call the step in `overnightRun` right after cleanup, in its own try that rethrows a cancel and logs any other failure; verify with `OvernightWork`'s JVM tests: the step runs after cleanup and before downloads, runs when the check failed and when YouTube blocks the downloads, a failure changes neither the downloads nor the next try, a cancel is thrown on.
- [x] 2.4 Update docs/architecture.md's overnight run and database sections, and ADR 0012 with a dated note on the new step; verify the reviewer finds the docs match the code.

## 3. The export file

- [x] 3.1 Add `keepSubtitles` to the file's settings as version 2 in `:core:exportfile`, keep a strict version 1 reader that maps to no choice, and write version 2; verify with `ExportFileTest`: a round trip of each choice, a version 1 file reads with no choice, an unknown name is unreadable, a missing key in version 2 is unreadable, version 3 reads as newer.
- [x] 3.2 Export the choice read with the nullable Flow, and import it in the same edit of the store as the other settings, leaving the phone's choice for a version 1 file; verify with `FileUserDataRepository`'s JVM tests.
- [x] 3.3 Update ADR 0014's example with a dated note, docs/architecture.md's export section and PRIVACY.md's export line; verify the reviewer finds them matching the spec.

## 4. The first pull request

- [x] 4.1 Run `./gradlew spotlessCheck detekt lint test assembleDebug`, the DAO tests on emulator-5556 with Android 10, and the pre-push gate; verify each passes, then open the pull request with the reviewer's verdict.

## 5. The Settings row

- [x] 5.1 Add the retention state and intents to `:feature:settings-logic`, mirroring the storage limit's; verify with reducer tests: read, open before and after the read, close, choose.
- [x] 5.2 Read and save the choice in `SettingsViewModel`, saving only once read; verify with ViewModel tests with Dispatchers.setMain: the read value shows, a choice is saved, a failed save keeps the phone's value, a choice before the read is ignored.
- [x] 5.3 Add the "Subtitles" card and the "Keep subtitles for" dialog to `:feature:settings-ui`, with string and plural resources, between Cleanup and Your data, and PRIVACY.md's saved subtitles line, which names the choice once users can make it; verify with previews and screenshot tests in light, dark, large font and dynamic color, of the card, the card before the read, and the dialog, and by looking at every new image.
- [x] 5.4 Check by hand on emulator-5556: the row, the dialog, a choice that survives a restart, rotation with the dialog open, TalkBack reading the row as one item; verify with screenshots in the pull request.
- [ ] 5.5 Run every check of the pull request workflow and the pre-push gate; verify each passes.

## Workflow follow-up

- Archive this change with /opsx:archive as the last commit of the second pull request, then run the reviewer again.
