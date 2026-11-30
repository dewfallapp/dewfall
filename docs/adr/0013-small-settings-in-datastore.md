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
