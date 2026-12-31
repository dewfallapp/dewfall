# Proposal

## Why

Being offline is a normal state for Dewfall, but the inbox doesn't mention it. A row whose video isn't on the phone looks the same as with a connection, and a tap on it ends in the video screen's "YouTube can't be reached". The design's "Inbox, offline" frame (StateOffline) answers both questions a user has: is something wrong, and what can I watch now ([#336](https://github.com/dewfallapp/dewfall/issues/336)).

## What Changes

- **A banner.** While the phone is offline, the inbox shows "You're offline. Downloaded videos still play." with the `wifi_off` glyph, above its cards or above "You're all caught up".
- **Which banner first (question 1).** The offline banner, then the check's, then the storage banner, as the design system's Banner says.
- **The rows.** A video that isn't downloaded says "Can't stream right now" with the `cloud_off` glyph, and loses its download button while the phone is offline, as the design system's VideoRow says.
- **A tap (question 2)** still opens the video screen.
- **What counts as offline (question 3).** Only no usable network at all. A network that Android hasn't confirmed counts as online. A connection that drops counts as offline after 1 second, so a switch from Wi-Fi to mobile data doesn't flash the banner. If the hand check shows a false flash when the app opens, the first answer waits that second too.
- **A screen reader (question 4)** hears the banner when it appears, again after each check that the user runs offline, and nothing from the rows or when the connection returns.
- **Downloads that run or wait (question 5).** A download that the app queued by itself and that waits says "Can't stream right now" too. Every download the user has touched, and one that runs, is paused or failed, keeps its own words and control.
- **Not in this change.** Other screens' offline states and the final pass over all of them (#83), the slow load after airplane mode (#406), and any change to the video screen.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `inbox`: adds the offline banner and the offline rows, and changes the order of the banners and each row's download status while offline.
- `background-sync`: while the phone is offline, a waiting download of the app's has other words in the inbox and offers no "Download now" there.
- `downloads`: "Waiting to download", "Waiting for space" and the storage banner give way in the inbox while the phone is offline.

## Impact

- `:feature:inbox-logic`: whether the phone is offline in the state, the choice of banner, and which rows can't stream.
- `:feature:inbox-ui`: the ViewModel reads PhoneConnection, which exists since #74, plus the banner, the rows, previews and screenshot tests.
- `:core:ui` and `:core:designsystem`: the row's words, and the `cloud_off` glyph from Material Symbols, under the Apache License 2.0 as the others are.
- `:app`: one emulator test class with the fake connection that exists.
- docs/architecture.md, docs/testing.md and docs/design/screens.md, in a few lines each.
- No new dependency, request, setting, stored data, log line or permission.

## The maintainer's answers

Answered by the coordinating session under the maintainer's delegation of December 1, 2026, on December 31, 2026, in a cross-session message, about this change at b10be4f3. Each question is quoted with its options.

1. "(banner order) The inbox shows one banner at a time: offline first, then the check's, then the storage banner, as the design system's Banner says. A check that the user starts offline then shows only the offline banner; the check's banner with "Try again" shows once the phone is online. Options: "Offline first (Recommended)" / "The check's banner first, as today"." Answer: "Offline first (Recommended)".
2. "(tap) A tap on a row that says "Can't stream right now" does what? Options: "Opens the video screen, as today (Recommended)" / "Nothing" / "A message in place, with new words". Reason: Android can be wrong, and the screen has "Try again"." Answer: "Opens the video screen, as today (Recommended)".
3. "(what counts as offline) Only no usable network at all counts, so a Wi-Fi with a sign-in page, or any network Android hasn't confirmed, says nothing. A connection that drops counts after 1 second, so a switch from Wi-Fi to mobile data doesn't flash the banner. The first answer when the inbox opens counts at once; if the hand check shows a false flash there (Android 15+ blocks background apps' network and may lift it a moment late), that first answer waits the 1 second too, with no second approval. Options: "Accept, with the fallback (Recommended)" / "Unconfirmed counts as offline too" / "No 1 second wait"." Answer: "Accept, with the fallback (Recommended)". "If you use the fallback, the scenario "Opening the app offline" ("without waiting a second") changes to match, and the PR says what the hand check showed."
4. "(screen reader) It reads the banner once when it appears. The rows don't announce their change, and nothing is said when the connection returns; each row reads "Can't stream right now" with its title when reached. Options: "Accept (Recommended)" / "Also announce that the phone is back online"." Answer: "Accept (Recommended)".
5. "(downloads that run or wait) Offline, "Can't stream right now" with no button replaces the words and button on a row with no download, and on the app's own waiting downloads ("Waiting to download" or "Waiting for space", with "Download now"). The app queues every new inbox video itself, so without them almost no row would say it. The user's own waiting download keeps "Waiting to download", and running, paused and failed ones keep their words and buttons. docs/design/screens.md records it. Options: "Accept (Recommended)" / "Only rows with no download" / "Every row that isn't downloaded"." Answer: "Accept (Recommended)".

Approval: "approve say-when-inbox-is-offline as a whole at b10be4f3, as one PR? Options: "Approve (Recommended)" / "Change something first"." Answer: ""Approve (Recommended)", say-when-inbox-is-offline as a whole at b10be4f3, as one PR."

"For the hand check, also try the check button while offline with a screen reader on: the line goes from "Checking for new videos" back to "Inbox" with no message of its own, so make sure the user isn't left without any sign. If they are, bring it back to me." Task 4.3 covers it.

The second plan check found two living requirements that the offline rows would contradict, so 56af0f0d added both to the deltas. The coordinating session was asked again, the same day and in the same way: "approve say-when-inbox-is-offline as a whole at 56af0f0d, with these two added deltas? Options: "Approve (Recommended)" / "Change something first"." Answer: ""Approve (Recommended)", say-when-inbox-is-offline as a whole at 56af0f0d, with the two added deltas." Answered by the coordinating session under the maintainer's delegation of December 1, 2026, on December 31, 2026, in a cross-session message.

Task 4.3's hand check on API 37 showed that TalkBack said only "Dewfall. Inbox" after such a check. The coordinating session was asked: "after a check started offline, TalkBack never says how it ended. Should it read the offline banner again?" Options: "A (recommended): when a check ends while the phone is offline, TalkBack reads "You're offline. Downloaded videos still play." again. Nothing changes on the screen. It adds one scenario to the inbox spec, a test, and a TalkBack check on API 37." / "B: accept it as it is. The user already heard that the phone is offline." / "C: the check's banner replaces the offline one after an offline check. That changes your answer 1 (offline first)." Answer: ""A". When a check that the user asked for ends while the phone is offline, TalkBack reads the offline banner again. A check that only the app started stays silent. Nothing changes on the screen, and "Offline first" stands. I approve the added inbox scenario on those terms, so you needn't ask again unless the behavior differs. Use no deprecated API for it: announceForAccessibility is deprecated, so check the current docs. Test that a second offline check in a row is read too, and that the banner isn't read twice when the phone goes offline during a check." Answered by the coordinating session under the maintainer's delegation of December 1, 2026, on December 31, 2026, in a cross-session message.

CodeRabbit's review then found that nothing is read when the user has scrolled the offline banner off the screen. That comes from reading the code, and nobody tried it by hand. The check's own banner has the same gap from before this change, and #83 covers both. The coordinating session was asked: "may an offline check end unannounced when the user has scrolled the offline banner off the screen?" Options: "Accept the exception (Recommended)": the spec says the banner is read again "unless the user has scrolled the banner off the screen". No code changes. A fix is better made for both banners at once, for example in #83. / "It must be announced there too": I change the code in this PR, with a test, and check TalkBack on API 37 again, so I'd need emulator-5556 after #82. Answer: ""Accept the exception (Recommended)". The spec may say that the banner is read again unless the user has scrolled it off the screen. The gap is older than this change and covers both banners, so one fix for both belongs in #83, and I'm adding it there now." Answered by the coordinating session under the maintainer's delegation of December 1, 2026, on December 31, 2026, in a cross-session message.
