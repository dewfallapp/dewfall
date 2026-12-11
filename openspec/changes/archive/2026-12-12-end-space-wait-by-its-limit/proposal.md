# Proposal

## Why

The wait for space (#310, PR #328) is one row in `space_wait`, with `id` always 1, so a write meant for one wait can't tell it from the next. Three short windows follow (#331): a raised limit that erases a wait recorded just after it, and two ways that the "Downloads paused" notification's mark lands on a later wait, which then never shows its notification. A raised limit also ends the wait with one database write, and when that write fails nothing tries again (#340): the notification and "Waiting for space" stay until another download event, on the Settings path and on the import path (#68).

## What Changes

- **Each wait has its own number.** `space_wait` keeps an ID that SQLite never gives twice, so the notification's mark lands only on the wait it was posted for, and a mark that failed never covers the next wait.
- **Each wait keeps the limit its downloads met.** When a download of the app's meets the limit, the wait records that limit, the highest of them while the wait goes on. While the settings can't be read, a try meets no readable limit, and the wait records none.
- **A higher limit ends the wait only when it is above that limit.** A raise to a limit no higher than the one the downloads met leaves the wait, since there is no room under it either; so no new "Downloads paused" for the same lack of room. A wait whose downloads met no readable limit still ends on any raise, as today.
- **Ending it is tried again.** While the limit for downloads is above the one the wait recorded, the wait counts as over: the rows, the banner and the notification stop saying the downloads wait, and the app ends the wait's record, and tries again every 30 seconds and at each start of the app while that fails. No second raise is needed, after Settings or after an import. A wait whose downloads met no readable limit isn't tried again this way, because nothing on the phone tells that a raise happened; it ends by the other events, as today.
- **A try at a raised limit that still finds no room begins a new wait**, whose notification shows.
- What the app keeps on the phone about a wait gains the wait's number and the limit its downloads met. Neither is logged.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `downloads`: "The app says when its own downloads wait for space": which higher limit ends the wait, the retry, and what the app keeps.
- `data-export`: "A higher limit from a file ends the wait for space": the same rule.
- `downloads`: "A notification says when the app's own downloads wait for space": its scenario "The wait ends" names the limit the downloads met.
- `inbox`: "The inbox says when the app's own downloads wait for space": its scenario "The wait ends" names the limit the downloads met.

## Impact

- `:core:database`: `space_wait` gets `id` as an AUTOINCREMENT key and `limit_bytes`; the database stays at version 1 before the first public release, as AGENTS.md's Room rule allows, and the schema file is written again. DownloadDao and DownloadQueueDao's wait queries take the wait's ID and the limit, with DAO tests.
- `:core:data`: SpaceBudget names the limit it compared; the repository's wait state counts a wait over by the limit; StorageLimitRepository and the import end only a wait under the new limit; SpaceWaitRecord marks a wait by its ID and ends one over by the limit.
- `:core:download`: VideoDownloader passes the limit each budget stop met; SpaceWaitNotice remembers the ID of the wait it posted for.
- docs/architecture.md's "The wait for space", and dated notes in ADR 0005 and ADR 0013.
- One pull request, which closes #331 and #340.
