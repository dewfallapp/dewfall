# Tasks

## 1. The record

- [ ] 1.1 Add `space_wait_at` and `space_wait_bytes` to DownloadEntity, the DAO's `waitForSpace` UPDATE, which keeps the time unless the bytes grew, the clear of every row's mark in `remove` and in `finish` of a `by_app` row, a `clearSpaceWaits` query, and the space wait query (count of WAITING or DOWNLOADING `by_app` rows and their latest mark). Commit the schema file the build writes. Verify with DAO tests in `core/database/src/androidTest`: the mark is set with the row back to WAITING, its bytes and tries; a second wait with the same bytes keeps the first time, and one after more bytes gets a new time; a claim keeps the marks and the wait; a progress write past `space_wait_bytes` ends the wait; a remove, a `by_app` finish and `clearSpaceWaits` clear every mark, and a user's finish doesn't; and in `:core:data`, a higher limit clears the marks, and a lower or equal one or a failed write doesn't; the query is null with no marked row, or only a paused, failed or user's marked one; run `ANDROID_SERIAL=emulator-5556 ./gradlew :core:database:connectedDebugAndroidTest` on Android 10 once the coordinating session gives the emulator slot.
- [ ] 1.2 Add `DownloadQueue.waitForSpace` and RoomDownloadQueue's implementation, `SpaceWait` and `SpaceRoom` in `:core:model`, `DownloadStatus.Waiting.forSpace`, `DownloadsRepository.spaceWait()`, `forSpace` in `statuses()`, `downloads()` and `status()`, and the clear in DataStoreStorageLimitRepository's `set` after a write that raised the limit. Verify with `./gradlew :core:data:testDebugUnitTest`: at, below and over the limit, an unreadable limit, a space read that throws, one and several videos, a user's waiting row never `forSpace`, a lower or equal limit and a failed limit write that clear nothing.
- [ ] 1.3 Make `DownloadOutcomes.waitForSpace` call `queue.waitForSpace` instead of `backToWaiting`, with no other change to `:core:download`'s run code. Verify with `./gradlew :core:download:testDebugUnitTest`, updating the fakes and the outcome tests to check the new call.

## 2. The rows and the card

- [ ] 2.1 Add the `pause_circle` glyph to `:core:designsystem`, copied from Material Symbols Rounded at the commit of the other glyphs, with the same header. Add "Waiting for space" and its glyph to `DownloadStatusWords` in `:core:ui`. Verify with a new preview of a waiting-for-space row in `:feature:inbox-ui` and its screenshot tests, in light, dark, large font and dynamic color, since `:core:ui` has no screenshot test source set.
- [ ] 2.2 The Downloads screen: the status line's words and glyph for a waiting-for-space row, the space wait in DownloadsState through a new intent, and the card's message for `BELOW_LIMIT` with the `pause_circle` glyph. Verify with reducer and ViewModel tests in `:feature:downloads-logic` and `-ui`, and updated previews and screenshot tests, looking at every changed reference image.

- [ ] 2.3 The video screen's chip: `DownloadChip.WaitingForSpace`, `chipOf`, and DownloadChipView's static chip with the glyph. Verify with `chipOf` and reducer tests in `:feature:player-logic`, and a preview and screenshot tests in `:feature:player-ui`.

## 3. The inbox's banner

- [ ] 3.1 The Banner's optional second, tonal action in `:core:designsystem`. Verify with the storage banner's previews and screenshot tests in `:feature:inbox-ui` (3.2), since `:core:designsystem` has no screenshot test source set.
- [ ] 3.2 InboxState's space wait, its intent and reducer, InboxViewModel's read with a caught failure, the storage banner's three kinds and plurals, the check's banner first, `onRaiseLimit` and `onManageDownloads` on the inbox's public composable, and `:app`'s wiring to the Settings and Downloads destinations. Verify with reducer and ViewModel tests, previews and screenshot tests of each kind with one and three videos, and an `:app` navigation test that the two actions select their destinations.

## 4. The notification

- [ ] 4.1 `SpaceWaitNotice` and its notification in `:core:download`: the three texts and plurals, the actions, the private lock screen version, posting once per wait recorded in this process and taking it away when the wait ends, with nothing posted again by a try that keeps the same `since`, started from DewfallApplication. `:core:download`'s own copy of the glyph for the small icon. `:app` provides the two PendingIntents, each with its own action and request code, and MainActivity selects the destination through `destinationOf` in `onCreate` and `onNewIntent`. Verify with unit tests of the notice's post and cancel rules over a fake Flow and clock, unit tests in `:app` of `destinationOf` (each known action, an unknown one, none, FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY, a recreated activity), and a test that the two PendingIntents and SessionActivity's differ by `filterEquals`, plus the hand check in 5.2.

## 5. Docs and checks

- [ ] 5.1 Update docs/architecture.md (the record, the space wait, the notice, `:core:download`'s glyph copy), ADR 0005 with a dated note that #310 now tells the user, ADR 0012 with a dated note that this notice is separate from #62's and leaves the overnight job a plain one, PRIVACY.md (the new notification, what the lock screen shows, that companion apps of watches and cars can mirror it, and line 24's "show no notification"), AGENTS.md's product rule "User data stays on the device" with the second exception, quoting answer 3, and openspec/config.yaml's copy of it, and docs/testing.md's hand check. Verify by reading them against the specs.
- [ ] 5.2 Hand check on emulator-5556, once the coordinating session gives the slot: set a 5 GB limit with a tapped download past it, queue app rows by an overnight run as docs/testing.md says, then check the rows, the banner and its buttons, the card, the notification and its actions, the lock screen, a swipe, and the ends of the wait (raise the limit, remove a download), with TalkBack on the banner and a row. Record it in the pull request.
- [ ] 5.3 Run `./gradlew spotlessCheck detekt lint test testDebugScreenshotTestDefaultTestSuite assembleDebug`, `python3 scripts/scan_screenshot_tests.py` and `python3 scripts/pre_push_gate.py`, and the reviewer subagent. Verify all pass, the gate ends with PASS, and the reviewer says Ready.

## Workflow follow-up

- Archive this change with /opsx:archive as the pull request's last commit, then run the reviewer again.
