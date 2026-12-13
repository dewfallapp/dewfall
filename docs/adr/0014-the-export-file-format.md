# 0014. The export file is versioned JSON, and every released version stays readable

## Status

Accepted

## Context

#68 lets the user export all of Dewfall's data to one file and import it on another phone, because there is no account and backups are off, as [Backups and phone transfers](../architecture.md#backups-and-phone-transfers) says. The behavior is in the data-export spec, [openspec/specs/data-export/spec.md](../../openspec/specs/data-export/spec.md), which the export-import-user-data change, now in [openspec/changes/archive/2026-12-09-export-import-user-data/](../../openspec/changes/archive/2026-12-09-export-import-user-data/), added. A file can sit in a cloud drive for years and come back to a newer Dewfall, so the format is hard to change once a public release has written it. That change's design.md explains the choices in full.

The options:

- **JSON, one object.** Readable by the user, and kotlinx.serialization's JSON already ships through `:core:database`, so it adds no dependency. A heavy user's file, 2,000 channels and 100,000 watch states, comes to about 12 MB.
- **Protobuf.** Smaller, but a new dependency, and the user can't read what the file holds.
- **A copy of the database file.** It carries the schema, which changes freely before the first public release, and every table, the ones that belong to the phone included, such as the downloads.

## Decision

The export file is UTF-8 JSON, one object, not zipped:

```json
{
  "format": "dewfall-export",
  "version": 2,
  "exportedAt": "2026-12-08T20:15:00Z",
  "subscriptions": [{"channelId": "UC...", "name": "...", "subscribedAt": "2026-11-24T09:00:00Z"}],
  "watchStates": [{"videoId": "...", "positionMs": 250000, "watchedAt": null, "updatedAt": "..."}],
  "kept": [{"videoId": "...", "keptAt": "..."}],
  "hadDownload": ["..."],
  "settings": {"storageLimitGb": 10, "deleteWatched": "next_night", "clearUnwatched": false, "keepSubtitles": "forever"}
}
```

- `format` and `version` are read first, with unknown keys allowed, so a file from a newer version is told apart from a damaged one. A version the app knows is then read strictly: an unknown or missing key, a wrong type, an ID that isn't a ChannelId or VideoId, a negative position, a setting that isn't one of the choices, or a channel or video listed twice makes the file unreadable.
- Every change to the format, an added key included, raises `version`.
- Times are ISO-8601 instants in UTC. Settings use names of their own, `next_night`, `right_away`, `after_a_week` and `never`, and the limit's whole gigabytes, mapped by a table, so renaming a Kotlin enum never changes the file.
- The reader stops at 32 MiB, at 500,000 entries in one list, and at arrays and objects nested more than 16 deep, so a wrong file can't fill the phone's memory. The depth cap is there because kotlinx.serialization skips the value of a key that the header read doesn't know with a list that grows by one entry for each open bracket ([AbstractJsonLexer's skipElement](https://github.com/Kotlin/kotlinx.serialization/blob/v1.13.0/formats/json/commonMain/src/kotlinx/serialization/json/internal/lexer/AbstractJsonLexer.kt#L533-L561), in 1.13.0, checked on December 9, 2026), so 32 MiB of `[` would grow it to tens of millions of entries, likely more than a phone's heap. Version 1 nests 3 deep, and a later version must stay within 16, or older apps call its files unreadable instead of newer. The writer stops at the same 32 MiB, and fails before it writes a list over 500,000 entries, so Dewfall never ends an export with a file it can't read.
- A later version keeps a reader for every older version that a public release wrote, and maps it to its own data. A public release is any GitHub release, a pre-release included, published from a version tag, as AGENTS.md counts the first one for the database. Nightly APKs and tags made only to test the release workflow don't count, so files from nightly builds are promised no reader, and a version that only they wrote may be dropped.

The writer and the reader live in the plain Kotlin/JVM module `:core:exportfile`, as AGENTS.md asks of code that needs nothing from Android.

## Consequences

- A file that a public release wrote stays importable by every later version, so the format can't be fixed by changing version 1. A mistake is fixed with the next version and a reader for the older ones.
- Strictness costs nothing, because every change raises the version, and it catches files that only look like an export. A hand-edited file with a mistake isn't imported, and the screen asks for a file Dewfall exported. Two slips aren't caught. kotlinx.serialization reads a number written in quotes, such as `"positionMs":"250000"`, as the number, which ExportFileTest's "a number in quotes reads as the number" pins. And a key repeated inside one object isn't caught, because kotlinx.serialization has no option for it ([issue #1990](https://github.com/Kotlin/kotlinx.serialization/issues/1990), checked on December 8, 2026), and its last value counts.
- The file is plain text, not encrypted. It holds channel names, video IDs, times and settings, and goes where the user picks, so PRIVACY.md must tell the user, which the pull request that adds the Settings card does.
- A phone with more than 500,000 rows of one kind can't export. At 55 new watch states a day that takes 25 years, and a later version can raise the cap with the format's version.

Note, December 9, 2026: before #343, which #342 fixes, the writer wrote such a file, which no phone imports, and the export said it succeeded. Now the export fails before it writes anything, with "Couldn't save the file. Try again.", as for a file over 32 MiB. The coordinating session asked for the fix on December 9, 2026, under the maintainer's delegation of December 1, 2026, after #338's maintainer check filed #343.

## Note, December 13, 2026: version 2 adds the subtitle choice (#75)

The example above shows version 2. #75 adds `"keepSubtitles"` to `settings`, one of `three_months`, `six_months`, `one_year` and `forever`, names of their own mapped by a table, and raises `version` to 2, as the Decision asks of an added key. The reader keeps its strict reader for version 1, which is version 2 without that key, and a version 1 file's import leaves the phone's subtitle choice as it is. Only nightly builds wrote version 1, so the Decision would let it go, but keeping it costs one class and spares a nightly user an unreadable file. Version 2 nests 3 deep, as version 1 does. The writer refuses data with no subtitle choice, so it never writes a version 2 file without the key. The Decision doesn't change. The coordinating session approved it on December 13, 2026, under the maintainer's delegation of December 1, 2026, with the OpenSpec change keep-subtitles-for, whose design's question 6 says so, in a cross-session message that answered "Accept all (Recommended)".
