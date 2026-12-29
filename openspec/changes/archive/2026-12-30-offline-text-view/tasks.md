# Tasks

Two pull requests: `feat/74-lines-around-a-moment` (group 1, nothing users see) and `feat/74-offline-text-view` (groups 2 to 4), which closes #74.

## 1. Data: the lines around a match, and the connection

- [x] 1.1 `:core:model`: the lines around a match, with the video's title, channel and watched time; toString documented as user data.
- [x] 1.2 `:core:database`: the Flow query of design.md's decision 5. DAO tests: middle, first, second and last line, a video with one line, lines that start together, another video's line ID, an unwatched video, a delete and a re-save while collecting, and a query plan that uses the index. Verify on Android 10 and Android 17 with `ANDROID_SERIAL=emulator-5556 ./gradlew :core:database:connectedDebugAndroidTest`.
- [x] 1.3 `:core:data`: the repository over it, 3 lines on each side, null when the match is gone, no repeats. Verify with unit tests (`./gradlew :core:data:testDebugUnitTest`).
- [x] 1.4 `:core:data`: PhoneConnection, its pure mapping and its Hilt binding, with ACCESS_NETWORK_STATE in the module's manifest. Unit tests cover the mapping for every combination of internet, validated and blocked, and the callback's order of events. Verify that the merged release manifest's permissions are unchanged.
- [x] 1.5 docs/architecture.md: both parts. Verify each name exists in the code.

## 2. The tap

- [x] 2.1 `:feature:subtitle-search-logic`: `MomentTapped`, its result and the effects; a second tap while one is pending changes nothing. Reducer tests.
- [x] 2.2 `:feature:subtitle-search-ui`: the ViewModel's decision. ViewModel tests: confirmed asks for no files; unconfirmed and none with files, without files, with missing files and with an unreadable check; a connection read or a file check that throws still ends in one effect, and the next tap works.
- [x] 2.3 `:app`: `SubtitleTextKey`, `openSubtitleText`, and `openVideo` from a moment only while the calling screen is on top. BackStackTest and NavKeysTest cover double taps, back, the round trip through serialization, and a toString that hides the contents. A test serializes the key made from a search result and checks that it holds none of the line's text and none of the query.

## 3. The screen

- [x] 3.1 `:feature:subtitle-search-logic`: the state, intents and reducer. Reducer tests for every content and connection.
- [x] 3.2 `:feature:subtitle-search-ui`: the ViewModel and the screen, with previews in light, dark, dynamic color and the largest font: offline, with a network, the first line, an Arabic line, missing details, gone and failed. ViewModel tests cover a failed read, a read again on return, and a log line with no user data. Look at every new reference image.
- [x] 3.3 `:app` emulator tests, with a fake PhoneConnection: offline opens the text with its lines and semantics and asks for no stream links; the network comes back and "Play from" starts at the moment; offline with a download plays from the files; an unconfirmed network opens the text with the button; subtitles deleted while it shows; back to the results; a recreated activity keeps the highlight. Verify on emulator-5556, API 29 and API 37.
- [x] 3.4 Docs: AGENTS.md's Modules rule, ADR 0002's dated note, docs/architecture.md, docs/testing.md's hand checks and docs/design/screens.md where the words differ from the frame.

## 4. Checks

- [x] 4.1 The pull request workflow's checks pass locally, and `./gradlew :app:assembleDebugAndroidTest` compiles.
- [x] 4.2 Hand checks on emulator-5556, recorded in the pull request: airplane mode with and without a download, a network without confirmed internet, the network coming back and going while the screen shows, light and dark, the largest font, TalkBack, rotation in a large window, back, and process end.

## Workflow follow-up

- Run the reviewer, the gate and CodeRabbit's one review for each pull request, and hand each to the merge desk.
- Archive this change as the second pull request's last commit, then run the reviewer again.
