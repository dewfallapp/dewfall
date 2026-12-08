# Tasks

Two pull requests, as design.md's "The pull requests" says. The first says "Part of #68"; the second closes #68 and archives this change as its last commit.

## 1. The file (first pull request)

- [ ] 1.1 Create the plain Kotlin/JVM module `:core:exportfile` (settings.gradle.kts, `dewfall.jvm.library`, the serialization plugin, `api(:core:model)`, kotlinx-serialization-json) with UserData, ExportedSettings and the names table of the settings; verify `./gradlew :core:exportfile:build` passes
- [ ] 1.2 Add ExportFileWriter and ExportFileReader with the 32 MiB byte limit, the 500,000-entry cap per list, the lenient header read and the strict body read, both from the bytes through `decodeFromStream`, as design.md's "Limits and the two reads" says, with JVM tests: a round trip of every field, empty lists, a `null` watchedAt, the exact JSON of a small file (so the format can't drift unnoticed), a newer version, another `format`, a missing or unknown key, a wrong type, a bad ChannelId or VideoId, a negative position, an unknown limit or cleanup name, a channel or video listed twice, a file cut short, a valid file just under 32 MiB that reads, a file over 32 MiB that stops being read at the limit, a list one entry over 500,000, a non-UTF-8 file, and an IOException from the stream passed on; verify `./gradlew :core:exportfile:test` passes

## 2. The database (first pull request)

- [ ] 2.1 Add UserDataDao to `:core:database` with `snapshot()` and `merge(rows)` as design.md says, and register it in DewfallDatabase; verify `./gradlew :core:database:assembleDebug` passes and the schema file doesn't change
- [ ] 2.2 Add DAO tests in core/database/src/androidTest: the snapshot's rows, the list without DOWNLOADED, WAITING and DOWNLOADING rows but with PAUSED and FAILED ones, the merge of each kind (new channel, existing channel kept, later watch state wins, tie keeps the phone's, earlier Keep time wins, list union), a second merge changing nothing, and a merge that throws part way leaving no row; verify `ANDROID_SERIAL=emulator-5556 ./gradlew :core:database:connectedDebugAndroidTest` passes on Android 10

## 3. The repository (first pull request)

- [ ] 3.1 Add DocumentCreator (ContentResolver, mode "wt") beside DocumentOpener, and UserDataRepository with `export`, `read` and `import`, its results, PendingImport and its Hilt binding, the settings read from their repositories' flows and written in one DataStore edit, the file work on an injected `@UserDataDispatcher` (Dispatchers.IO), the writes in `@ApplicationScope`, and the log lines with counts only; verify `./gradlew :core:data:lint` passes
- [ ] 3.2 Add JVM tests of UserDataRepository with fake DAOs, a DataStore in a temporary file and fake document streams: export writes what the reader reads back, a stream that fails or is null gives Failed, a read gives the counts, Newer and NotReadable pass through, SecurityException and IllegalArgumentException from opening give NotReadable, import merges and writes the three settings, a failing merge leaves the settings as they were and gives Failed, a failing settings write gives Failed after the merge, and an import whose caller is cancelled still finishes; verify `./gradlew :core:data:testDebugUnitTest` passes
- [ ] 3.3 Write ADR 0014 on the format, and update docs/architecture.md (the module table and graph, the new section on the export and import, the database tables' pointers to #68 that "still to come" wording holds, and ADR 0013's consequence), AGENTS.md's module list, "Where things are", and the plain Kotlin/JVM sentence that lists the code needing nothing from Android, which gains the export file's reader and writer; verify every link in the changed paragraphs resolves

## 4. The Settings card (second pull request)

- [ ] 4.1 Extend SettingsState, SettingsIntent and SettingsReducer with the busy flag, the import counts, the message and its handled report, and add the suggested name's function, with reducer tests for every new intent in every relevant state; verify `./gradlew :feature:settings-logic:test` passes
- [ ] 4.2 Add the "Your data" card, its rows and pickers, the "Import data?" dialog with plural counts, the SnackbarHost and the strings to `:feature:settings-ui`, and the ViewModel's calls, with ViewModel tests on a fake UserDataRepository (each result's message, the busy flag, the kept PendingImport used once, a second tap ignored while busy); verify `./gradlew :feature:settings-ui:testDebugUnitTest` passes
- [ ] 4.3 Add previews and screenshot tests of the card, the dialog and a message, in light, dark, large font and dynamic color; record the reference images and look at every one; verify `./gradlew :feature:settings-ui:testDebugScreenshotTestDefaultTestSuite` and `python3 scripts/scan_screenshot_tests.py` pass
- [ ] 4.4 Add an emulator test that exports to a file and imports it back on a cleared app, with the YouTube layer faked, answering the pickers' ACTION_CREATE_DOCUMENT and ACTION_OPEN_DOCUMENT with Espresso-Intents and file:// links in the app's cache folder, as TakeoutImportTest does (docs/testing.md#what-takeout-import-checks), and leaving the real picker to the hand check in 4.5; verify `ANDROID_SERIAL=emulator-5556 ./gradlew :app:connectedDebugAndroidTest` passes on Android 10 and Android 17
- [ ] 4.5 Hand check on emulator-5556, Android 10 and 17: export to Downloads, export over an existing file, cancel each picker, import on a cleared app, import on a phone with data, the dialog's counts, rotation with the dialog open, leaving Settings during an import, a photo, a cut file, a hand-edited newer version, TalkBack or its semantics, airplane mode, and an import that marks a downloaded video watched with "Right away" chosen, whose download cleanup then deletes; record the results in the pull request
- [ ] 4.6 PRIVACY.md (what the file holds, plain text, where it goes, the list's line), docs/testing.md's hand check, docs/architecture.md's Settings section; verify the links resolve

## 5. Checks

- [ ] 5.1 Before each pull request, run every check of the pull request workflow: `./gradlew spotlessCheck detekt lint test testDebugScreenshotTestDefaultTestSuite assembleDebug` and `python3 scripts/scan_screenshot_tests.py`; verify all pass
