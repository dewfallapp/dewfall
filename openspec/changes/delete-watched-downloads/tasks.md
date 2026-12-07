# Tasks

One pull request on branch `feat/64-deletion-rules`. It closes #64 and archives this change as its last commit.

## 1. The rules and the settings

- [ ] 1.1 Add `WatchedCleanup`, `CleanupSettings`, `isNightRun` and `cleanupCutoffs` to `:core:model`, with JVM tests of every cell of design.md's table, both callers, the exact edges (3 h, 24 h, 7 days, 14 days) and `isNightRun` at 17:59, 18:00, 05:59 and 06:00; verify `./gradlew :core:model:test` passes
- [ ] 1.2 Move the settings store's read-with-retry into a shared internal function in `:core:data`'s `settings` package and use it in DataStoreStorageLimitRepository; verify its existing tests pass unchanged
- [ ] 1.3 Add CleanupSettingsRepository and DataStoreCleanupSettingsRepository (keys `delete_watched` with fixed names and `clear_unwatched`, `settings`, `settingsForCleanup`, `setWatched`, `setClearUnwatched`, logs with no value) and their Hilt binding, with JVM tests on a DataStore in a temporary file: defaults, each value, an unknown name (default for the screen, null for cleanup), a corrupt file, a read that throws (null for cleanup, then the stored value), a write that outlives its caller, a failed write that isn't thrown; verify `./gradlew :core:data:testDebugUnitTest` passes

## 2. Cleanup

- [ ] 2.1 Add DownloadDao's `cleanupCandidates`, `removeForCleanup` and `watchedFinishedIds`, with DAO tests: each rule's selection, kept rows, the held video, unfinished rows, exact cutoffs, a watched video downloaded again (mark before `requested_at`) left by the watched rules and cleared by the two-week rule, a mark during the download counted as watched, an unwatched video touched within 14 days, null cutoffs, and `removeForCleanup` deleting exactly the rows it returns; verify `./gradlew :core:database:compileDebugAndroidTestKotlin` and, on emulator-5556 with Android 10 and 17, `ANDROID_SERIAL=emulator-5556 ./gradlew :core:database:connectedDebugAndroidTest` pass
- [ ] 2.2 Add `HeldVideo` to `:core:data`, bound in `:core:playback` to WatchProgress, which sets it in `itemChanged`, with a JVM test that it follows item changes and clears on null; verify `./gradlew :core:playback:testDebugUnitTest` passes
- [ ] 2.3 Add CleanupNight and its file, `Cleanup` and RoomCleanup (`runOvernight` counting from the night's reference, `runRightAway`, the night run read from the reference and an injected time zone provider, one Mutex, folders deleted on the files dispatcher in NonCancellable, the count logged) with JVM tests on FakeDownloadDao and fakes of the settings and HeldVideo, as design.md's Testing lists; verify `./gradlew :core:data:testDebugUnitTest` passes
- [ ] 2.4 Add RightAwayCleanup and start it from DewfallApplication's `onCreate`, with JVM tests: it reads the downloads only while RIGHT_AWAY is chosen, runs only for RIGHT_AWAY, runs again when the held video lets go, skips when the only watched download is the held one, and recovers from a Flow that throws; verify `./gradlew :core:data:testDebugUnitTest :app:testDebugUnitTest` passes
- [ ] 2.5 Agree the shape of `overnightRun` with #61's session (told on December 7, 2026, answer 7), then call cleanup in `overnightRun` between the check step and the downloads, with OvernightWorker and DownloadWorkerFactory passing it, and tests that cleanup runs before the downloads, and that the downloads run when cleanup throws; verify `./gradlew :core:download:testDebugUnitTest` passes

## 3. The Settings screen

- [ ] 3.1 Extend SettingsState, SettingsIntent and SettingsReducer with the cleanup settings, with reducer tests for every intent in every state; verify `./gradlew :feature:settings-logic:test` passes
- [ ] 3.2 Add the Cleanup card to SettingsScreen (section title, the heading, the radio group, the switch row, the semantics design.md describes, strings in resources) and the ViewModel's read and writes, with ViewModel tests: the read fills the state, a choice writes once, a toggle writes once, a failed write leaves the card as the repository holds it; verify `./gradlew :feature:settings-ui:testDebugUnitTest :feature:settings-ui:lint` passes
- [ ] 3.3 Previews and screenshot tests of the screen before the read, with each choice, and with the switch on, in light, dark, large font and dynamic color, plus the tablet preview; record the reference images and look at every one; verify `./gradlew :feature:settings-ui:testDebugScreenshotTestDefaultTestSuite` and `python3 scripts/scan_screenshot_tests.py` pass
- [ ] 3.4 Emulator tests: SettingsTest chooses "After a week" and turns the switch on, and both are still set after the activity is recreated; a test that with "Right away" a watched finished download leaves the Downloads screen once the player lets go; verify `ANDROID_SERIAL=emulator-5556 ./gradlew :app:connectedDebugAndroidTest` passes on Android 10 and Android 17

## 4. Docs and checks

- [ ] 4.1 A dated note in ADR 0005 as design.md says, quoting the coordinating session's answers; AGENTS.md's background-work rule: a clause that "Right away" cleanup also runs outside the overnight conditions, as ADR 0005's note records; the cleanup spec's Purpose updated in openspec/specs/cleanup/spec.md; docs/architecture.md: the settings store's keys, CleanupSettingsRepository, Cleanup, RightAwayCleanup and HeldVideo in the repositories and modules tables, cleanup in "Downloads and cleanup" and "The overnight work", and the "still to come" lines for #64 and "Kept videos" made current; docs/testing.md's hand check for the Cleanup card; verify every link in the changed paragraphs resolves
- [ ] 4.2 Hand check on emulator-5556, Android 10 and 17: the card in light and dark and at the largest font, choosing and toggling, a relaunch keeps both, the merged nodes and roles of the radio rows and the switch row; "Right away" deletes a watched download after the mini player closes and not before; the overnight work run by hand (`adb shell cmd jobscheduler run`) deletes a watched download whose mark is older than 3 hours in a run between 18:00 and 06:00, and a second run by hand in the same night keeps one the first run kept, keeps a kept one and a watched video downloaded again; restore the AVDs and record the results in the pull request
- [ ] 4.3 Run every check of the pull request workflow: `./gradlew spotlessCheck detekt lint test testDebugScreenshotTestDefaultTestSuite assembleDebug` and `python3 scripts/scan_screenshot_tests.py`; verify all pass

## Workflow follow-up

- Reviewer subagent until Ready, the pre-push gate's PASS, the pull request, CodeRabbit, then `/opsx:archive` as the last commit and the reviewer again, then hand to the merge desk.
- The pull request says that a damaged settings file brings back the defaults, as the approval accepted, and that nothing tells the user cleanup ran until #62.
