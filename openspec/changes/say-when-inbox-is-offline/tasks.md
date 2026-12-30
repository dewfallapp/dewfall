# Tasks

One pull request, `feat/336-offline-inbox`, which closes #336.

## 1. State

- [ ] 1.1 `:feature:inbox-logic`: `offline`, `ConnectionChanged`, the offline banner before the check's and the storage banner, and `cantStream`. Reducer and state tests: every pair of banners and all three, each content, a running check, and `cantStream` for every download status online, offline and with unreadable statuses. Verify with `./gradlew :feature:inbox-logic:test`.
- [ ] 1.2 `:feature:inbox-ui`: InboxViewModel reads PhoneConnection with the rest. ViewModel tests with virtual time: a first NONE counts at once; NONE after another answer counts at 1 second and not before; a gap shorter than 1 second never shows; UNCONFIRMED counts as online; a read that throws counts as online and leaves the rest of the inbox working; no read while the inbox doesn't show. Verify with `./gradlew :feature:inbox-ui:testDebugUnitTest`.

## 2. Screen

- [ ] 2.1 `:core:designsystem`: `ic_cloud_off` from the same Material Symbols commit as the other glyphs. `:core:ui`: `CantStreamWords()`.
- [ ] 2.2 `:feature:inbox-ui`: the banner and the rows. Previews and screenshot tests in light, dark, large font and dynamic color: every row state offline, and "You're all caught up" offline. Look at every new image, and check that no existing one changed.
- [ ] 2.3 `:app`: an emulator test, InboxOfflineTest, with FakePhoneConnection: going offline and back while the inbox is open changes the banner, the row's words and its button; the banner is a polite live region and the row isn't one; an unconfirmed network changes nothing; a tap on the row opens the video screen and back returns. Verify on emulator-5556, API 29 and API 37.

## 3. Docs

- [ ] 3.1 docs/architecture.md, docs/testing.md and docs/design/screens.md, a few lines each. Verify each name exists in the code.

## 4. Checks

- [ ] 4.1 The pull request workflow's checks pass locally, and `./gradlew :app:assembleDebugAndroidTest` compiles.
- [ ] 4.2 Hand checks on emulator-5556, Android 10 and Android 17, recorded in the pull request: going offline and online with airplane mode while the inbox is open; opening the app offline; opening it from the home screen online, with no flash of the banner; Wi-Fi off with mobile data on; a network without confirmed internet; a check started offline, then online again; a tap on a row that can't stream, and on a downloaded one, offline; light, dark and the largest font; TalkBack on Android 17; no request in the log while offline.

## Workflow follow-up

- Run the reviewer, the gate and CodeRabbit's one review, and hand the pull request to the merge desk.
- Archive this change as the last commit, then run the reviewer again.
