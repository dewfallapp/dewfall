# Design

## Context

#310 (PR #328) records the wait for space in a one-row table, `space_wait` (`id` always 1, `notified`), plus each download's `space_wait_bytes`. SQL decides whether the wait holds (`SPACE_WAIT_HOLDS`). A raised limit, from Settings (StorageLimitRepository's `set`) or from an import (FileUserDataRepository's `importNow`), calls `DownloadDao.endSpaceWait()` once and logs a failure. SpaceWaitNotice posts the notification, then marks the row notified; after a failed mark it remembers only that it posted.

#331 lists three windows where a write meant for one wait lands on the next. #340 asks that a failed end after a raise be tried again without another raise.

## Goals / Non-Goals

Goals: tell one wait from the next; end a wait after a raise even when the first write fails; keep the rows, the banner and the notification in step.

Non-goals: updating the notification while it shows (#337, its own change); the check before finish (#332).

## Decisions

### The wait's number: an AUTOINCREMENT key

`space_wait.id` becomes `INTEGER PRIMARY KEY AUTOINCREMENT` (Room 3's `@PrimaryKey(autoGenerate = true)`, whose `algorithm` defaults to AUTOINCREMENT). With AUTOINCREMENT, SQLite gives a new row an ID "at least one larger than the largest ROWID that has ever before existed" in the table (sqlite.org/autoinc.html), so a wait's ID is never given again after it ends. A `started_at` time was the other choice; two waits in the same millisecond, as tests with a fixed clock make, would share it.

The table still holds at most one row. The only insert is in DownloadQueueDao's `waitForSpace` transaction, after it found no row, and SQLite lets one writer run at a time (sqlite.org/wal.html, sqlite.org/lockingv3.html), so two such transactions can't both find none.

The database stays at version 1, as AGENTS.md's Room rule allows before the first public release. The schema file's `createSql` must show `AUTOINCREMENT`; without it SQLite would give the next row max(rowid) + 1, which is 1 again once the only row is deleted, and the DAO test that two waits get different IDs fails. A constant UNIQUE column to hold the one-row rule in the schema was left out: the one insert and the one-writer rule already hold it, and the column would add a schema field that nothing reads.

### The limit a wait met: `limit_bytes`

A new nullable column, `limit_bytes`: the highest storage limit, in bytes, that a try of the app's met during the wait. Null while every try met a limit that couldn't be read.

The try records the limit that its budget compared, not one read afterwards. A budget made while the space in use can't be read still reports the limit, when the limit itself can be read, so only unreadable settings leave `limit_bytes` null. SpaceBudget becomes an interface with `left()` and `limitRead()`, the limit its last `left()` compared, with no default, so every budget names it. LimitedDownloadSpace's budget sets it in `left()`. VideoDownloader passes it from each of its three budget stops through DownloadOutcomes and DownloadQueue to `waitForSpace`. A limit read after the stop could be one the user raised in between, and the raise would then never end that wait.

Why the highest: a raise above the wait's limit ends the wait (below), so while the wait goes on, every limit its tries met is at or under the first, except a readable one after a wait that began unreadable. `waitForSpace` records the try's limit when the stored one is null.

### Over by the limit

A wait is over by the limit when the limit for downloads can be read, `limit_bytes` isn't null, and the limit is above it. There is no room under a limit no higher than the one the downloads met, since their bytes only grew during the wait, so such a raise leaves the wait; the old code ended it, and the next try began a new wait and posted "Downloads paused" again.

The rule lives where an existing wait's fate is decided:

- RoomDownloadsRepository's `spaceWaitState()`, which already reads the limit while the SQL says the wait holds, sets `holds` to false for a wait over by the limit. The rows' `waitHolds` reads the same flow, so the rows, the banner, the storage card and the notice agree.
- RoomSpaceWaitRecord's `endIfOver(waitId)` reads the limit for downloads and calls `DownloadDao.endSpaceWaitIfOver(id, limitBytes)`, one transaction that ends the wait when its row is still the wait `id` and the SQL says it no longer holds or it is over by that limit. So a wait that began after the limit was read, such as one that met a lower limit, goes on (from CodeRabbit's review of the pull request).
- DownloadQueueDao's `waitForSpace` ends an old wait that the SQL says no longer holds, or whose `limit_bytes` is under the limit this try met, before it inserts. So a try at a raised limit that still finds no room begins a new wait, unnotified, and its notification posts, instead of joining one already notified.

AppDownloadDao's `queueForApp` and the other transactions keep the SQL rule alone: none of them can make a wait over by the limit hold again, and the notice ends it.

### Ending after a raise

StorageLimitRepository's `set` and the import call `DownloadDao.endSpaceWaitUnder(limitBytes)` after a higher limit is saved: one transaction that ends the wait only when its `limit_bytes` is null or under the new limit. A wait that a try recorded under the raised limit after the settings write goes on (#331's first window). A wait whose downloads met no readable limit ends on any raise, as before.

When that write fails, both log "Wait for space not ended", as now. The stored limit is then above the wait's, so `spaceWaitState()` gives a row that exists and doesn't hold. SpaceWaitNotice takes the notification away and calls `endIfOver()`. A failure there throws out of its collector, which logs and reads again after 30 seconds, as since #310, and each start of the process reads again. No second raise is needed on either path.

The import's change is the one call and its KDoc. FileUserDataRepository is a file the Settings session (#344, #308) also works in, so the coordinating session hears of the edit first.

### The notification's mark

SpaceWaitRow and SpaceWaitState carry the wait's ID. `markNotified(waitId)` runs `UPDATE space_wait SET notified = 1 WHERE id = :id`, so a late mark changes no new wait (#331's second window). SpaceWaitNotice's `postedUnrecorded` becomes `postedFor`, the ID of the wait it posted for and couldn't mark: it posts unless `postedFor` is this wait's ID, then marks this ID. A new wait during the 30 seconds after a failed mark gets its own post (#331's third window).

### Logging

No new log line. The storage limit is user data under ADR 0007, so no line holds `limit_bytes`; none holds the wait's ID either.

## Risks / Trade-offs

- A wait whose downloads met no readable limit isn't tried again after a failed end, because nothing on the phone tells that a raise happened. It needs the settings themselves (not only the space in use) to be unreadable for every try of the wait, a raise that the same settings saved, then a database error; it ends by the other events, as before #331. This is the one exception to #340's "retried without another raise, on both paths".
- A raise to a limit no higher than the one met no longer ends the wait. The user sees "Waiting for space" stay; the Downloads screen's card shows the limit now chosen, and the notification's limit stays as posted until #337.
- A wait over by the limit whose end keeps failing holds again if the user lowers the limit back to or under the one it met before the end succeeds. It is still marked notified, so the rows and the banner come back with no notification. It needs a failing database and a raise undone within the 30 seconds between tries.
- `holds` now needs the limit, so while the SQL says the wait holds, the rows' Flow also reads the space in use and the limit. It already did for the banner, and nothing reads them while no wait holds.

## Migration Plan

No migration: the database stays at version 1, as AGENTS.md allows before the first public release. A phone that ran an older build can't open the database after installing this one, because Room finds a different schema under the same version number, so clear the app's data after installing it, as docs/architecture.md's "Schema changes" says. No public release exists, so no user has such a database. The pull request says that the schema changed.

## The pull request

One pull request, which closes #331 and #340 and archives this change as its last commit.
