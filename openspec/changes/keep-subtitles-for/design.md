# Design

## Context

See proposal.md for why. What exists today:

- `video_subtitles` holds one row per video that Dewfall wanted to save the subtitles of, with `state` (SAVED, NONE, UNAVAILABLE, WAITING), `saved_at` (set only when SAVED), `tries` and `tried_at`. `subtitle_lines` holds the lines, with a foreign key to `video_subtitles` that deletes them with ON DELETE CASCADE. #70 added `saved_at` with the comment "A later setting deletes by it". Nothing reads `saved_at` today: the overnight retry orders by `tried_at`, and the "already saved" check reads `state`.
- `SubtitlesDao.want` inserts a WAITING row when none exists, and resets a row that isn't SAVED to WAITING with no tries. So a video whose row is gone is saved again on its next watch mark or finished download, with no other change. Playback marks a video watched each time it crosses 90 percent, also when it was already watched (`WatchProgress`), so watching a deleted video again saves it again.
- #71 runs in parallel and adds a full-text index over `subtitle_lines`, which it keeps in step with the table, cascade deletes included. This change deletes only through the tables, never in the index.
- The other settings live in the settings store (ADR 0013): `storage_limit_gb`, `delete_watched` and `clear_unwatched`, read through `StorageLimitRepository` and `CleanupSettingsRepository`, each with a Flow for screens, which shows the default while the store can't be read, and a nullable Flow for the background work, which is null then. An import writes the file's settings in one edit of the store, under `CleanupSettingsWrites` and `CleanupLock`.
- The overnight run, `overnightRun` in `:core:download`, records the night, runs the check, runs cleanup, runs the app's own downloads, then retries waiting subtitle saves.
- The export file is version 1 (ADR 0014), and every change to it, an added key included, raises the version. No public release has written a file yet.

## Goals / Non-Goals

**Goals:**

- The setting, its store, its row and dialog, and its place in the export file.
- An overnight step that deletes what the setting makes old, in one transaction, with nothing deleted when the setting can't be read.

**Non-Goals:**

- Hiding old subtitles from search before the night deletes them. #72 shows what the tables hold.
- Deleting at once when the user shortens the choice (question 3).
- Refreshing a saved video's age when it is watched again (question 2).
- Any table or schema change. #71 owns the schema.

## Decisions

### Question 1: the choices, their lengths and the picker

Recommended: "3 months", "6 months", "1 year" and "Forever", in a dialog like the storage limit's.

- The brief asks for "the last few months" besides the default "Forever". Three choices keep the dialog short, and 1 year covers a user who wants a long but finite history. 1 month is left out: it would delete what the user watched only weeks ago, which is too short for searching past watching.
- The design draws the row as a title, a line of text and a value at the end, like "Storage limit", not as the Cleanup card's radio group, so it opens a dialog like the storage limit's, in ascending order like that one, with "Forever" last.
- Lengths are fixed days, 90, 180 and 365, not calendar months. They need no time zone or calendar, so the cutoff is one subtraction from the run's start, and a few days' difference from a calendar month doesn't matter for this choice. The cutoff counts from the run's start, the same instant for the whole run.
- The words "3 months", "6 months" and "1 year" each come from a plural resource, months or years, with the number formatted in the phone's locale, as the storage limit's "10 GB" is.
- The dialog has no extra line, such as "Older subtitles are deleted overnight". The storage limit's dialog has none, the row's title already says "Keep", and the deletion waits for the night, so a wrong tap can be undone.

Alternatives: radio buttons in the card, like "Delete watched videos" (the design doesn't draw it that way); 1, 3, 6 and 12 months (four plus Forever makes a longer dialog for little gain); calendar months (needs the phone's time zone, for no visible gain).

### Question 2: what the age counts from

Recommended: the time of saving, `saved_at`.

- It is on the row itself, so the delete is one query on one table, with no join on `watch_state`, whose rows the user can change (marking unwatched clears `watched_at`, and an import may move it).
- It covers every saved video the same way: a video saved when its download finished, and never watched, has no watch time at all.
- It matches the words "Keep subtitles for 3 months": kept for 3 months from when they were kept.
- Watching a saved video again doesn't refresh its time, because #70's save on watch sends nothing for a saved video, and refreshing would mean changing `want`, which #70 owns. Once deleted, a new watch saves it again with a new time, so a video the user keeps coming back to is searchable again after its next watch.

Alternatives: the watch time (missing for downloaded-only videos, changed by unwatch and import); the later of the save and the last watch (a join, and a change to #70's rules); the video's publish time (a two-year-old video watched yesterday would be deleted at once, the opposite of what the roadmap asks).

### Question 3: when old subtitles are deleted

Recommended: only in the overnight work, right after its cleanup of downloads and before its downloads.

- The overnight work already holds every deletion that runs by itself, so this needs no new scheduled work and adds no rule outside the overnight conditions. AGENTS.md's background rule doesn't bend, and no dated note is needed.
- A shorter choice deletes nothing at once, so a mis-tap of "3 months" can be taken back before the night. Deleted subtitles come back only by watching each video again, so the delay protects the user.
- It sits next to cleanup, not after the downloads, so a run that YouTube blocks or that ends for its lost job still deletes, because the step sends nothing. A failure is logged and changes nothing else, as cleanup's does.
- It runs in every overnight run, a night's later runs too. Each run counts its cutoff from its own start, unlike cleanup, which counts from the night's first run, so a later run of the same night may delete rows a few hours newer than the first did; against 90 days and more that doesn't matter. The query costs one scan of `video_subtitles`, which has no index on the times and holds one row per watched or downloaded video, thousands at most.

Alternatives: at once when the choice gets shorter (simple for the user to understand, but a mis-tap deletes months of subtitles for good, and it adds a second path, outside the overnight conditions, which the "Right away" cleanup note shows needs its own accepted bend); both (the cost of each).

### Question 4: what is deleted

Recommended: the whole row, with its lines through the foreign key's cascade, and the rows without subtitles by the same cutoff.

- One query in `SubtitlesDao`, which the brief allows:
  `DELETE FROM video_subtitles WHERE (state = 'SAVED' AND saved_at < :cutoff) OR (state IN ('NONE', 'UNAVAILABLE') AND tried_at < :cutoff) OR (state = 'WAITING' AND tries >= :maxTries AND tried_at < :cutoff)`, with `maxTries` set to `SAVE_TRIES`, 6. It returns the count of rows deleted, for the log.
- One DELETE statement is atomic in SQLite, so each video keeps all of its lines or none, and a stop can't leave a half-deleted video. The cascade deletes the lines in the same statement, and #71's index follows the lines.
- A NONE or UNAVAILABLE row holds no words, but it names a video the user watched or downloaded, so it goes under the same choice. Deleting it changes no behavior: a new watch mark tries such a video again anyway.
- A WAITING row whose tries ran out is never tried again by itself, so it is like a NONE row; it goes too. A WAITING row with tries left stays whatever its age, because it is a save still to be done, and its `tried_at` can be old only when the overnight work hasn't run for months, in which case it hasn't deleted anything either.
- The cutoff is compared with `tried_at` for a row that isn't saved, because `saved_at` is null there. A WAITING row that was never tried has no `tried_at` and so is never deleted.
- Races: a watch mark's `want` resets a row to WAITING with no tries in its own transaction, so a row that is being saved again matches none of the three conditions. SQLite runs the two writes one after the other, never interleaved.

Alternatives: delete only the lines and keep the row as a mark (a re-watch would then never make the video searchable again, and the row still names the video); delete only SAVED rows (the records without subtitles would name watched videos forever, against the user's choice).

### Question 5: watching a deleted video again

Recommended: it counts as a video whose subtitles aren't saved, so a watch mark or a finished download saves them again, with a new time. This needs no code: `want` inserts a new row. The transcript-search spec says so in a requirement, so #76's tests cover it.

### Question 6: the export file

Recommended: yes, the file carries the choice, under a new key, and the version goes to 2.

- The file's `settings` object gains `"keepSubtitles"`, one of `"three_months"`, `"six_months"`, `"one_year"` and `"forever"`, names of their own mapped by a table, as ADR 0014 asks.
- `ExportFormat.VERSION` becomes 2. The reader keeps a strict reader for version 1, the current `FileV1`, and adds `FileV2`. A version 1 file maps to the same data with no subtitle choice, and its import leaves the phone's choice as it is. ADR 0014 allows dropping version 1, because only nightly builds wrote it, but keeping it costs one class and spares a nightly user an unreadable file.
- The import writes the choice in the same edit of the store as the other three settings, under the same locks, so it lands with them. That widens the exception that ADR 0013's note of December 8, 2026 records, from three settings of two repositories to four settings of three, so ADR 0013 gets a dated note, and `CleanupSettingsWrites`' KDoc names the subtitle setting.
- The export reads the choice with the background work's nullable read, so an export never writes a default it didn't read, as it does for the other settings today.
- ADR 0014's decision doesn't change; its format example gains the key, with a dated note.

Alternative: leave it out (the choice is about data the file doesn't carry, but it is still the user's choice, and leaving it out would make a new phone forget it, unlike every other setting).

### The code's shape

- `:core:model`: `SubtitleRetention` with `THREE_MONTHS`, `SIX_MONTHS`, `ONE_YEAR` and `FOREVER`, each with its length as a `Duration`, null for FOREVER, and `DEFAULT = FOREVER`.
- `:core:data`: `SubtitleRetentionRepository` with `retention: Flow<SubtitleRetention>` for the screen, `retentionForDeletion: Flow<SubtitleRetention?>` for the step, and `setRetention`, in the settings store under `keep_subtitles`, with fixed stored names, built like `DataStoreCleanupSettingsRepository`, writes under `CleanupSettingsWrites` so an import's write is ordered with them. `OldSubtitles.deleteOld(runStart): Int` reads the nullable Flow's first value, does nothing for null or FOREVER, and otherwise calls the DAO with `runStart - length`.
- `:core:download`: `overnightRun` calls the step after `runCleanup`, in its own try that rethrows only a cancel and logs the count or the failure.
- `:feature:settings-logic`: `SettingsState` gains `retention: SubtitleRetention?` and `choosingRetention: Boolean`; intents `RetentionRead`, `OpenRetention`, `CloseRetention` and `ChooseRetention`, which mirror the storage limit's. The ViewModel saves a choice only once the setting is read.
- `:feature:settings-ui`: a `SubtitlesCard` and its dialog, built like the storage limit's row and dialog, between `CleanupCard` and `DataCard`.

## Risks / Trade-offs

- [Search shows subtitles that are already older than the choice until the night deletes them] → The spec says the night deletes them, and the Settings row promises only how long they are kept. #72 may filter if it wants; nothing here stops it.
- [A phone that never charges on Wi-Fi never deletes] → The same holds for cleanup of downloads, which the user already knows runs overnight. The choice is still saved, and the first overnight run catches up.
- [A video watched again often still loses its subtitles at its age] → They come back on its next watch. Question 2 explains why the age doesn't refresh.
- [#71 changes how the index follows `subtitle_lines`] → The delete goes through `video_subtitles` and the cascade only. If #71 merges first, this change's DAO test also checks that a deleted video no longer matches a search; if this merges first, #71's own cascade test covers it.
- [The export's version 2 makes files from this build unreadable by older nightly builds] → Those builds already refuse a newer version with the "newer version" message, as the data-export spec says.

- [The phone's date set far ahead makes one night delete every saved video's subtitles under a finite choice, since both `saved_at` and the run's start come from the phone's clock] → Accepted, as cleanup accepts it for downloads. The step can't tell a wrong clock from a user who watched nothing for months. Subtitles come back when each video is watched again, except for videos gone from YouTube.
- [An import of a file whose choice is shorter than the phone's makes the next night delete subtitles] → The import itself still removes nothing, as its dialog says; the next overnight run follows the saved choice, as it would after the user chose it in Settings. The data-export delta's "The import saves the file's time for subtitles" says so.

- [The user changes the choice while a night's step runs] → That run may still use the choice it read a moment before; the next run follows the new one. A longer choice made during the step can't save what the step already deleted, but the step runs only while the phone charges at night.

## Migration Plan

No database migration: no table or column changes. The settings store gains one key, missing until the user chooses, which reads as "Forever", so nothing is deleted on update. Rollback is reverting the pull requests; a stored `keep_subtitles` key is then ignored.
