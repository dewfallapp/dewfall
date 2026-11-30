# Tasks

## 1. Storage

- [x] 1.1 Add KeptVideoEntity (`kept_videos`: `video_id` primary key, `kept_at`) and KeptVideoDao (isKept, keptIds, keep with insert-or-ignore, clear) to `:core:database`, register them in DewfallDatabase, and commit the schema file the build writes; verify with DAO tests in core/database/src/androidTest on emulator-5556 (Android 10)
- [x] 1.2 Add KeptVideosRepository and RoomKeptVideosRepository with its Hilt binding in `:core:data`'s `keep` package, and provide KeptVideoDao in DatabaseModule and in `:app`'s androidTest TestDatabaseModule; verify `./gradlew :app:compileDebugAndroidTestKotlin` builds, and with unit tests that keep twice keeps the first time, clear removes it, and writes finish when the caller is cancelled
- [x] 1.3 Add "the videos you keep" to PRIVACY.md's list of what the app stores, and document the `kept_videos` table, the repository, and how #64's cleanup and #68's export read it (export reads the table, with `kept_at`) in docs/architecture.md; verify the links resolve

## 2. Shared UI

- [x] 2.1 Add `ic_keep.xml` from Material Symbols Rounded and MetaBadge to `:core:designsystem`; verify with a preview, here the Downloads screen's previews and screenshots, which show MetaBadge through KeptBadge, and the architecture doc's glyph list
- [x] 2.2 Add KeptBadge with the "Kept" string to `:core:ui`, and a `badges` slot at the start of VideoRowItem's meta line; verify existing screenshot tests of the inbox, channel page and search still pass unchanged

## 3. Video screen

- [x] 3.1 Add SavedKeep, the `kept` field, and the KeptChanged, KeptUnreadable, Keep and ClearKeep intents to PlayerContract and PlayerReducer; verify with reducer tests
- [x] 3.2 Make PlayerViewModel follow and write the mark; verify with ViewModel tests for reading, keeping, clearing, an unreadable mark and a failed write
- [x] 3.3 Add the Keep chip between the download and watched chips, sharing a ToggleChip with the watched chip; set the previews' page to not kept so existing previews show "Keep"; add previews and screenshot tests in light, dark, large font and dynamic color for "Keep" and "Kept"; verify with `./gradlew testDebugScreenshotTestDefaultTestSuite`

## 4. Downloads screen

- [x] 4.1 Add `kept: KeptMarks` (Reading, Read, Unreadable) and the KeptRead and KeptUnreadable intents to DownloadsContract and DownloadsReducer; verify with reducer tests
- [x] 4.2 Make DownloadsViewModel follow the kept IDs; verify with ViewModel tests
- [x] 4.3 Show KeptBadge on rows of kept videos in both sections; add previews and screenshot tests in light, dark, large font and dynamic color; verify with the screenshot tests

## 5. Checks

- [x] 5.1 Run every check of the pull request workflow and `python3 scripts/scan_screenshot_tests.py`; verify they pass
- [x] 5.2 Check on emulator-5556 by hand: keep a downloaded video, see "Kept" on Downloads, remove and download again, still kept, clear it; verify the steps in the PR description

## Workflow follow-up

- Run the reviewer, fix its findings, and open the pull request.
- Archive this change with /opsx:archive as the pull request's last commit, and run the reviewer again on that commit.
