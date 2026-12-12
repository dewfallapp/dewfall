# Tasks

Three pull requests, as design.md's "The pull requests" says. The first two say "Part of #70"; the third closes #70 and archives this change as its last commit.

## 1. The tables (first pull request)

- [x] 1.1 Add VideoSubtitlesEntity, with its state enum, and SubtitleLineEntity, with the foreign key and the `(video_id, start_ms)` index, to `:core:database`, and register them in DewfallDatabase at version 1; verify `./gradlew :core:database:assembleDebug` writes the changed schema file in core/database/schemas/, and commit it unedited
- [x] 1.2 Add SubtitlesDao with `state`, `want`, `save`, `lines`, `setNone`, `setUnavailable`, `failed` and `waiting`, as design.md's "SubtitlesDao" says; verify `./gradlew :core:database:lint` passes
- [x] 1.3 Add DAO tests in core/database/src/androidTest: `want` on no row, on each state and on SAVED, `save` keeping all lines with the row's columns, `lines` in order of start with two lines that start together in the order given, a second `save` replacing the lines, after a first `save`, a second `save` whose second line breaks the foreign key keeping the first save's lines and SAVED row unchanged, a first `save` that breaks the foreign key leaving the row WAITING with no lines, both checked by SQLite's foreign key message, a `save` with no row failing its check, every line still in place after a `save` (the row is updated in place, never replaced), `setNone`, `setUnavailable` and `failed` leaving a SAVED row alone, `failed` counting tries, `waiting` with the limit and its order, and deleting a `video_subtitles` row deleting its lines through the cascade; verify `ANDROID_SERIAL=emulator-5556 ./gradlew :core:database:connectedDebugAndroidTest` passes on Android 10
- [x] 1.4 Add the two tables to docs/architecture.md's database tables; verify its links resolve

## 2. The save on watch (second pull request)

- [x] 2.1 Add `pickTrack(tracks, phoneLanguages)` to `:core:data` with JVM tests for every rule of the transcript-search spec's track order, matching by main language part, ties in YouTube's order, und tags, two auto-generated tracks, and an empty list; verify `./gradlew :core:data:testDebugUnitTest` passes
- [x] 2.2 Add PhoneLanguages, SubtitleSaves and RoomSubtitleSaves with `afterWatched` and the try, the details' three sources, the Mutex, the outcomes by category and the "Subtitles" log lines, with Hilt bindings; verify `./gradlew :core:data:lint` passes
- [x] 2.3 Add JVM tests of RoomSubtitleSaves with fakes of the layer, the details, the DAO and the phone's languages: a save with each details source, an already SAVED video sending no request, NONE for no track and for a track with no line, each category's outcome, an expired link listing the tracks again once, a second expired link counting a failure, a database failure in `save` counting a failure, a `want` that throws in `afterWatched` caught and logged, a `failed` that throws inside the launched try caught without crashing, two saves of one video at once saving once, and log lines with no text, ID, details, language or link; verify `./gradlew :core:data:testDebugUnitTest` passes
- [x] 2.4 Call `afterWatched` from RoomWatchStateRepository's `markWatched` after its write, and not from savePosition or markUnwatched, with tests that a mark asks for a save, a mark whose write fails asks for none, and a failing save doesn't fail the mark, which RoomSubtitleSavesTest covers, because `afterWatched` catches every failure but a cancellation; verify `./gradlew :core:data:testDebugUnitTest` passes
- [x] 2.5 Add docs/architecture.md's section on saving subtitles (the triggers, the try, the outcomes, the track order, the Mutex), AGENTS.md's dated note on the save on watch next to the "Right away" cleanup note, quoting question 6 and its answer, PRIVACY.md's sentence on the save on watch, and update FakeYouTubeModule's comment that search then play never reads subtitles; verify the links resolve
- [x] 2.6 Hand check on emulator-5556, Android 10 and 17, with a debug build and the real YouTube layer: a streamed video marked watched by the chip and one by playback past 90 percent save their subtitles with their details, a mark in airplane mode leaves the save waiting, and the log holds none of their text, IDs or links; read the rows from the pulled database file; record the results in the pull request

## 3. The download and the overnight work (third pull request)

- [ ] 3.1 Add `afterDownload` and call it from VideoDownloader's `finish` after `queue.finish`, catching everything but a cancellation, with tests in core/download: a finished download asks for a save and stays DOWNLOADED when the save fails or throws, a cancel during the save leaves the download finished, and the app's own run saves before its next claim; verify `./gradlew :core:download:testDebugUnitTest` passes
- [ ] 3.2 Add `retryWaiting` and the overnight step after the downloads, with tests: the step's order in the run, each waiting save tried in order, the stop at NETWORK, BLOCKED and BROKEN, a video-specific failure going on, the 6-try limit, a failing step not failing the run or its tries, and a stop thrown on; verify `./gradlew :core:data:testDebugUnitTest :core:download:testDebugUnitTest` passes
- [ ] 3.3 Add ADR 0012's dated note on the step, quoting question 6 and its answer, PRIVACY.md's sentence on the save after a download and the overnight tries, docs/architecture.md's overnight work and download parts, and docs/testing.md's hand check; point every link to openspec/changes/save-subtitles/specs/ at the archived openspec/specs/ path, in docs/architecture.md, SubtitlesDao's KDoc and PR 2's code, in the archive commit; verify the links resolve
- [ ] 3.4 Hand check on emulator-5556, Android 10 and 17, with a debug build and the real YouTube layer: a tapped download saves its subtitles, a waiting save from an offline mark is saved by an overnight run started by hand while charging is emulated, removing the download keeps them, and the log holds none of their text; read the rows from the pulled database file; record the results in the pull request

## 4. Checks

- [ ] 4.1 Before each pull request, run every check of the pull request workflow: `./gradlew spotlessCheck detekt lint test testDebugScreenshotTestDefaultTestSuite assembleDebug` and `python3 scripts/scan_screenshot_tests.py`, and the pre-push gate; verify all pass

## Workflow follow-up

- Archive this change with /opsx:archive as the last commit of the third pull request, then run the reviewer again.
