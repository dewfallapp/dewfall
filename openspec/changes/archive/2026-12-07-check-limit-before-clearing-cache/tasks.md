# Tasks

One pull request on branch `fix/318-space-check-order`. It closes #318 and archives this change as its last commit.

## 1. The order of the checks

- [x] 1.1 RunnerFixture's SpaceOf records the bytes of each `makeRoom` call in a list that the fixture exposes; add StorageLimitRunTest tests: an app download over the limit, with the phone full too, ends the run with RETRY, its row WAITING with no "Not enough space" failure, "Download waits for space" logged, and no `makeRoom` call; an app download over the limit with free space never calls `makeRoom` either; an app download whose video file's size YouTube didn't give, with less than one range left under the limit, writes nothing of it, waits, and never calls `makeRoom`, one with exactly one range left writes that range, and one with a complete video file of unknown size on the phone and room for the rest goes on to the audio file; a wait before a file of a row that lags its part records the part's bytes in the row; an app download under the limit on a full phone asks for room once and fails with NO_SPACE, keeping its bytes; verify the first two and the unknown-size wait fail before the fix with `./gradlew :core:download:testDebugUnitTest --tests '*StorageLimitRunTest'`
- [x] 1.2 In VideoDownloader's `stepBeforeFile`, check the budget before `outOfSpace`, against the file's known rest, or FormatWriter's `rangeBytes` for a file of unknown size that isn't complete, or nothing for a complete one, recording the bytes on the phone before the wait, with FormatWriter's `rangeBytes` made readable; update both KDocs; verify `./gradlew :core:download:testDebugUnitTest` passes
- [x] 1.3 docs/architecture.md: the storage limit's "Before each file." bullet says the budget is checked before StorageManager is asked for room, against the known rest of the next file, or one range for a file of unknown size, so a download that the limit stops before it writes anything more never makes Android clear cache, and the failure table's NO_SPACE row says that for the app's downloads it comes only after the limit's check; verify both match the code and no other section changes

## 2. Checks

- [x] 2.1 Run every check of the pull request workflow: `./gradlew spotlessCheck detekt lint test testDebugScreenshotTestDefaultTestSuite assembleDebug` and `python3 scripts/scan_screenshot_tests.py`; verify all pass

## Workflow follow-up

- Reviewer subagent until Ready, the pre-push gate's PASS, the pull request, CodeRabbit, then `/opsx:archive` as the last commit and the reviewer again, then hand to the merge desk.
