# Tasks

One pull request, which closes #376 and archives this change as its last commit.

## 1. The state

- [x] 1.1 `:feature:player-logic`: `subtitlesSaved` in PlayerState and `SavedSubtitlesChanged` in PlayerIntent. Reducer tests: false at first, each answer sets it and changes nothing else, and it stays through "Try again", the details' answer, a failure and the saved details.
- [x] 1.2 `PlayerViewModel` follows `savedVideoIds()` for its video. ViewModel tests: saved before, saved and deleted while the screen exists, another video's subtitles, and a read that throws at once or after an answer, with the chips and the details as before. Verify that the failure tests fail without the catch.

## 2. The screen

- [x] 2.1 The badge before the publish line in PlayerScreen.kt, read as one item with it.
- [x] 2.2 Previews and screenshot tests: with the publish line, and with no publish time, in light, dark, large font and dynamic color; at the largest font with a line too long to fit beside the badge; and beside the saved details offline. Look at every new image, and verify that no other reference image changes.
- [ ] 2.3 A semantics test on an emulator, in `:app`'s androidTest: the badge and the line are one item with both texts and no click, and the badge appears and goes when the test saves the video's subtitles to the in-memory database and deletes them. The fakes give no subtitles, so 3.2 covers a real watch mark.
- [x] 2.4 Docs: docs/architecture.md's searchable mark and video screen, and docs/testing.md's checks by hand.

## 3. Checks

- [ ] 3.1 The pull request workflow's checks pass locally, and `./gradlew :app:assembleDebugAndroidTest` compiles.
- [ ] 3.2 Hand checks on emulator-5556, recorded in the pull request: the badge appearing after "Mark as watched", light and dark, the largest font, TalkBack's one item, and its silence and its focus on that item when the badge appears and goes, fullscreen, and the mini player.

## Workflow follow-up

- Run the reviewer, the gate and CodeRabbit's one review, and hand the pull request to the merge desk.
- Archive this change as the last commit, then run the reviewer again.
