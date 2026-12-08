# Tasks

## 1. The write and the status

- [ ] 1.1 Widen DownloadDao's `requeue` to the app's WAITING rows, and update the KDoc of `request` and `requeue`. Verify with DAO tests in `core/database/src/androidTest`: `askingForAnAppsWaitingRowChangesNothing` becomes `askingForAnAppsWaitingRowMakesItTheUsers`, which first gives the app's row a claim, chosen formats (`setFormats`), bytes above 0 (`setProgress`) and YouTube tries above 0 (`backToWaiting`), so it is WAITING with all of them, then checks that `request` returns true and the row becomes `by_app = 0` with `requested_at` the request's time, `youtube_tries` 0, and the same folder, formats and `downloaded_bytes`, and that the user's queue claims it; a user's waiting row and a DOWNLOADING row of the app's still change nothing; in SpaceWaitDaoTest, taking one of three of the app's rows that wait for space leaves the wait holding with a count of 2, and taking the last one stops it holding. Run `:core:database:connectedDebugAndroidTest` on Android 10 on emulator-5556 once the coordinating session gives the slot.
- [ ] 1.2 Add `DownloadStatus.Waiting.byApp` in `:core:model`, with an init block that requires `!forSpace || byApp`, and set it in `toStatus` in `:core:data`. Give `byApp = true` to every `Waiting(..., forSpace = true)` that previews and tests build: InboxSpacePreviews, DownloadsPreviews, DownloadChipTest and RoomDownloadsRepositoryTest. Verify with a `:core:model` test that `Waiting(forSpace = true)` without `byApp` throws, and with RoomDownloadsRepositoryTest: `statuses()`, `status()` and `downloads()` give `byApp` for the app's waiting row and not for the user's, and `forSpace` as before.

## 2. The offer

- [ ] 2.1 `DownloadStatusControl` in `:core:ui`: the outlined download button, heard as "Download now", for `Waiting` with `byApp`, and the string. Verify with new previews in `:feature:inbox-ui` of a card with the app's waiting row, the user's waiting row and an app's row waiting for space, and their screenshot tests in light, dark, large font and dynamic color, looking at every new and changed reference image.
- [ ] 2.2 `DownloadChip.Waiting(downloadNow)` and `chipOf` in `:feature:player-logic`, and DownloadChipView's clickable waiting chips with the "Download now" click label in `:feature:player-ui`. Verify with DownloadChipTest and the reducer tests that use the chip, and previews and screenshot tests of the clickable chips.
- [ ] 2.3 Emulator tests in `app/src/androidTest`, with HeldScheduler in place of DownloadSchedulerModule's scheduler, as WaitingChipTest has, so no run claims the rows: in the inbox, with TestVideo's channel subscribed and its upload saved through the database so the inbox shows it, an app's waiting row for it shows a button heard as "Download now", a tap on it leaves the row WAITING with `by_app` false and asks for a run, and a user's waiting row shows no such button; on the video screen, an app's waiting row makes the chip clickable with the click label "Download now", and a tap does the same, while the user's waiting chip keeps no click action (the existing test).

## 3. Docs and checks

- [ ] 3.1 Update docs/architecture.md's "The user's touch", with the race when the app's run started the download first, and the status and chip descriptions; docs/testing.md's "A tap goes first", whose app's rows now have a button, the new emulator tests, and a hand check; and ADR 0010 with a dated note that a waiting row of the app's also becomes the user's on a tap, next to its #60 note on the queue's split. Verify by reading them against the specs.
- [ ] 3.2 Hand check on emulator-5556, once the coordinating session gives the slot: queue the app's rows as docs/testing.md says, unplug, then on mobile data tap "Download now" in the inbox and on the video screen's chip, and on a row that waits for space; check that the user's waiting row has no button, that a row tap still streams, and TalkBack on the button and the chip. Record it in the pull request.
- [ ] 3.3 Run `./gradlew spotlessCheck detekt lint test testDebugScreenshotTestDefaultTestSuite assembleDebug`, `python3 scripts/scan_screenshot_tests.py` and `python3 scripts/pre_push_gate.py`, and the reviewer subagent. Verify all pass, the gate ends with PASS, and the reviewer says Ready.

## Workflow follow-up

- Archive this change with /opsx:archive as the pull request's last commit, then run the reviewer again.
- Draft follow-up issues in the notes folder for the design's card line, footer and offline inbox, if they are worth building, and tell the coordinating session.
