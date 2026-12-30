# Proposal

## Why

Being offline is a normal state for Dewfall, but the inbox doesn't mention it. A row whose video isn't on the phone looks the same as with a connection, and a tap on it ends in the video screen's "YouTube can't be reached". The design's "Inbox, offline" frame (StateOffline) answers both questions a user has: is something wrong, and what can I watch now ([#336](https://github.com/dewfallapp/dewfall/issues/336)).

## What Changes

- **A banner.** While the phone is offline, the inbox shows "You're offline. Downloaded videos still play." with the `wifi_off` glyph, above its cards or above "You're all caught up".
- **Which banner first (question 1).** The offline banner, then the check's, then the storage banner, as the design system's Banner says.
- **The rows.** A video that isn't downloaded says "Can't stream right now" with the `cloud_off` glyph, and loses its download button while the phone is offline, as the design system's VideoRow says.
- **A tap (question 2)** still opens the video screen.
- **What counts as offline (question 3).** Only no usable network at all. A network that Android hasn't confirmed counts as online. A connection that drops counts as offline after 1 second, so a switch from Wi-Fi to mobile data doesn't flash the banner. If the hand check shows a false flash when the app opens, the first answer waits that second too.
- **A screen reader (question 4)** hears the banner when it appears, and nothing from the rows or when the connection returns.
- **Downloads that run or wait (question 5).** A download that the app queued by itself and that waits says "Can't stream right now" too. Every download the user has touched, and one that runs, is paused or failed, keeps its own words and control.
- **Not in this change.** Other screens' offline states and the final pass over all of them (#83), the slow load after airplane mode (#406), and any change to the video screen.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `inbox`: adds the offline banner and the offline rows, and changes the order of the banners and each row's download status while offline.
- `background-sync`: a waiting download of the app's offers no "Download now" in the inbox while the phone is offline.
- `downloads`: "Waiting for space" and the storage banner give way in the inbox while the phone is offline.

## Impact

- `:feature:inbox-logic`: whether the phone is offline in the state, the choice of banner, and which rows can't stream.
- `:feature:inbox-ui`: the ViewModel reads PhoneConnection, which exists since #74, plus the banner, the rows, previews and screenshot tests.
- `:core:ui` and `:core:designsystem`: the row's words, and the `cloud_off` glyph from Material Symbols, under the Apache License 2.0 as the others are.
- `:app`: one emulator test class with the fake connection that exists.
- docs/architecture.md, docs/testing.md and docs/design/screens.md, in a few lines each.
- No new dependency, request, setting, stored data, log line or permission.
