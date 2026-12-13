# Design

## Context

#70 added two tables in `:core:database` ([SubtitlesDao.kt](../../../../core/database/src/main/kotlin/io/github/dewfallapp/core/database/SubtitlesDao.kt)): `video_subtitles`, one row per video with the save's state and the video's details, and `subtitle_lines`, one row per line, whose `id` is an `INTEGER PRIMARY KEY AUTOINCREMENT`, so it is the rowid, and whose `video_id` has a foreign key to `video_subtitles` with `ON DELETE CASCADE`. `save` updates the video's row in place, deletes its old lines and inserts the new ones in one transaction. Lines exist only for a row in state SAVED, and the YouTube layer trims each line's text (docs/architecture.md's "Subtitles", "Reading the file"). #75 will delete `video_subtitles` rows by `saved_at`.

The database is built with `AndroidSQLiteDriver`, so it runs on the phone's own SQLite: 3.22 on Android 10 (API 29), the oldest version Dewfall supports, and 3.50 on Android 17 (API 37), as the version table of Android's [android.database.sqlite](https://developer.android.com/reference/android/database/sqlite/package-summary) package lists. It stays at version 1 until the first public release, so a new table needs no migration. Watch marks live in `watch_state.watched_at`, which is null when a video isn't marked watched.

See proposal.md for why, and specs/transcript-search/spec.md for the behavior.

## Goals / Non-Goals

**Goals:**

- An index that can't drift from `subtitle_lines`, whatever writes or deletes the lines.
- A query builder that can't produce an invalid or surprising match expression from any text a user types.
- A search that stays fast for a heavy user on Android 10.
- A result type that #72 can show without knowing anything about full-text search.

**Non-Goals:**

- Ranking by relevance. The order is by watch time, then time in the video (question 7).
- Word stems, such as "ran" finding "run", and segmenting languages written without spaces. See Risks.
- A Flow that runs the search again when the tables change. #72 searches when the query changes, and a save that lands while the screen is open is rare.
- The "searchable" mark, which stays with #72.

## Decisions

### FTS4 with external content

The index is a Room FTS4 entity, `SubtitleLineFtsEntity`, table `subtitle_lines_fts`, with one column, `text`, and `@Fts4(contentEntity = SubtitleLineEntity::class)`:

```kotlin
@Fts4(
    contentEntity = SubtitleLineEntity::class,
    tokenizer = FtsOptions.TOKENIZER_UNICODE61,
    tokenizerArgs = ["remove_diacritics=1"],
)
@Entity(tableName = "subtitle_lines_fts")
data class SubtitleLineFtsEntity(
    @PrimaryKey @ColumnInfo(name = "rowid") val rowid: Long,
    val text: String,
)
```

With `contentEntity`, the FTS table keeps only the index, not a second copy of the text, and reads the text from `subtitle_lines` when it needs it. Room writes the triggers on `subtitle_lines` that keep the index in step, and drops them during migrations and writes them again afterwards, as the documentation of Room 3's [`Fts4.contentEntity`](https://developer.android.com/reference/kotlin/androidx/room3/Fts4) says. SQLite's [External Content FTS4 Tables](https://www.sqlite.org/fts3.html#_external_content_fts4_tables_) describes the same triggers: before an update or a delete, the line's entry leaves the index, and after an insert or an update, it enters again with the new text. Nothing in Dewfall writes to `subtitle_lines_fts` itself.

**Why FTS4 and not FTS5.** Room 3 has `@Fts5`, but its [documentation](https://developer.android.com/reference/kotlin/androidx/room3/Fts5) warns that FTS5 depends on the driver, and that on Android `BundledSQLiteDriver` supports it. Moving to that driver would add a new dependency that ships a native SQLite library in the APK, next to the platform's. FTS4 is in the platform SQLite of every Android version Dewfall supports, and does all that this change needs. FTS3 was the other choice: it has no external content tables, so it would store every line twice.

**Why no ADR.** The index holds nothing that isn't in `subtitle_lines`. Moving to FTS5 later is a migration that drops the table and rebuilds it from the lines, so the choice isn't hard to reverse. docs/architecture.md records it.

**Staying in step.**

| Write | What the index should see | Shown by |
|---|---|---|
| `save` inserts a video's lines | The after-insert trigger adds each line | DAO test |
| `save` deletes the video's old lines before inserting new ones | The before-delete trigger removes each old line, so a replaced line is never found | DAO test |
| A delete of `video_subtitles` rows, such as #75's | The foreign key's cascade deletes the video's lines, and their entries must leave the index | DAO test on Android 10 and 17 |
| An update of a line's text, which nothing does today | The before-update and after-update triggers swap its entry | DAO test |

SQLite's [foreign keys](https://www.sqlite.org/foreignkeys.html) page says only that foreign key actions are "similar to triggers". Whether SQLite runs the before-delete trigger for each row that a cascade deletes is what the cascade DAO test shows, on Android 10's SQLite and Android 17's. If it doesn't, the fix is a delete of the lines before the row in the same transaction, in SubtitlesDao's delete, and the test shows which is needed before merge. The cascade is the point where #75's delete meets the index, so that test stays whichever pull request merges first. Whichever of #71 and #75 merges second also adds a DAO test that runs #75's delete-by-age query and checks that the deleted video no longer matches a search. #75 merged first, so this change adds it: `deletingOldSubtitlesRemovesThemFromTheIndex` runs `deleteOlderThan` and checks that the older video's lines are gone from the search and from the index.

The index starts empty with the table. Lines saved before this change only exist in debug builds, and a debug build with the old schema can't open the new database without being reinstalled, because the version stays at 1, so no `rebuild` command runs.

### The tokenizer

`unicode61` with `remove_diacritics=1`. SQLite's [tokenizer documentation](https://www.sqlite.org/fts3.html#tokenizer) says it classifies characters by Unicode 6.1, uses Unicode space and punctuation characters to separate tokens, folds case for all of Unicode 6.1, not only ASCII, and with `remove_diacritics=1`, its default, removes accents from Latin letters, so "Café", "cafe" and "CAFE" are the same word. The same page notes the limit of option 1: a letter with more than one accent on one code point, such as U+1ED9 (ộ), keeps them, so "ộ" doesn't match "o". The spec's "accents on Latin letters" holds for single accents; docs/architecture.md states the limit. `remove_diacritics=2`, which handles those letters too, is newer than Android 10's 3.22: [SQLite 3.27.0](https://www.sqlite.org/releaselog/3_27_0.html)'s release log says "Added the remove_diacritics=2 option to FTS3 and FTS5", and FTS4 is part of the FTS3 module. The `simple` tokenizer, Room's default, folds only ASCII case. `porter` adds English stems, which would make search worse for every other language and still not handle "ran" and "run". A DAO test on Android 10 checks that "cafe" finds "Café", so the tokenizer and its argument are proven on the oldest SQLite.

Sound labels are kept in the index, because the index can't skip part of a line's text. The search leaves out a line whose whole text is one bracketed label instead (question 4), with this condition on the content table: `NOT (substr(trim(l.text), 1, 1) = '[' AND instr(trim(l.text), ']') = length(trim(l.text)))`. The layer already trims each line, and `trim` only guards against a line saved some other way. A line such as "[Music] Welcome back" stays a result.

### The query builder

`subtitleMatch(query: String): String?` in `:core:data`, a pure function with JVM tests. It returns null when the query has no letter or digit, and the repository then returns no result without reading the database. Otherwise it builds the expression in these steps:

1. Split the query at white space into words, and keep the first 20.
2. Split each word into parts: runs of characters whose Unicode category is a letter, a number, a mark or private use. Other characters, quotes, minus signs, stars, brackets, apostrophes and hyphens included, only separate parts. Keep only the parts that hold a letter or a digit, so a part of marks alone is dropped. A word with no part left is dropped.
3. Write each word as one quoted phrase of its parts, with a star after the last part when that part has two or more letters or digits. Marks don't count, so an `a` typed with a combining accent gets no star, just like `á` with the accent built in. So the spec's rule that a word of two or more letters or digits matches the start of a word applies to a word's last part; the parts before it match whole, in a row: `light` becomes `"light*"`, `don't` becomes `"don t"`, `well-known` becomes `"well known*"`, `a` becomes `"a"`.
4. Join the phrases with spaces, which FTS4 reads as AND: `"light*" "straightedge*"`.

Every word sits inside double quotes, and no double quote survives step 2, so no word can be read as AND, OR, NOT, NEAR, a minus, a column filter or a parenthesis, in FTS4's standard or enhanced query syntax alike. A star after a token inside a phrase is FTS's prefix mark for that token, as SQLite's [full-text query syntax](https://www.sqlite.org/fts3.html#full_text_index_queries) shows with `"lin* app*"`. Inside a phrase, FTS tokenizes the text again with `unicode61`, so a small difference between step 2's categories and the tokenizer's Unicode 6.1 table only splits a part further, inside the same phrase.

One difference could have left a phrase with no token at all, if SQLite read a letter that Unicode added after 6.1 as a separator. The DAO test shows it doesn't, on Android 10's SQLite 3.22.0 and Android 17's 3.50.6: such a letter, Georgian Mtavruli from Unicode 11, is a word to the tokenizer, so a query of it next to "light" finds the line that holds both and no other, and offsets() covers both words. So the builder needs no list of Unicode versions. The same test pair shows the cost: the tokenizer folds case only for the pairs in its Unicode 6.1 tables, so Greek capitals find small Greek letters, but Mtavruli, which became the capitals of Georgian's Mkhedruli letters only in Unicode 11, doesn't find Mkhedruli, and neither do Cherokee's small letters, from Unicode 8, find its capitals. The spec's case sentence says so; in practice Georgian is written in Mkhedruli alone.

The 20-word limit keeps the expression short. The DAO tests run a 20-word query on Android 10 and 17, which shows that FTS4's expression parser accepts it.

The builder lowercases nothing and changes no accent itself: the tokenizer does both, for the query and the lines alike.

### The DAO query

In a new SubtitleSearchDao, with the FTS entity, in SubtitleSearchDao.kt. It is a DAO of its own, not part of #70's SubtitlesDao, so the fake of SubtitlesDao in RoomSubtitleSavesTest needs no new function, and #75's delete-by-age query in SubtitlesDao.kt touches no line of #71's:

```sql
SELECT l.id, l.video_id, l.start_ms, l.end_ms, l.text,
       offsets(subtitle_lines_fts) AS match_offsets,
       v.title, v.channel_id, v.channel_name, v.duration_ms, v.thumbnails,
       w.watched_at
FROM subtitle_lines_fts
JOIN subtitle_lines l ON l.id = subtitle_lines_fts.rowid
JOIN video_subtitles v ON v.video_id = l.video_id
JOIN watch_state w ON w.video_id = l.video_id
WHERE subtitle_lines_fts MATCH :match
  AND v.state = 'SAVED'
  AND w.watched_at IS NOT NULL
  AND NOT (substr(trim(l.text), 1, 1) = '['
           AND instr(trim(l.text), ']') = length(trim(l.text)))
ORDER BY subtitle_lines_fts.rowid DESC
LIMIT :limit
```

It returns `SubtitleMatchRow`, a plain data class. One query with joins, not a query of lines and a second query of videos with `IN (...)`, so no statement can bind more than Android 10's 999 values.

### The order and the cap

The spec asks for two things: videos newest watched first, which is the order the exported results frame shows ([SubResults-light.dc.html](../../../../docs/design/claude-design/design/SubResults-light.dc.html): "Watched today", "Watched 4 days ago", "Watched last week"), and at most 500 lines, taken from the videos saved most recently when more matched (question 7).

The query picks the lines in rowid order, descending. `id` is `AUTOINCREMENT` and a save inserts all of a video's lines in one transaction, so a video's lines have rowids next to each other, in the order the save inserts them, and a video saved later has larger ones. The save inserts them in the layer's order, which is sorted by start (docs/architecture.md's "Subtitles", "Reading the file"), so a larger rowid within a video is a later or equal start, and the cap keeps a cut video's latest moments. FTS4 can return its rows in rowid order itself, so SQLite needs no sort step for the ORDER BY, and the LIMIT applies to rows in that order. That holds only while the planner keeps `subtitle_lines_fts` in the outer loop, so a DAO test reads `EXPLAIN QUERY PLAN` for the query on Android 10 and 17 and fails if it shows `USE TEMP B-TREE FOR ORDER BY`. The repository then sorts the at most 500 rows it got: videos by `watched_at`, newest first, then by video ID for a tie, and each video's lines by start, then id. Sorting 500 rows in Kotlin costs nothing.

So the order on screen is always watch order, as the frame shows. The only place save order shows is the cap, and that cost passes to #72: when more than 500 lines match, a video watched today whose subtitles were saved weeks ago at download can be left out, and a video that the cap cuts keeps only its latest moments, those with the largest rowids. `hasMore` is the only signal of either, so #72 must show it whenever it is true, for example by asking the user for more words.

Ordering the query itself by `watched_at` was the other choice. It joins every match to `watch_state` and sorts them all before the LIMIT, and a common two-letter prefix, such as "th", can match a third of a heavy user's lines. It could also compute `offsets()` for every match, if SQLite computes the columns before it sorts. That choice wasn't measured, because the rowid order needs neither.

The rowid order saves the sort, and the joins and `offsets()` of rows past the LIMIT. It may not save FTS4's own work to find each term's matching rows, so docs/architecture.md claims nothing about that, and the timing test below measures the whole cost. The watched-only filter runs on rows in rowid order: when most saved videos are unwatched, SQLite reads and drops their matches until it has 500 watched ones or runs out, so the timing test has a case for that too. Room's `@Fts4(order = FtsOptions.Order.DESC)` stores the index for descending rowid queries, and the timing test runs with and without it; the faster stays.

The repository asks for 501 rows and reports `hasMore` when it gets them.

### Where the words matched

`offsets()` gives, for each matched token in a row, the byte offset and byte length of the token in the line's text, in UTF-8 ([offsets function](https://www.sqlite.org/fts3.html#offsets)). `matchRanges(text, offsets)` in `:core:model`, next to the result types, turns them into ranges of the Kotlin string's indices, by walking the text's code points and counting their UTF-8 bytes, so a range never splits a surrogate pair. Ranges are sorted, and overlapping ones merged. A prefix match covers the whole word, such as all of "lighthouse" for "light". A malformed or out-of-range offset is dropped, never thrown. JVM tests cover ASCII, accented letters, a letter outside the Basic Multilingual Plane and a broken offsets string, and a DAO test, which can see `:core:model` but not `:core:data`, runs a line with an accented letter and one outside the Basic Multilingual Plane through SQLite and `matchRanges` end to end.

### The models and the repository

In `:core:model`, `SubtitleSearch.kt`:

```kotlin
data class SubtitleSearchResults(val videos: List<SubtitleSearchVideo>, val hasMore: Boolean)

data class SubtitleSearchVideo(
    val videoId: VideoId,
    val title: String?,
    val channelId: ChannelId?,
    val channelName: String?,
    val duration: Duration?,
    val thumbnails: List<Thumbnail>,
    val watchedAt: Instant,
    val moments: List<SubtitleMoment>,
)

data class SubtitleMoment(
    /** The line's ID among the saved lines, so #74 can find the lines around it. */
    val lineId: Long,
    val start: Duration,
    val end: Duration,
    val text: String,
    val matches: List<IntRange>,
)
```

In `:core:data`'s subtitles package, `SubtitleSearch` with `suspend fun search(query: String): SubtitleSearchResults`, and `RoomSubtitleSearch`, bound with Hilt in SubtitlesModule. It builds the match, calls the DAO, groups the rows by video, sorts them as "The order and the cap" says, and maps them. It throws when the database fails, and #72's ViewModel decides what to show. SQLite's error message for a malformed MATCH can hold the expression, which is the user's query; the builder makes that error impossible, but #72 must still catch the repository's exceptions and never log their message, as ADR 0007 says of user data. Room runs the query on its own context, so the call is main-safe. It logs nothing on success, and never the query, as ADR 0007 says.

### Speed

`SubtitleSearchTimingTest` in core/database/src/androidTest, skipped unless the instrumentation argument `searchTiming` is `true`, like InboxQueryTimingTest. Its data stands for a heavy user who keeps subtitles forever, as Dewfall keeps them today: 500 videos with saved subtitles of 1,000 lines each, 500,000 lines in all. Tears of Steel's auto-generated track has 97 lines in its 12 minutes (docs/architecture.md's "Subtitles"), about 8 a minute, so 1,000 lines is about two hours of speech, and the data is about 1,000 hours, two hours a day for over a year. The lines come from a fixed list of common English words with a fixed seed.

Two cases, each run once to warm up, then 5 times for each of "th", "light" and "light straightedge":

1. All 500 videos marked watched.
2. Only 50 of the 500 marked watched, the oldest saved ones, so the query reads past the matches of 450 unwatched videos first.

It fails when a median is 250 ms or more. It runs on the Android 10 emulator before the pull request, with and without `order = DESC`, and docs/testing.md gets its command and its medians. On December 13, 2026, every median was under 250 ms, the slowest "th" with 50 of 500 watched at 187 ms, and `order = DESC` gave the same numbers in two runs each, so the index keeps the default order. If the bound fails, the first fix is FTS4's `prefix=2,3` option, which indexes two- and three-letter prefixes at the cost of a larger index; if that isn't enough, building stops and the numbers go to the coordinating session and the maintainer check before any other approach.

### Tests

- DAO tests in `SubtitleSearchDaoTest`, on the emulator with Android 10's and Android 17's SQLite: each scenario of the spec that the query decides, "cafe" finding "Café", each row of the "Staying in step" table, the cascade from a `video_subtitles` delete included, a query with a letter newer than Unicode 6.1, a case pair newer than Unicode 6.1, a 20-word query, offsets of a non-ASCII line, and the query plan with no temporary B-tree for the ORDER BY.
- JVM tests of `subtitleMatch` in `:core:data`, and of `matchRanges` in `:core:model`.
- JVM tests of `RoomSubtitleSearch` with a fake DAO: a null match reads nothing, the limit asked is 501, `hasMore` at 500 and 501 rows, videos by watch time whatever their row order, lines by start then id, every column mapped, and a database failure thrown on.

### The pull request

One pull request, about 1,300 changed lines with the schema file and tests, which closes #71 and archives this change as its last commit.

## Risks / Trade-offs

- [Languages written without spaces, such as Japanese, Chinese and Thai, aren't split into words by `unicode61`, so a line is one long token, and a query finds it only by the line's start] → Known limit, recorded in docs/architecture.md. The `icu` tokenizer would split them, but it needs a locale per table, and Room's [`FtsOptions.TOKENIZER_ICU`](https://developer.android.com/reference/kotlin/androidx/room3/FtsOptions) says it isn't available in certain Android builds. A later issue can revisit it.
- [Prefix matching makes short words noisy: "art" finds "article"] → The cap and #72's highlighting keep it readable. One-letter words match whole words only.
- [When more than 500 lines match, the cap keeps the newest saved videos' lines, so a video downloaded long ago and watched today can be left out, and the cut video keeps only its latest moments] → `hasMore` is the only signal, and #72 must show it whenever it is true, for example by asking for more words (question 7's condition). The order of what is shown is always watch order.
- [Room's triggers are dropped during migrations and written again afterwards] → No migration exists before the first public release. From then on, a migration that writes lines must keep the index right, as Room's documentation of `contentEntity` warns, and docs/architecture.md says so.

## Migration Plan

None. The database stays at version 1, and the schema file under core/database/schemas/ changes with the new table and its triggers.
