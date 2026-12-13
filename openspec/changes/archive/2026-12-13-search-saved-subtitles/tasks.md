# Tasks

One pull request, as design.md's "The pull request" says. It closes #71 and archives this change as its last commit.

## 1. The index and the query (`:core:database`)

- [x] 1.1 Add SubtitleLineFtsEntity with `@Fts4(contentEntity = SubtitleLineEntity::class)`, the `unicode61` tokenizer and `remove_diacritics=1`, and register it in DewfallDatabase at version 1; verify `./gradlew :core:database:assembleDebug` writes the changed schema file in core/database/schemas/, with the FTS table and Room's four triggers on `subtitle_lines`, and commit it unedited
- [x] 1.2 Add SubtitleMatchRow and SubtitleSearchDao's `search(match, limit)` query, with SubtitleSearchDao in DewfallDatabase, as design.md's "The DAO query" says; verify `./gradlew :core:database:lint :core:database:detekt` passes
- [x] 1.3 Add SubtitleSearchDaoTest in core/database/src/androidTest: only watched videos with saved lines match, marked unwatched no longer matches, every word in one line in any order, a missing word, words on two lines, case and accents with "cafe" finding "Café", prefix matching, the start of a word only, one-letter words whole only, operator words, quotes and minus signs, `don't` as parts in a row, a 20-word query, a word of a letter newer than Unicode 6.1 next to "light", a case pair newer than Unicode 6.1 that doesn't fold, a lone sound label left out and a label inside a line kept, rows newest saved first, the cap with the 501st row and the cut video's latest moments kept, `EXPLAIN QUERY PLAN` with no `USE TEMP B-TREE FOR ORDER BY`, offsets of an ASCII line and of a line with an accented letter and a letter outside the Basic Multilingual Plane through `matchRanges`, a `save` that replaces lines, a delete of a `video_subtitles` row through the cascade, #75's `deleteOlderThan` through the same cascade, a delete of lines, and an update of a line's text; verify `ANDROID_SERIAL=emulator-5556 ./gradlew :core:database:connectedDebugAndroidTest` passes on Android 10 and on Android 17
- [x] 1.4 Add SubtitleSearchTimingTest, skipped unless `searchTiming` is `true`, with its two cases, all watched and 50 of 500 watched, as design.md's "Speed" says; verify on the Android 10 emulator, with the `am instrument` command, that every median is under 250 ms with and without `order = DESC`, keep the faster, and record the medians

## 2. The search (`:core:model`, `:core:data`)

- [x] 2.1 Add SubtitleSearchResults, SubtitleSearchVideo and SubtitleMoment to `:core:model`; verify `./gradlew :core:model:test` passes
- [x] 2.2 Add `subtitleMatch` with JVM tests: empty, spaces and punctuation only give null, one word, two words, one-letter words without a star, operator words in either case quoted, quotes, minus, star, brackets and parentheses dropped, `don't` and `well-known` as phrases of parts, accents and letters outside ASCII kept, a letter outside the Basic Multilingual Plane, digits, and the 20-word limit; verify `./gradlew :core:data:testDebugUnitTest` passes
- [x] 2.3 Add `matchRanges` to `:core:model` with JVM tests: ASCII, accented letters, a letter outside the Basic Multilingual Plane, two matches, overlapping matches merged, and empty, malformed and out-of-range offsets dropped; verify `./gradlew :core:model:test` passes
- [x] 2.4 Add SubtitleSearch and RoomSubtitleSearch, bound in SubtitlesModule, with JVM tests on a fake DAO: a null match reads nothing, the limit asked is 501, `hasMore` at 500 and 501 rows, videos by `watched_at` newest first whatever their row order, then by video ID, lines by start then id, `lineId` kept, every column mapped, and a database failure thrown on; verify `./gradlew :core:data:testDebugUnitTest :core:data:lint` passes

## 3. Docs

- [x] 3.1 Add the FTS table to docs/architecture.md's database tables, and a section on searching subtitles: FTS4 and why not FTS5, the triggers and the cascade, the tokenizer and its limits, the query builder, the rowid order, the cap and the migration warning; add SubtitleSearchDaoTest and the timing test's command and result to docs/testing.md's Database tests; verify the links resolve

## 4. Checks

- [x] 4.1 Run every check of the pull request workflow, `./gradlew spotlessCheck detekt lint test testDebugScreenshotTestDefaultTestSuite assembleDebug` and `python3 scripts/scan_screenshot_tests.py`, and the pre-push gate; verify all pass

## Workflow follow-up

- Run the reviewer subagent before the pull request and after each round of fixes.
- Archive this change with `openspec archive search-saved-subtitles --yes` as the pull request's last commit, point links to openspec/changes/search-saved-subtitles/ at the archived paths, and run the reviewer again on that commit.
- Hand the pull request to the merge desk once CI, the reviewer, the gate and CodeRabbit are done.
