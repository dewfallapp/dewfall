# Proposal

## Why

[ADR 0005](../../../../docs/adr/0005-download-deletion-rules.md) and the roadmap's "Decisions already made" item 6 say the nightly cleanup deletes watched videos, and that the user can mark any video "keep" so cleanup never deletes it. The cleanup itself comes with #64, and the data export with #68. Both need the mark to exist first. This change does [#65](https://github.com/dewfallapp/dewfall/issues/65): the Keep mark, where the user sets and clears it, how it shows, and how the phone keeps it. It builds no cleanup and no setting.

## What Changes

- **The phone keeps a Keep mark for each video.** Keeping a video saves its ID and the time it was kept, in the app's own database, for any video ID, whether or not the video is downloaded, saved or from a subscribed channel. Clearing the mark removes it. Removing the video's download, unsubscribing from its channel, and marking it watched or unwatched leave the mark as it is. The mark is apart from the watch state, so keeping a video never makes it look played.
- **"Keep" on the video screen.** The video screen's chip row, which today holds the download chip and the watched chip, gets the design system's Keep toggle chip from the "Player" frames, between them: "Keep" with the `keep` glyph while the video isn't kept, and "Kept", selected, with a check, while it is. Tapping it sets or clears the mark. It shows for any video once the mark has been read, live streams and videos waiting to start included, because the mark belongs to the video and not to a download. Fullscreen and the mini player show no Keep chip, as they show no other chip.
- **"Kept" on the Downloads screen.** Each row of a kept video on the Downloads screen gets the design system's "Kept" badge, the `keep` glyph and the word, at the start of its meta line, as the "Downloads" frame shows. The Downloads screen has no control for the mark: the design system's Chip README puts the per-video toggle on the video screen, and a row opens the video screen.
- **No mark anywhere else yet.** The inbox, the channel page and Search YouTube show no Kept badge, as their frames show none. Search subtitles, whose frame shows one, isn't built yet.
- **Ready for cleanup and export.** The marks sit in a table of their own, one row per kept video, so #64's cleanup can skip a video whose ID has a row, and #68's export can write every row. docs/architecture.md says how to read it.

## Capabilities

### New Capabilities

- `cleanup`: the roadmap's area for what deletes downloads and what never may. This change adds its first requirements, the Keep mark itself: how the phone keeps it, and that nothing else changes it. #64 adds the cleanup rules, which skip kept videos, to the same spec.

### Modified Capabilities

- `player`: adds the Keep chip and what it does when the mark can't be read or written. "Video details stay private" now lists the Keep mark, the video's ID and the time it was kept, among the copies the app's own database may hold. The watched chip's requirement now says "no watched chip" where it said "no chip", because the row holds other chips that still show when the watch state can't be read.
- `downloads`: adds the "Kept" badge on the Downloads screen's rows, and says the screen has no control for the mark and that no other list shows the badge.

## Impact

- `:core:database`: a new `kept_videos` table with KeptVideoEntity and KeptVideoDao, and DAO tests. The database stays at version 1, and the build rewrites core/database/schemas/…/1.json.
- `:core:data`: KeptVideosRepository, which follows whether one video is kept and which videos are kept, and sets or clears the mark, with its Hilt binding and unit tests. DatabaseModule provides KeptVideoDao.
- `:core:designsystem`: the `keep` glyph from Material Symbols Rounded, under the Apache License 2.0 that the other glyphs use, and MetaBadge, the design system's Badge with a glyph and a word.
- `:core:ui`: KeptBadge, the "Kept" badge with its string, and a slot at the start of VideoRowItem's meta line for badges.
- `:feature:player-logic` and `:feature:player-ui`: the mark in PlayerState, with intents for the database's answer and the chip's taps, the Keep chip, its strings, previews and screenshot tests, and ViewModel tests.
- `:feature:downloads-logic` and `:feature:downloads-ui`: the kept video IDs in DownloadsState, the badge on the rows, previews and screenshot tests, and ViewModel tests.
- `:app`'s androidTest: TestDatabaseModule, which replaces DatabaseModule for the emulator tests, provides KeptVideoDao from its in-memory database too, or the tests' Hilt graph doesn't build. The emulator tests workflow runs on the pull request, because it changes the database.
- Docs: PRIVACY.md, whose list of what the app stores names the videos the user keeps; docs/architecture.md (the new table and how #64 and #68 read it, the new glyph, the Keep chip and the badge), docs/testing.md if a hand check changes.
- No new dependency. No new network call. Privacy: the mark stays in the app's own database, nothing logs a video ID, and the state Android saves for a screen holds no video ID.
