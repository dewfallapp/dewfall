# Tasks

One pull request on branch `feat/63-storage-limit`. It closes #63 and archives this change as its last commit.

## 1. The limit and its check

- [ ] 1.1 Add `StorageLimit` to `:core:model` (GB_5, GB_10, GB_20, GB_50, `gigabytes`, `bytes` at 1,000,000,000 bytes a gigabyte, `DEFAULT` GB_10, `ofGigabytes(n)` returning null for any other number) with JVM tests of the bytes, the order and `ofGigabytes`; verify `./gradlew :core:model:test` passes
- [ ] 1.2 Add StorageLimitRepository and its DataStore implementation to `:core:data` (key `storage_limit_gb`, `limit` Flow with the default for a missing or unknown value and for an IOException, `set` in the `@ApplicationScope` scope, "Storage limit changed" logged with no value, a failed write logged and not thrown) and its Hilt binding, with JVM tests on a DataStore in a temporary file: the default at first, each choice after `set`, the default for an unknown number and for a corrupt file, a write that finishes after its caller is cancelled; verify `./gradlew :core:data:testDebugUnitTest` passes
- [ ] 1.3 Add `DownloadSpace.fits(neededBytes)` to `:core:data` over `bytesInUse()` and the limit, with JVM tests: below, equal to and above the limit, 0 needed at and over the limit, and false with a warning when either read throws; verify `./gradlew :core:data:testDebugUnitTest` passes
- [ ] 1.4 Add `QueuedDownload.byApp` (false by default), `Step.WAIT_FOR_SPACE`, `DownloadOutcomes.waitForSpace` and the check in VideoDownloader's `writeAll` for a download whose `byApp` is true, as design.md's seam with #60 says, with tests in `:core:download`: such a download that doesn't fit writes nothing, keeps its bytes and its tries, goes back to WAITING and returns WAIT_FOR_SPACE; one that fits downloads; a tapped download past the limit downloads and never reads the limit; the check between the video and the audio file; a file of unknown size counted as 0; and a DownloadRunner test that a run ends as done, with no retry, on WAIT_FOR_SPACE; verify `./gradlew :core:download:testDebugUnitTest` passes
- [ ] 1.5 A dated note in ADR 0005, quoting the coordinating session's answers 1 and 2, that says: a download the user taps runs past the limit and counts toward it, because the user asked for it then and there; the app's own downloads never pass it, with one exception the downloads spec names, a file whose size YouTube didn't give, which can pass it by its own size, because the check counts such a file as 0; and until #310 lands, the Downloads card tells the user only at or above the limit, so a download of the app's own that waits while the space is still below the limit goes untold until #310's words on its row and the inbox banner, which Phase 7 holds before release; docs/architecture.md: the settings store's keys, StorageLimitRepository and DownloadSpace in the repositories, the check in "Downloads and cleanup" and its failure table, and "What later tasks add"; verify every link in the changed paragraphs resolves

## 2. The Settings feature

- [ ] 2.1 Create `:feature:settings-logic` with SettingsState, SettingsIntent and SettingsReducer, with reducer tests for every intent in every state (the limit read, opening and closing the dialog, choosing, a read that comes while the dialog shows); verify `./gradlew :feature:settings-logic:test` passes
- [ ] 2.2 Create `:feature:settings-ui` with the strings, SettingsScreen (top bar, "Overnight downloads" and its card, the Wi-Fi row with the battery glyph, the storage row, the dialog), SettingsViewModel and the public `Settings()`; verify `./gradlew :feature:settings-ui:lint detekt` passes
- [ ] 2.3 Add SettingsViewModel tests with a fake StorageLimitRepository: the first value fills the state, a new value updates the row, ChooseLimit closes the dialog and writes once, a failing write leaves the row as the repository holds it; verify `./gradlew :feature:settings-ui:testDebugUnitTest` passes
- [ ] 2.4 Add previews and screenshot tests of the screen before the read, with 10 GB, and with the dialog open, in light, dark, large font and dynamic color, plus a tablet preview; record the reference images and look at every one; verify `./gradlew :feature:settings-ui:testDebugScreenshotTestDefaultTestSuite` and `python3 scripts/scan_screenshot_tests.py` pass
- [ ] 2.5 docs/architecture.md's module graph and feature modules' table, AGENTS.md's module list and "Where things are"; verify `git grep -n "settings-ui"` finds both

## 3. The navigation and the Downloads card

- [ ] 3.1 Add the `settings` glyphs, outlined and filled, to `:core:designsystem` with their source comment, `Destination.SETTINGS`, SettingsKey and the fourth back stack to `:app`, and both modules to settings.gradle.kts and `:app`; extend AppNavigationTest for selecting, reselecting and going back from Settings; verify `./gradlew :app:testDebugUnitTest assembleDebug` passes
- [ ] 3.2 DownloadsState's `limit`, DownloadsIntent's `LimitRead`, the reducer's tests, DownloadsViewModel's read and its test, StorageCard's "used / limit" text, its bar as design.md says, and at or above the limit the message and "Raise limit", with `Downloads(onOpenSettings)` and `:app` selecting Settings for it, with the card's previews and screenshot tests recorded again for below the limit, at the limit, above the limit, before the limit is read and with the space unreadable; verify `./gradlew :feature:downloads-logic:test :feature:downloads-ui:testDebugUnitTest :feature:downloads-ui:testDebugScreenshotTestDefaultTestSuite` passes
- [ ] 3.3 Emulator tests: a SettingsTest that opens Settings from the bar, sees "10 GB", chooses "20 GB" and sees the Downloads card say "/ 20 GB", with the test settings store, and a test that "Raise limit" on a card at the limit opens Settings with "Settings" selected; NavigationBarLargeFontTest and DownloadsScreenTest updated for the fourth destination and the card's text; verify `ANDROID_SERIAL=emulator-5556 ./gradlew :app:connectedDebugAndroidTest` passes on Android 10 and Android 17
- [ ] 3.4 Hand check on emulator-5556, Android 10 and 17: Settings from the bar, the dialog, choosing, Cancel, back gesture, rotation with the dialog open, the largest font, dark mode, a relaunch keeps the choice, the Downloads card follows it; TalkBack reads the rows, the radio group and the card; a save that fails (the settings file made read-only) closes the dialog and leaves the row as it was; restore the AVDs and record the results in the pull request
- [ ] 3.5 docs/architecture.md's navigation section (four destinations), docs/testing.md's hand check for Settings; verify the links resolve

## 4. Checks

- [ ] 4.1 Run every check of the pull request workflow: `./gradlew spotlessCheck detekt lint test testDebugScreenshotTestDefaultTestSuite assembleDebug` and `python3 scripts/scan_screenshot_tests.py`; verify all pass

## Workflow follow-up

- Reviewer subagent until Ready, the pre-push gate's PASS, the pull request, CodeRabbit, then `/opsx:archive` as the last commit and the reviewer again, then hand to the merge desk.
- The pull request says that until #60 lands, the "Overnight downloads" card describes overnight downloads that don't run yet, and the limit stops nothing.
- #296's "Battery setting" row in its own small pull request, once this merges.
