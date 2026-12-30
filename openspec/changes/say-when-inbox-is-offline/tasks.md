# Tasks

One pull request, `feat/336-offline-inbox`, which closes #336.

## 1. State

- [x] 1.1 `:feature:inbox-logic`: `offline`, `ConnectionChanged`, the offline banner before the check's and the storage banner, and `cantStream`. Reducer and state tests: every pair of banners and all three, each content, a running check, and `cantStream` for every download status online, offline and with unreadable statuses. Verify with `./gradlew :feature:inbox-logic:test`.
- [x] 1.2 `:feature:inbox-ui`: InboxViewModel reads PhoneConnection with the rest. ViewModel tests with virtual time: a first NONE counts at once; NONE after another answer counts at 1 second and not before; a gap shorter than 1 second never shows; UNCONFIRMED counts as online; a read that throws counts as online and leaves the rest of the inbox working; no read while the inbox doesn't show; an inbox that stopped reading while online and starts again while offline says so at once, although its state still said online. Verify with `./gradlew :feature:inbox-ui:testDebugUnitTest`.

## 2. Screen

- [x] 2.1 `:core:designsystem`: `ic_cloud_off` from the same Material Symbols commit as the other glyphs. `:core:ui`: `CantStreamWords()`.
- [x] 2.2 `:feature:inbox-ui`: the banner and the rows. Previews and screenshot tests in light, dark, large font and dynamic color: every row state offline, and "You're all caught up" offline. Look at every new image, and check that no existing one changed.
- [x] 2.3 `:app`: an emulator test, InboxOfflineTest, with FakePhoneConnection: going offline and back while the inbox is open changes the banner, the row's words and its button; the banner is a polite live region and the row isn't one; an unconfirmed network changes nothing; a tap on the row opens the video screen and back returns. Verify it, and OfflineTextTest, whose inbox is now offline too, on emulator-5556, API 29 and API 37.

- [x] 2.4 A check that the user runs offline has the banner read again when it ends: reducer and ViewModel tests, a second check in a row, a check during which the phone goes offline, and a check of the app's own.
- [ ] 2.5 InboxOfflineTest: a new banner takes the old one's place after each of two offline checks. Verify it on emulator-5556, API 37.

## 3. Docs

- [x] 3.1 docs/testing.md: what InboxOfflineTest checks, a hand check of the offline inbox, the "Offline" hand check's banner and row words, and the three that this change makes false. In "Checking the inbox by hand", "Process death" and "Checking for new videos" get the check's banner with a network that Android reports but that reaches nothing, a private DNS host that doesn't exist, instead of with no network. In "Checking the overnight check by hand", "No connection" expects the offline banner and no check's banner. Verify each by doing it.
- [x] 3.2 docs/architecture.md: what the inbox reads and shows, the check's reason in "Errors from YouTube" for not looking at the connection, and PhoneConnection's third user. docs/design/screens.md: which rows say "Can't stream right now" and which keep their words. Verify each name exists in the code.

## 4. Checks

- [ ] 4.1 The pull request workflow's checks pass locally, and `./gradlew :app:assembleDebugAndroidTest` compiles.
- [x] 4.2 The false offline check, online, with a screen recording to look for a flash of the banner:
  - A cold start on both versions.
  - Android 17: with the process alive, go home and stay away for at least a minute. Before returning, check that `dumpsys netpolicy` lists Dewfall's UID with a blocked reason, or the check proves nothing. Then open the app from the recent apps.
  - Android 10: the same with Battery Saver on, checked the same way. If no block shows there, record that the check doesn't apply.
  - If the banner flashes, a first NONE waits the 1 second too. Then the requirement's "The first answer ... SHALL count at once", its scenario "Opening the app offline", design.md's decision 3 and the ViewModel tests of the first answer change with it.
- [ ] 4.3 Hand checks on emulator-5556, Android 10 and Android 17, recorded in the pull request: going offline and online with airplane mode while the inbox is open; opening the app offline; Wi-Fi off with mobile data on, with the gap measured while "Mobile data always active" is off; a network without confirmed internet; a check started offline, then online again; a tap on a row that can't stream, and on a downloaded one, offline; light, dark and the largest font; TalkBack on Android 17, with a check started offline too: if the user is left without any sign of how it ended, ask the coordinating session again; no request in the log while offline.

## Workflow follow-up

- Run the reviewer, the gate and CodeRabbit's one review, and hand the pull request to the merge desk.
- Archive this change as the last commit, then run the reviewer again.
