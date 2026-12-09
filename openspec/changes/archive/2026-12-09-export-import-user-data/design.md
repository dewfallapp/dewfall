# Design

## Context

- The user's data lives in two places. The Room database, still at version 1, holds `channels`, `videos`, `watch_state`, `downloads`, `kept_videos`, `download_history` and `space_wait` (docs/architecture.md#database-tables). The Preferences DataStore file `settings` holds `onboarding_ended`, `storage_limit_gb`, `delete_watched` and `clear_unwatched`, each key owned by its repository in `:core:data` (ADR 0013, which already says #68's export must read this store and its import write it).
- The Takeout import (#51) is the model for reading a picked file: `:core:takeout` is a plain Kotlin/JVM reader with byte limits, `:core:data`'s DocumentOpener opens the picked URI through ContentResolver with no lasting permission, and the repository maps every failure to one result. This change is apart from it: Takeout reads Google's file, this one reads Dewfall's own.
- kotlinx.serialization's JSON already ships through `:core:database`, which stores thumbnail lists with it, and the Kotlin serialization plugin is in the version catalog.
- The Settings screen (#63, #64) has two cards and one dialog, MVI with no effects yet (this change adds its first), and a ViewModel that takes no dispatcher.

## Goals / Non-Goals

**Goals:**

- A file format that later versions can always read, recorded in ADR 0014.
- Export and import that run outside any screen's lifetime, as repository writes do, so leaving Settings never cuts one short.
- An import that is safe to repeat, so a failure part way is fixed by importing again.

**Non-Goals:**

- Moving downloaded files, thumbnails or channel pictures.
- Importing a Dewfall file from onboarding. The "Bring your channels" step offers only Takeout, as its frames show. Answer 6 asks for a follow-up issue, milestone "After release", which is [#334](https://github.com/dewfallapp/dewfall/issues/334).
- Encrypting the file.
- Starting a check after an import. The Takeout import doesn't either: the next check, the user's pull to refresh or the overnight one, saves the channels' videos.

## Decisions

### A plain Kotlin/JVM module for the file: `:core:exportfile`

The format, the writer and the reader need nothing from Android, so they live in a new plain Kotlin/JVM module, as AGENTS.md asks and as `:core:takeout` does for Takeout's file. It depends on `:core:model` (ChannelId, VideoId, StorageLimit, WatchedCleanup) and on kotlinx-serialization-json, with the serialization plugin. It exposes:

- `UserData`: the subscriptions (ChannelId, name, subscribed at), the watch states (VideoId, position in ms, watched at or null, updated at), the Keep marks (VideoId, kept at), the IDs of videos that had a download, and `ExportedSettings` (StorageLimit, WatchedCleanup, clear unwatched).
- `ExportFileWriter.write(data, exportedAt, out: OutputStream)`.
- `ExportFileReader.read(input: InputStream): ExportRead`, one of `Read(UserData)`, `Newer(version)` and `NotReadable`, which throws only IOException from the stream and CancellationException.

Alternative: put it in `:core:data`. Rejected, because the codec is pure logic whose tests should run on the JVM without Android, and AGENTS.md's rule puts such code in a plain module.

### The format: one JSON object, version 1

```json
{
  "format": "dewfall-export",
  "version": 1,
  "exportedAt": "2026-12-08T20:15:00Z",
  "subscriptions": [{"channelId": "UC...", "name": "...", "subscribedAt": "2026-11-24T09:00:00Z"}],
  "watchStates": [{"videoId": "...", "positionMs": 250000, "watchedAt": null, "updatedAt": "..."}],
  "kept": [{"videoId": "...", "keptAt": "..."}],
  "hadDownload": ["..."],
  "settings": {"storageLimitGb": 10, "deleteWatched": "next_night", "clearUnwatched": false}
}
```

- UTF-8 JSON, not zipped. A heavy user's file is small: 2,000 channels and 100,000 watch states come to about 12 MB, which JSON's text also keeps readable for a user who wants to look. A .zip adds a second format to keep reading for no gain at this size.
- Times are ISO-8601 instants in UTC, as kotlin.time.Instant writes them. Settings use names of their own (`next_night`, `right_away`, `after_a_week`, `never`) and the limit's whole gigabytes, mapped by a table, so renaming a Kotlin enum never changes the format.
- `format` and `version` are read first, with unknown keys allowed, so a newer file is told apart from a damaged one. The body of a version the app knows is then read strictly: an unknown key, a missing key, a wrong type, an ID that isn't a ChannelId or VideoId, a negative position, a limit or a cleanup name that isn't one of the choices, or a video or channel listed twice makes the file NotReadable. Every change to the format, even an added key, raises the version, so strictness costs nothing and catches files that only look like an export.
- A later version keeps a reader for every older version that a public release wrote, and maps it to its own UserData. ADR 0014 records this, since it can't be undone once a file is on a user's phone.

Alternative: protobuf, or a copy of the database file. Rejected: protobuf adds a dependency and hides the content from the user, and the database file carries the schema, which changes freely before the first release, and every table, the ones that belong to the phone included.

### Limits and the two reads

The reader reads the picked stream into a byte array, counting the bytes, and stops at 32 MiB with NotReadable, as the Takeout reader stops at its limits. 32 MiB is more than twice the heavy user above. The writer counts the bytes it writes too, and throws IOException before the file would pass 32 MiB, so the export fails with "Couldn't save the file. Try again." rather than end with a file that the reader refuses. It then decodes the array twice through `decodeFromStream` over a ByteArrayInputStream, never through a JsonElement tree and never into a String copy: first a header class with only `format` and `version`, with `ignoreUnknownKeys`, which skips the rest without building objects; then, for a version it knows, the body, strictly.

Small entries could still make many objects: 32 MiB of `hadDownload` IDs alone is about 2.4 million strings. So each list is decoded through a serializer that counts and stops at 500,000 entries with NotReadable. 500,000 is five times the heavy user's watch states, and at that count the objects take some tens of MB, so a phone's heap holds them. A JVM test reads a valid file just under 32 MiB, and one with a list one entry over the cap.

The header read has its own risk: kotlinx.serialization skips the value of an unknown key with a list that grows by one entry for each open bracket ([AbstractJsonLexer's skipElement](https://github.com/Kotlin/kotlinx.serialization/blob/v1.13.0/formats/json/commonMain/src/kotlinx/serialization/json/internal/lexer/AbstractJsonLexer.kt#L533-L561), in 1.13.0, checked on December 9, 2026), so a file of 32 MiB of `[` under one key would grow it to tens of millions of entries, likely more than a phone's heap, and the OutOfMemoryError would crash the app. So before either decode, the reader counts the nesting of arrays and objects outside strings in one pass over the bytes, and stops with NotReadable at more than 16 levels. Version 1 nests 3 deep, and 16 leaves room for later versions, which must stay within it, or older apps call their files unreadable instead of newer. A JVM test reads a newer file nested 16 deep as newer, and one nested 17 deep as unreadable.

### Reading the database at one moment: UserDataDao

A new `UserDataDao` in `:core:database` reads, in one `@Transaction`, the channels' ID, name and `subscribed_at`, every `watch_state` row, every `kept_videos` row, and the `download_history` IDs except those with a `downloads` row whose state is DOWNLOADED, WAITING or DOWNLOADING (question 1). A PAUSED or FAILED row stays in the list, because the app doesn't start those by itself either, as "The app never queues a video that had a download" says.

### Merging an import: one transaction

`UserDataDao.merge(rows)` runs in one `@Transaction`, so the database takes all of the file or nothing:

- channels: `INSERT OR IGNORE` with the file's ID, name and `subscribed_at`, no avatars, no description and no picture, as a Takeout import leaves them until a check;
- watch states: `INSERT OR IGNORE`, then `UPDATE ... WHERE video_id = ? AND updated_at < ?`, so the later change wins and the phone's wins a tie;
- Keep marks: `INSERT OR IGNORE`, then `UPDATE ... SET kept_at = ? WHERE video_id = ? AND kept_at > ?`;
- the list: `INSERT OR IGNORE`.

One statement a row keeps every statement under SQLite's 999 bound values on Android 10, and no statement uses UPSERT, which Android 10's SQLite lacks (docs/architecture.md#database-tables). Merging the same rows twice changes nothing the second time, which makes a retry safe.

Alternative: replace the phone's data with the file's. Rejected (question 3): it would unsubscribe channels and clear Keep marks that the phone holds, which cleanup then acts on, and on a new phone, the common case, the two give the same result.

### Cleanup counts an imported mark by its own time

The merge keeps the file's `watched_at`, and cleanup's watched rules count only a mark made at or after the download's request, as the cleanup spec's "A watched video downloaded again stays" says. So a video watched on the old phone and downloaded on this one before the import keeps its download, as a video downloaded again after watching does (answer 11). Keeping a download is the safe side: nothing is deleted by surprise. [#330](https://github.com/dewfallapp/dewfall/issues/330), which deletes a re-downloaded watched video after the user watches it again, tracks the related case.

### The settings: one DataStore edit

Before the database merge, the repository writes the three settings in one `edit` of the settings store, so they change together. They go first so that cleanup, which reacts to the imported watched marks, reads the file's choice and never the phone's old one: with the phone on "Right away" and the file on "Never", no download is deleted (answer 12). Settings first isn't enough on its own: a cleanup run that read "Right away" just before the save could still delete with those cutoffs after the merge. So one lock in `:core:data`, CleanupLock, covers a cleanup run from its read of the settings to the end of its delete, and the import from its settings write to the end of its merge. A run that started first ends before the marks arrive, and a later run reads the file's settings. A cleanup choice that the user made just before the import could still be waiting to be saved, behind CleanupSettingsRepository's lock that saves the choices in order, and land over the file's settings. So that lock became CleanupSettingsWrites, one lock in `:core:data` that the import's settings write waits for too. kotlinx.coroutines' Mutex lets its waiters in the order they came ([Mutex.lock](https://kotlinlang.org/api/kotlinx.coroutines/kotlinx-coroutines-core/kotlinx.coroutines.sync/-mutex/lock.html): "This function is fair; suspended callers are resumed in first-in-first-out order.", checked on December 9, 2026), so the earlier choice is saved first and the file's settings last. A choice that the user makes after the import's settings write is saved after it, during the merge if the merge still runs, and cleanup then follows it. That is on purpose: it is the user's latest choice. The keys stay owned by their repositories in `:core:data`. The import's repository is in the same module and uses those keys, so no other module learns them. This bends ADR 0013's "each setting gets its key in the repository that owns it", so ADR 0013 gets a dated note. When the file's limit is higher than the one the phone held, the repository then ends the wait for space through DownloadDao's `endSpaceWait`, as StorageLimitRepository's `set` does for a higher limit chosen in Settings, so the waiting downloads try again; a lower or equal limit leaves the wait (answer 10). The two stores can't share a transaction. When the settings write fails, nothing is merged and the result is Failed. When the merge fails after it, the file's settings stay, the result is Failed, the screen says "Couldn't import everything. Try again.", and importing again finishes the job, because the merge is idempotent. A failed end of the wait for space is only logged, as in StorageLimitRepository's `set`; a follow-up issue covers retrying it on both paths.

### The repository: UserDataRepository in `:core:data`

- `export(file: String): ExportResult` reads the rows and the settings' current values, opens the picked URI through a new DocumentCreator, `ContentResolver.openOutputStream(uri, "wt")`, so a file that held more is cut to the new length, and writes. `Exported` or `Failed`.
- `read(file: String): ImportRead` opens the file through DocumentOpener, reads it on `@UserDataDispatcher`, and returns `Ready(PendingImport)` with the counts for the dialog, `Newer` or `NotReadable`. PendingImport holds the UserData internally, so features never see `:core:exportfile`.
- `import(pending: PendingImport): ImportResult` writes the settings, then merges. `Imported` or `Failed`.
- The file work, reading the picked file and writing the export, runs on an injected dispatcher, `@UserDataDispatcher`, Dispatchers.IO, which tests replace, as `@TakeoutReadDispatcher` does for the Takeout import.
- Each runs in the `@ApplicationScope` scope, as the repositories' writes do, and the caller awaits it, so leaving Settings doesn't cancel it. `read` runs in the caller's scope, since reading changes nothing.
- It logs one line per export and import with the counts of each kind, and one per failure with the exception's class name, never the URI, a name, an ID or a setting's value (ADR 0007).

### The Settings screen

- SettingsState gains `dataBusy: Boolean` and `confirm: ImportCounts?`. The message is a one-time effect, `SettingsEffect.ShowData(DataMessage)`, which MviViewModel keeps pending as state until the UI reports it handled, as the MVI contract in docs/architecture.md asks. The screen shows it with HandleEffects, which the Downloads screen already uses for "Download removed". HandleEffects moves from `:feature:downloads-ui` to `:core:ui` unchanged, because a feature module can't depend on another feature's modules.
- The rows launch the pickers themselves, with `rememberLauncherForActivityResult`: `CreateDocument("application/json")` with the suggested name, and `OpenDocument` with `*/*`, as the Takeout import does, because the app that holds a file reports its type itself. Opening a picker changes no state, so it isn't an intent. While `dataBusy` is true the rows are disabled.
- The picker's result comes back as an intent, `ExportTo(file)` or `ImportFrom(file)`. The ViewModel runs the repository and dispatches `ImportAsked(counts)` when a file was read, and `DataEnded(message)` when an export or import ends, or a file can't be read. "Import" in the dialog sends `ConfirmImport` and "Cancel" `CancelImport`, whose PendingImport the ViewModel keeps in a private field, not in the state, since it can hold 100,000 rows. A process death drops it and the dialog with it, and nothing is imported.
- The suggested name is a pure function of the date in `:feature:settings-logic`, with a test, and the UI calls it with the phone's local date when the row is tapped.
- The message shows in a SnackbarHost at the bottom of the screen's content, inside the safe drawing area, so it sits above the navigation bar and the mini player. A snackbar's text is announced by screen readers.

### PRIVACY.md and the file's privacy

The file holds channel names, video IDs, times and settings, in plain text. Through the picker it may go to a cloud drive app that the user picks, which is the user's choice under "Export and import go to a file the user picks". PRIVACY.md says what the file holds, that it isn't encrypted, and that Dewfall reads a file only when the user picks it.

## Risks / Trade-offs

- [The database and the settings can't change in one transaction] → The import is idempotent, and a failure says to try again.
- [A document provider that refuses mode "wt"] → Android's own providers support it. A provider that throws gives Failed and the message, and nothing on the phone changes. The hand check exports to the phone's Downloads folder and to an existing file.
- [A file edited by hand with an unknown key, or with a channel or video listed twice] → NotReadable, with the message that asks for a file Dewfall exported. Strictness is the price of telling damaged files apart. A number written in quotes, such as `"positionMs":"250000"`, is read as the number, because kotlinx.serialization accepts it. A JSON key repeated inside one object isn't caught: kotlinx.serialization has no option to fail on it ([issue #1990](https://github.com/Kotlin/kotlinx.serialization/issues/1990), open on December 8, 2026), and its last value counts. Such a file can only come from a hand edit, and the rest of the checks still hold.
- [An imported watch state for a video the phone never saved] → It is kept, as a watch state for any ID is today, and shows once a check saves the video.
- [A phone with more than 500,000 rows of one kind would write a file that no phone imports] → At 55 new watch states a day, that takes 25 years. The export test notes the cap, and a later version raises it with the format's version if users come near it.
- [A big import takes a while on a slow phone] → One transaction of about 100,000 short statements runs in a few seconds. The rows stay disabled meanwhile, and the work finishes even if the user leaves.

## Migration Plan

No migration: the database schema doesn't change, and version 1 is the format's first version. Every change to the format raises its version. A reader for an older version may be dropped only while no public release wrote that version. A public release, as AGENTS.md counts the first one, is any GitHub release, a pre-release included, published from a version tag; nightly APKs and tags made only to test the release workflow don't count, so files from nightly builds are promised no reader; from the first public release on, every version a release wrote keeps its reader, as ADR 0014 says, matching the database's rule and the spec's "every older version that a public release of Dewfall wrote".

## The pull requests

1. `feat/68-export-data-layer`: `:core:exportfile`, UserDataDao with DAO tests, UserDataRepository and DocumentCreator with tests, ADR 0014, docs/architecture.md and AGENTS.md's module list. "Part of #68". No user-visible change.
2. `feat/68-export-settings-card`: the "Your data" card, the pickers, the dialog and the messages, with reducer, ViewModel, screenshot and emulator tests, PRIVACY.md, docs/testing.md's hand check, and the archive of this change as its last commit. It closes #68.
