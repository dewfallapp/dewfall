# Design

## Context

See proposal.md for why. What exists today:

- `SubtitlesRemoteDataSource` in `:core:youtube` lists a video's tracks (`subtitleTracks(videoId)`) and reads a track's lines (`subtitleLines(track)`). Listing fetches the video's page, the same five requests as video details, but it isn't one of the calls that share a page, so it always fetches. A track's link expires after about 7 hours, and reading an expired one fails with UNAVAILABLE, which means "list the tracks again". docs/architecture.md#subtitles has the facts.
- `SubtitleTrack` and `SubtitleLine` live in `:core:model`. A line's text is plain, may hold line breaks, and is never empty.
- Every watch mark goes through `RoomWatchStateRepository.markWatched`: playback's in WatchProgress (`:core:playback`) and the video screen's chip in PlayerViewModel. An import writes watch states through UserDataDao, not through the repository.
- Every finished download goes through `VideoDownloader.finish` in `:core:download`, the user's runs and the app's alike, which saves the thumbnail and then marks the row DOWNLOADED.
- The overnight work (`overnightRun` in OvernightWork.kt) runs the check, cleanup and the app's downloads, while the phone charges on an unmetered network.
- `videos` rows exist only for subscribed channels' uploads, and cleanup deletes `downloads` rows, so neither holds every watched video's details.
- The database stays at version 1 until the first public release: a schema change needs no migration.

## Goals / Non-Goals

**Goals:**

- Tables that #71 can index with Room's FTS and #75 can delete by age with one statement.
- One place that decides and records every save, used by the watch mark, the download and the overnight work.
- Never hold up a watch mark or a download, and never fail one.

**Non-Goals:**

- The search index, the search screens, the text view, the setting and the "searchable" mark (#71 to #75).
- Sharing the video page between subtitle listing and the other calls. It would change the YouTube layer's page rules for one saved request at the 90 percent mark; a later issue can take it if the requests matter.
- Fetching subtitles for videos an import marks watched (question 7).

## Decisions

### Two tables

`video_subtitles`, one row per video that Dewfall tried to save:

| Column | Type | What it holds |
|---|---|---|
| `video_id` | TEXT, primary key | The video's ID |
| `state` | TEXT | `SAVED`, `NONE` (no track, or a track with no line), `UNAVAILABLE`, or `WAITING` |
| `language_tag` | TEXT, null | The saved track's BCP 47 tag, null unless SAVED |
| `auto_generated` | INTEGER, null | Whether the saved track was auto-generated, null unless SAVED |
| `title`, `channel_id`, `channel_name` | TEXT, null | The video's details, null unless SAVED |
| `duration_ms` | INTEGER, null | The length, null when unknown |
| `thumbnails` | TEXT, not null | The thumbnail links, through DatabaseConverters, as `videos` keeps them; an empty list by default |
| `saved_at` | INTEGER, null | When the lines were saved, null unless SAVED. #75 deletes by it |
| `tries` | INTEGER | Failed tries since the last watch mark or finished download |
| `tried_at` | INTEGER, null | When the last try ended, null before the first |

`subtitle_lines`, one row per line:

| Column | Type | What it holds |
|---|---|---|
| `id` | INTEGER, primary key, autoincrement | The rowid that an FTS4 table with `contentEntity` needs |
| `video_id` | TEXT | Foreign key to `video_subtitles.video_id`, ON DELETE CASCADE |
| `start_ms`, `end_ms` | INTEGER | The line's times |
| `text` | TEXT | The line's text, as the layer reads it |

An index on `subtitle_lines(video_id, start_ms)` serves reading a video's lines in order, for #74, and the cascade's lookup. Lines are read in order of `start_ms`, then `id`, so lines that start together keep the file's order, as the layer gives them (docs/architecture.md#subtitles).

Why two tables: #71 indexes `text` with `@Fts4(contentEntity = SubtitleLineEntity::class)`, which needs a content table whose rowid is an integer key, and a match then joins one row per video for the results. #75 deletes `video_subtitles` rows by `saved_at`, and the foreign key deletes their lines, and Room's FTS triggers their index entries. A single table of lines with the video's columns repeated on each was the alternative: it repeats the details hundreds of times per video and makes "has no subtitles" a missing row, which can't hold the tries.

Room turns on SQLite's foreign keys when an entity declares one; this is the database's first. The DAO tests check the cascade on Android 10's SQLite 3.22.

Keeping the video's details (question 4) takes them from the download's row, then the `videos` row, and only when neither exists from VideoDetailsRepository, which fetches the page a second time. Passing the details from each caller was the alternative: playback's WatchProgress knows only the ID, so it would change the player's interfaces for one copy.

### SubtitlesDao

In `:core:database`, main-safe like the other DAOs:

- `state(videoId)`: the row, or null.
- `want(videoId)`: in one transaction, inserts a WAITING row with no tries if none exists, or sets a row that isn't SAVED to WAITING with `tries = 0`; returns whether the video still needs a save.
- `save(row, lines)`: in one transaction, updates the row in place to the SAVED one, with `@Update`, which `want` made sure exists, and fails when it is missing, then deletes the video's lines and inserts the new ones, in the layer's order. Never a REPLACE or an UPSERT of the row: a REPLACE deletes the old row first, and the foreign key's cascade would then delete the lines just inserted ([SQLite's ON CONFLICT](https://sqlite.org/lang_conflict.html), [foreign key actions](https://sqlite.org/foreignkeys.html#fk_actions)), and SQL's own UPSERT syntax needs SQLite 3.24, newer than Android 10's 3.22. All lines or none land.
- `lines(videoId)`: the video's lines in order of `start_ms`, then `id`, for the tests now and #74 later.
- `setNone`, `setUnavailable`, `failed(videoId, now)` (WAITING, `tries + 1`, `tried_at = now`).
- `waiting(maxTries)`: the IDs of WAITING rows with `tries < maxTries`, ordered by `tried_at` with nulls first, then `video_id`.

`setNone`, `setUnavailable` and `failed` update only a row that isn't SAVED, so a slow failed try can't undo a save that landed.

### SubtitleSaves

An interface in `:core:data`, `subtitles/`, with `RoomSubtitleSaves`:

- `afterWatched(videoId)`: suspends until `want` is written, then launches the try in `@ApplicationScope` and returns. RoomWatchStateRepository calls it inside the same `@ApplicationScope` block as its mark, after the mark lands, so the WAITING row exists before `markWatched` returns, and a process that ends right after still leaves it for the overnight work. A `want` that throws is caught and logged, and never reaches the mark.
- `afterDownload(videoId)`: suspends until the try ends: `want`, then a try. VideoDownloader calls it in `finish`, after `queue.finish`, so the row is DOWNLOADED first and the save runs inside the job, which keeps the process alive. Anything but a cancellation is caught there; a cancellation, such as a stop or the user removing the download, leaves the row WAITING.
- `retryWaiting()`: the overnight step. Tries each of `waiting(6)` in order, and stops at the first try that ends with NETWORK, BLOCKED or BROKEN.

The app's `@ApplicationScope` has no exception handler, so the launched body catches everything but a cancellation, and logs it: a throwing `failed`, `setNone` or `state`, or Room's IllegalStateException on a closed database, never crashes the app.

One Mutex runs every try one at a time in the process, and a try reads the row first and skips a SAVED one, so a watch mark and a finished download of the same video save once.

A try:

1. Read the details: the download's summary, the `videos` row, or `videoDetails(videoId)`.
2. `subtitleTracks(videoId)`. An empty list is NONE.
3. Pick the track with `pickTrack(tracks, phoneLanguages)`, a pure function with its own tests.
4. `subtitleLines(track)`. UNAVAILABLE here means the link no longer works: list the tracks and pick again once, then read again. An empty list is NONE.
5. `save(...)`.

Outcomes by the layer's category: PRIVATE, AGE_RESTRICTED, COUNTRY_BLOCKED, MEMBERS_OR_PAID, CHANNEL_CLOSED, and UNAVAILABLE from the details or the tracks, are UNAVAILABLE. NETWORK, BLOCKED and BROKEN are `failed`, and so is an exception from the database, which is logged. The phone's languages come from `LocaleList.getDefault()` through a small `PhoneLanguages` interface, so tests pass their own.

### The track order

Question 3. The spoken language comes from the auto-generated track, because YouTube generates it from the video's own speech and the layer drops the ones made from dubbed audio. A written track beats an auto-generated one in the same language, because a person checked it. A written track in the phone's language comes next, because that is the language the user reads and will search in. Saving every track was the alternative: a video can have 20 written translations, which would multiply the storage and give #71 duplicate matches in every language.

### The overnight step

`overnightRun` gains a step after `runDownloads`, wrapped like `runCleanup`: a failure is logged and the run goes on to settle its tries. It doesn't count toward the overnight work's tries or change `NextTry`. A stop while it runs is thrown on, as for the downloads. The step runs on every overnight run, so a night with several runs may try a save more than once; the 6-try limit bounds it.

### Mobile data and the background rule

Question 6. AGENTS.md lets the app start background work by itself only on unmetered networks while charging. The save on watch isn't scheduled work: it runs in the app's process at the moment the user's watching marks the video, as "Right away" cleanup runs when the player lets go. It still uses the network outside those conditions, so AGENTS.md's architecture rule gets a dated note, like cleanup's, and ADR 0012 a dated note on the overnight step. A WorkManager job with a CONNECTED constraint for each save was the alternative: it would retry on mobile data in the background, which the rule doesn't allow.

### Logging

Tag "Subtitles". Lines name only the outcome, as a state, and counts, such as the number of lines saved or of waiting saves tried. Never the text, the ID, the details, the language or the link, as ADR 0007 says.

### The pull requests

Three, each with one concern and its own tests:

1. **The tables.** The two entities, SubtitlesDao, the schema file, DAO tests in core/database/src/androidTest, and docs/architecture.md's database tables. "Part of #70".
2. **The save on watch.** SubtitleSaves with `afterWatched` and the try, `pickTrack`, PhoneLanguages, Hilt bindings, the call in RoomWatchStateRepository, JVM tests with fakes of the layer and the DAO, docs/architecture.md's section on saving subtitles, AGENTS.md's note, PRIVACY.md's sentence on the save on watch, FakeYouTubeModule's comment, and its hand check. "Part of #70".
3. **The download and the overnight work.** `afterDownload` in VideoDownloader, `retryWaiting` and the overnight step, tests in core/download, ADR 0012's note, PRIVACY.md's sentence on the save after a download and the overnight tries, the hand check, and the archive of this change as the last commit. Closes #70.

## Risks / Trade-offs

- [The watch save fetches the video's page again, on mobile data too, near the end of the video] → It follows the user's watching, once per video, and a video saved at download sends nothing. Sharing the page is a possible later issue.
- [YouTube's bot check during a night of retries] → The step stops at the first BLOCKED, and each save has 6 tries.
- [The phone's language list changes after a save] → The saved track stays; no video is fetched twice. #75 or a later issue can re-save if users ask.
- [Storage grows with every downloaded video, watched or not] → A track is tens of kilobytes of text for an hour; #75 adds the age limit.
- [A first foreign key in the database] → The DAO tests check the cascade on Android 10; Room declares the pragma.

## Migration Plan

None: the database stays at version 1 before the first public release, so the new tables arrive with the schema file. Rolling back removes them the same way.
