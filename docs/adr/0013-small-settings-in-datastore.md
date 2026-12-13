# 0013. Small settings live in one Preferences DataStore

## Status

Accepted

## Context

Until #66, Dewfall kept everything in its Room database. Onboarding needs to remember one flag, whether the user tapped Finish or "Skip for now", across launches (openspec/specs/onboarding/spec.md). Phase 7's storage limit (#63) and deletion settings (#64) will need small settings of the same kind, and #68's export and import must carry them, because there is no account.

The options:

- **DataStore Preferences.** AndroidX's key-value store, which Android recommends over SharedPreferences for small data, because it reads and writes asynchronously and reports errors ([DataStore](https://developer.android.com/topic/libraries/architecture/datastore), checked on November 30, 2026). It is a new dependency.
- **SharedPreferences.** No new dependency, but its synchronous reads and its writes that fail silently are what Android's guide moves apps away from.
- **A table in the Room database.** The database is still at version 1, so a table needs no migration yet. But a single row of settings fits a table badly, and #65 and #256 change the schema at the same time, so every settings change would also meet their schema changes.

## Decision

Small settings live in one Preferences DataStore, in a file named `settings` under the app's files folder, which `:core:data`'s SettingsModule provides as a singleton, marked `@SettingsStore`. Its own scope runs on an injected dispatcher, marked `@SettingsDispatcher`, Dispatchers.IO, which tests replace. A file that can't be parsed is replaced with empty settings (ReplaceFileCorruptionHandler), so each setting falls back to its default.

Each setting gets its key in the repository that owns it, such as OnboardingRepository's `onboarding_ended`, and features reach the store only through those repositories, as they reach the database. Writes run in the `@ApplicationScope` scope, as the database repositories' writes do.

AndroidX DataStore Preferences 1.3.0, released on October 21, 2026, is Apache 2.0 and ships. Its bundled protobuf, datastore-preferences-external-protobuf, is BSD-3-Clause. It sends nothing anywhere. The pull request for #66 lists every artifact it brings.

## Consequences

- #63 and #64 add their keys to the same file, with no new dependency and no schema change.
- The file is under filesDir, which the backup and device transfer rules already exclude, so settings stay on the phone, as PRIVACY.md says of all data.
- #68's export must read this store as well as the database, and its import must write both.
- DataStore allows one store per file in a process, so the store is a singleton, and the emulator tests' TestSettingsModule gives each test a file of its own.
- Reading the flag is asynchronous, so the first frame of a cold start can't know it. The onboarding gate draws only the surface until the read finishes, as docs/architecture.md#onboarding says.

## Note, December 8, 2026: the import writes three settings at once (#68)

The import of an export file (#68) writes the storage limit, the deletion of watched videos and the clearing of unwatched ones in one edit of the store, so the three change together. UserDataRepository does it, in `:core:data`, with the keys that StorageLimitRepository and CleanupSettingsRepository own, `storage_limit_gb`, `delete_watched` and `clear_unwatched`. That bends the decision above that each setting's key belongs to its own repository: the keys stay in those repositories' files, and no module outside `:core:data` learns them. The export reads the settings through the two repositories' flows. The coordinating session approved this with the OpenSpec change export-import-user-data, whose design says so, on December 8, 2026, in a cross-session message, under the maintainer's delegation of December 1, 2026. Later that day, after the first review of the code, the coordinating session also accepted, under the same delegation and in a cross-session message, that a higher limit from a file ends the wait for space, as a higher limit chosen in Settings does, while a lower or equal one leaves it; the change's data-export spec says so. [ADR 0014](0014-the-export-file-format.md) records the file's format, and [The export and import](../architecture.md#the-export-and-import) the rest. The rest of this decision stands.

## Note, December 11, 2026: a higher limit from a file ends the wait only above the limit its downloads met (#331, #340)

The note of December 8, 2026 accepted that a higher limit from an imported file ends the wait for space, as a higher limit chosen in Settings does. Both now follow the rule that ADR 0005's note of December 11, 2026 records: the import ends the wait only when the file's limit is above the highest one that the app's downloads met during the wait, or when none of them could read the limit. When the write that ends it fails, the wait counts as over and the app ends it later, with no second import. The import's settings edit and the keys it writes don't change. The coordinating session accepted this on December 11, 2026, in a cross-session message, under the maintainer's delegation of December 1, 2026, answering the question quoted in ADR 0005's note with "Accept."

## Note, December 12, 2026: a failed end is tried again only after a limit the downloads could read (#331, #340)

The note of December 11, 2026 says that when the write that ends the wait fails, the wait counts as over and the app ends it later, with no second import. That holds for a wait whose downloads met a storage limit they could read. A wait whose downloads met no limit they could read isn't tried again after such a failure, because nothing on the phone tells that a raise happened, and it ends by the other events that end a wait, as the design of the OpenSpec change end-space-wait-by-its-limit says. The change's data-export spec says the same. The coordinating session approved this on December 12, 2026, in a cross-session message, under the maintainer's delegation of December 1, 2026, answering "#353 CodeRabbit fixes: may I have emulator-5556 for about 20 min for a DAO run, and do the spec changes below fall under the approval of end-space-wait-by-its-limit? (1) endIfOver gets the wait's ID, and the DAO ends only that wait. This closes a race where a stale limit read ended a new wait B. It is a query change, so the DAO tests must run on Android 10. (2) The spec scenarios use 8 GB and 12 GB, which Settings can't choose. They become 20→5→10 GB and 10→20 GB, with no change in behavior. (3) The retry promise in the data-export spec and in ADR 0013's note gets scoped to a wait with a recorded limit, which is design.md's approved trade-off. I'm listing one item with a reason and not fixing it: a raise whose end keeps failing, then is undone within 30 s, brings the banner back. Design.md's Risks already accepts this. Options: "Yes to both (Recommended)" / "Emulator later"." with "Yes to both." It added that this change to ADR 0013 is a dated note of that day. The rest of this decision stands.

## Note, December 13, 2026: the import writes a fourth setting (#75)

The store gains a fourth setting, `keep_subtitles`, which SubtitleRetentionRepository owns, with names of its own: `three_months`, `six_months`, `one_year` and `forever`. A missing key reads as "Forever", and a name the app doesn't know as unreadable, so nothing is deleted by it. The note of December 8, 2026 says the import writes three settings in one edit of the store. Since #75 it writes four when the file holds the subtitle choice, which a version 2 file does: "The import writes the choice in the same edit of the store as the other three settings, under the same locks, so it lands with them." A version 1 file holds no choice, so its import leaves the phone's. The choice's writes from Settings wait on the same lock as the import's write, CleanupSettingsWrites, so the last choice is saved last. The export reads the choice through the repository's nullable flow, so it never writes a default it didn't read. The coordinating session approved it on December 13, 2026, under the maintainer's delegation of December 1, 2026, in a cross-session message, answering "#75: approve the OpenSpec change keep-subtitles-for, with the six choices below?" with "#75: \"Accept all (Recommended)\". The OpenSpec change keep-subtitles-for is approved with Q1-Q6 as you proposed them. Answered by the coordinating session under the maintainer's delegation of December 1, 2026, on 2026-12-13, by cross-session message." The change's proposal.md and design.md hold the question and its six choices. The rest of this decision stands.
