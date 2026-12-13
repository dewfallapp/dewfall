# Tasks

Two pull requests, as design.md's "The pull requests" says. Groups 1 to 3 are the first, groups 4 to 8 the second, which closes #72 and archives this change as its last commit.

## 1. Which videos have saved subtitles (`:core:database`, `:core:data`)

- [x] 1.1 Add the `savedVideoIds()` Flow query to SubtitleSearchDao, as design.md's "Two read queries" says, with DAO tests in core/database/src/androidTest for SAVED, WAITING, NONE and UNAVAILABLE rows, watched and unwatched videos, and a new set after a save and after a delete; verify `ANDROID_SERIAL=emulator-5556 ./gradlew :core:database:connectedDebugAndroidTest` passes on Android 10 and on Android 17, and the schema file doesn't change
- [x] 1.2 Add `savedVideoIds()` to SubtitleSearch and RoomSubtitleSearch, as `Flow<Set<VideoId>>` without repeats, with JVM tests on a fake DAO; verify `./gradlew :core:data:testDebugUnitTest` passes

## 2. The searchable mark (`:core:ui`, four lists)

- [x] 2.1 Add SubtitlesBadge to `:core:ui`, "CC" with the content description "Searchable subtitles"; `:core:ui` has no screenshot tests, so the rows that show it are recorded in the four lists' previews in 2.2 to 2.4, as KeptBadge's are in the Downloads screen's
- [x] 2.2 Add the saved set to the inbox's state, an intent its ViewModel sends from `savedVideoIds()`, and the badge in its rows, with reducer and ViewModel tests; verify `./gradlew :feature:inbox-logic:test :feature:inbox-ui:testDebugUnitTest` passes
- [x] 2.3 Do the same for the channel page, the Downloads screen and Search YouTube's results; verify each module's tests pass
- [x] 2.4 Record the changed screenshot images and look at each; verify `./gradlew testDebugScreenshotTestDefaultTestSuite` and `python3 scripts/scan_screenshot_tests.py` pass

## 3. First pull request checks

- [x] 3.1 Add the saved query to docs/architecture.md's subtitles sections and the badge to its `:core:ui` list; verify the links resolve
- [x] 3.2 Hand check on emulator-5556: the mark on a downloaded video with subtitles in the inbox, on its channel page, on the Downloads screen and in Search YouTube's results, its absence on a video without subtitles, TalkBack reading "Searchable subtitles", light, dark and the largest font; verify by screenshots in the notes folder
- [x] 3.3 Run every check of the pull request workflow and the pre-push gate; verify all pass

## 4. The sheet and the keys (`:core:ui`, `:app`)

- [ ] 4.0 Add the `coveredVideoIds()` Flow query to SubtitleSearchDao and `coveredVideoIds()` to SubtitleSearch, with DAO tests (saved and watched only, unwatched dropped, a new set after a save, a delete and a watch mark) and JVM tests; verify `ANDROID_SERIAL=emulator-5556 ./gradlew :core:database:connectedDebugAndroidTest` on Android 10 and 17 and `./gradlew :core:data:testDebugUnitTest` pass

- [x] 4.1 Add the Material Symbols "subtitles" glyph to `:core:designsystem`; verify it renders in a preview
- [x] 4.2 Add SearchChoiceSheet to `:core:ui`, with previews and screenshot tests in light, dark, large font and dynamic color; verify the screenshot tests pass after recording
- [ ] 4.3 Show the sheet from `:app` for the three search buttons, keep the "No channels yet" buttons on Search YouTube through a new `onOpenYouTubeSearch`, change the three buttons' content descriptions to "Search", and add SubtitleSearchKey, `openSubtitleSearch(from)` and SearchKey's `startText`, with BackStack tests; verify `./gradlew :app:testDebugUnitTest` passes

## 5. Search YouTube's start text (`:feature:youtube-search-*`)

- [ ] 5.1 Give YouTubeSearch a `startText` parameter that its route passes to `rememberTextFieldState`, with the cursor after it, focus and the keyboard open and nothing sent, with a screenshot test of a field with a start text and an emulator test in 7.1 that no request reaches the fake; verify `./gradlew :feature:youtube-search-ui:testDebugUnitTest` passes

## 6. Search subtitles (`:feature:subtitle-search-*`)

- [ ] 6.1 Add `:feature:subtitle-search-logic` with the state, intents, reducer and helpers, as design.md's "The screen: modules and MVI" says, with reducer tests for every intent, stale answers, the letter-or-digit rule, the count and "more matched" lines, an unknown count after a covered-set read that fails (question 12), the clock text and the watched words, a watched time after now included; verify `./gradlew :feature:subtitle-search-logic:test` passes
- [ ] 6.2 Add `:feature:subtitle-search-ui` with the ViewModel, its saved text, the 300 ms wait, the search key, searching again on a covered-set change, also one that came while the screen's reads were stopped, no search for an unchanged set or a `QueryChanged` with the current text, and errors, with ViewModel tests; verify `./gradlew :feature:subtitle-search-ui:testDebugUnitTest` passes
- [ ] 6.3 Add the screen, its cards and moments with highlights, the before-search, no-results, failed and "more matched" states, and its previews and screenshot tests in light, dark, large font and dynamic color; verify the screenshot tests pass after recording and each image matches the SubSearch, SubResults and StateNoResultsSubtitles frames
- [ ] 6.4 Wire `SubtitleSearch(onOpenVideo, onSearchYouTube, onBack)` into `:app`'s entries; verify `./gradlew assembleDebug` passes

## 7. Tests on the emulator and docs

- [ ] 7.1 Add `:app` emulator tests, with seeded rows that hold no link on YouTube's image hosts: the sheet from the inbox, Search subtitles from it, a seeded watched video's line found by a word, back to the inbox, and "Search YouTube instead" with the text and no request; add a `StateRestorationTester` test that after a restore the field holds the text and the fake search's call count doesn't go up; verify `ANDROID_SERIAL=emulator-5556 ./gradlew :app:connectedDebugAndroidTest` passes
- [ ] 7.2 Add the two modules to AGENTS.md's module list and "Where things are", and the screen, the sheet and the keys to docs/architecture.md, and the new emulator tests to docs/testing.md; verify the links resolve
- [ ] 7.3 Update PRIVACY.md: the images paragraph names the results of a subtitle search and says that loading a result's thumbnail can show YouTube which watched videos matched a search, never the words searched for; the subtitles paragraph says the subtitles are kept so Search subtitles can search what was said; verify the wording against the transcript-search and list-images deltas

## 8. Second pull request checks

- [ ] 8.1 Hand check on emulator-5556 with real saved subtitles: the sheet from the inbox, Channels and Downloads, results, a highlighted match, the no-results state, the "more matched" state, light, dark, the largest font, TalkBack, rotation and back, "Marked unwatched on the video screen" with more than 5 seconds away, and "Marked watched while the screen shows"; verify by screenshots in the notes folder
- [ ] 8.2 Run every check of the pull request workflow and the pre-push gate; verify all pass

## Workflow follow-up

- Run the reviewer subagent before each pull request and after each round of fixes.
- Archive this change with `openspec archive search-subtitles-screen --yes` as the second pull request's last commit, point links to openspec/changes/search-subtitles-screen/, such as SubtitlesBadge's KDoc, at the living specs in openspec/specs/ or the archived paths, and run the reviewer again on that commit.
