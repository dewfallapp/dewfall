# Tasks

One pull request, `feat/73-open-at-moment`, which closes #73.

## 1. Player: start at a moment

- [x] 1.1 `:core:playback`: `startPositionFor` checks `live` before the requested position; add cases to WatchProgressRulesTest for a live item asked to start at a position, and keep the existing cases passing (`./gradlew :core:playback:testDebugUnitTest`).
- [x] 1.2 `:feature:player-logic`: `startAction` takes `atMoment` and `playbackFailed` and returns the new `GO_ON_AT_MOMENT` as design.md's decision 3 says; unit tests cover every combination of the inputs (`./gradlew :feature:player-logic:test`).
- [x] 1.3 `:feature:player-logic`: the pure `momentSeek(isLive, durationMs, failed)` returns skip for a live item, seek for a known length, and wait while loading or failed; the pure `retryFrom(pendingMomentMs, playingMs)` gives the pending moment first; the pure `keepsMoment(started, playbackIdKnown, playbackFailed)` drops a pending moment after process death; unit tests cover each case (`./gradlew :feature:player-logic:test`).
- [x] 1.4 `:feature:player-ui`: `PlayerRoute` takes `startAt: Duration? = null`; PLAY starts from it; GO_ON_AT_MOMENT follows the playback, records the moment, sends play at once and the seek once `momentSeek` decides, as design.md's decision 3 says; KDoc updated. Verify with `./gradlew :feature:player-ui:testDebugUnitTest` and the emulator tests of group 3.

## 2. Search subtitles: the moment's button

- [x] 2.1 `:feature:subtitle-search-ui`: `MomentRow` shows `ic_play_arrow` before the time in its chip, and becomes one button with `Role.Button` and the click label "Play from here" (a new string resource), calling `onOpenMoment(videoId, start)`; `SubtitleSearch`, the route and the screen pass `onOpenMoment` down; KDoc no longer says the moment does nothing.
- [x] 2.2 An emulator test in OpenMomentTest asserts the moment node's Button role and its "Play from here" click action, and that performing that action opens the video.
- [x] 2.3 Re-record the screenshot references (`./gradlew :feature:subtitle-search-ui:updateDebugScreenshotTestDefaultTestSuite`), look at every changed image, and check `python3 scripts/scan_screenshot_tests.py` passes.

## 3. App wiring and emulator tests

- [x] 3.1 `:app`: `PlayerKey` gains `startAtMs: Long? = null`; `openVideo` takes an optional start; Search subtitles' entry passes `onOpenMoment`; the PlayerKey entry passes `startAt` to `PlayerRoute`. BackStackTest and NavKeysTest cover the new field, its default, its round trip through serialization, and that a second open while a PlayerKey is on top adds nothing (`./gradlew :app:testDebugUnitTest`).
- [x] 3.2 Emulator test: saved subtitles for the 30-second test video with a line at 15 s, marked watched, saved position 25 s; tapping the moment starts the video at 14.9 s or later and before 25 s, read the first time it plays, by streaming through the fake layer; after a pause, the stored position is past 15 s and below 25 s, and the watched time is the one it had (condition (a)).
- [x] 3.3 Emulator test: the same with a finished download of the test video; it plays from its files at the moment, with no stream link request.
- [x] 3.4 Emulator test: the test video plays in the mini player near the start, then is paused; tapping its moment goes on with the same playback ID, plays from the moment, with no new stream link request (condition (b)).
- [x] 3.5 Emulator test: the fake layer holds the test video's stream links (a new test-only `linkHold` in FakeNetwork), the video opens, is paused and minimized while its item still loads, and its moment is tapped; once the hold opens, the position reaches at least 14.9 s within a named timeout, the playback ID is unchanged, there is one stream link request, and no stored position of exactly the moment appears, so the tap's seek saved nothing (condition (b)).
- [x] 3.6 Emulator test: the fake layer's YouTube is off and the video isn't downloaded; tapping the moment shows the failure once with "Try again"; with YouTube on again, "Try again" starts at the moment.
- [x] 3.7 Compile and run them: `./gradlew :app:assembleDebugAndroidTest`, then `ANDROID_SERIAL=emulator-5556 ./gradlew :app:connectedDebugAndroidTest` with the new classes, on the emulator slot the coordinator grants.

## 4. Docs

- [x] 4.1 docs/architecture.md: the keys (PlayerKey's start), `SubtitleSearch(onOpenVideo, onOpenMoment, onSearchYouTube, onBack)` and `PlayerRoute(videoId, onMinimize, onOpenChannel, startAt)`, `openVideo`'s start, the start action's new case, the resume rule's live order, and the Search subtitles paragraph that says a moment has no action yet. Verify every changed paragraph names only code that exists.
- [x] 4.2 docs/testing.md: the moment's hand checks in a "Checking a moment by hand" section, and a "What open moment checks" section for OpenMomentTest beside "What subtitle search checks", and a `linkHold` sentence beside `mediaHold`'s in "The fakes". Verify each test the section names exists.

## 5. Checks and hand checks

- [x] 5.1 Every check the pull request workflow runs passes locally: `./gradlew spotlessCheck detekt lint test testDebugScreenshotTestDefaultTestSuite assembleDebug`, then `python3 scripts/scan_screenshot_tests.py`.
- [x] 5.2 Hand checks on emulator-5556, recorded in the pull request: a moment of a downloaded video and of a streamed one, the mini player's own video, light and dark, the largest font, TalkBack hearing the row and its action, rotation on the video screen after the moment, back to the same results, a return after process death that waits at the paused position, and a moment of a streamed video offline.

## Workflow follow-up

- Run the reviewer, fix every "Must fix", run the gate, push, open the pull request, and ask for CodeRabbit's one review.
- Archive this change with /opsx:archive as the pull request's last commit, run the reviewer again, and hand the pull request to the merge desk.
