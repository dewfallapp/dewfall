# Tasks

## 1. The write and the status

- [ ] 1.1 Widen DownloadDao's `requeue` to the app's WAITING rows, and update the KDoc of `request` and `requeue`. Verify with DAO tests in `core/database/src/androidTest`: `askingForAnAppsWaitingRowChangesNothing` becomes `askingForAnAppsWaitingRowMakesItTheUsers` (the row becomes `by_app = 0` with `requested_at` now, keeps its folder, formats and bytes, loses its YouTube tries, and the user's queue claims it); a user's waiting row and a DOWNLOADING row of the app's still change nothing; in SpaceWaitDaoTest, taking one of three of the app's rows that wait for space leaves the wait holding with a count of 2, and taking the last one stops it holding. Run `:core:database:connectedDebugAndroidTest` on Android 10 on emulator-5556 once the coordinating session gives the slot.
- [ ] 1.2 Add `DownloadStatus.Waiting.byApp` in `:core:model`, and set it in `toStatus` in `:core:data`. Verify with RoomDownloadsRepositoryTest: `statuses()`, `status()` and `downloads()` give `byApp` for the app's waiting row and not for the user's, and `forSpace` as before.

## 2. The offer

- [ ] 2.1 `DownloadStatusControl` in `:core:ui`: the outlined download button, heard as "Download now", for `Waiting` with `byApp`, and the string. Verify with new previews in `:feature:inbox-ui` of a card with the app's waiting row, the user's waiting row and an app's row waiting for space, and their screenshot tests in light, dark, large font and dynamic color, looking at every new and changed reference image.
- [ ] 2.2 `DownloadChip.Waiting(downloadNow)` and `chipOf` in `:feature:player-logic`, and DownloadChipView's clickable waiting chips with the "Download now" click label in `:feature:player-ui`. Verify with DownloadChipTest and the reducer tests that use the chip, and previews and screenshot tests of the clickable chips.
- [ ] 2.3 An emulator test in `app/src/androidTest`, next to WaitingChipTest, if its fakes can hold a row of the app's: the inbox's "Download now" on an app's waiting row starts its download as the user's, and the user's waiting row shows no button. If the fakes can't, say so in the pull request and cover it in 3.2's hand check.

## 3. Docs and checks

- [ ] 3.1 Update docs/architecture.md's "The user's touch" and the status and chip descriptions, and docs/testing.md with a hand check. Verify by reading them against the specs.
- [ ] 3.2 Hand check on emulator-5556, once the coordinating session gives the slot: queue the app's rows as docs/testing.md says, unplug, then on mobile data tap "Download now" in the inbox and on the video screen's chip, and on a row that waits for space; check that the user's waiting row has no button, that a row tap still streams, and TalkBack on the button and the chip. Record it in the pull request.
- [ ] 3.3 Run `./gradlew spotlessCheck detekt lint test testDebugScreenshotTestDefaultTestSuite assembleDebug`, `python3 scripts/scan_screenshot_tests.py` and `python3 scripts/pre_push_gate.py`, and the reviewer subagent. Verify all pass, the gate ends with PASS, and the reviewer says Ready.

## Workflow follow-up

- Archive this change with /opsx:archive as the pull request's last commit, then run the reviewer again.
- Draft follow-up issues in the notes folder for the design's card line, footer and offline inbox, if they are worth building, and tell the coordinating session.
