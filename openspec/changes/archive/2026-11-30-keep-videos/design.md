# Design

## Context

The video screen already has a chip row with the download chip (#54) and the watched chip (#50). Its code comment says Phase 7's "Keep" joins it. The design system names both pieces of this change: the Chip README's toggle chip, "Keep" that becomes "Kept", on the player, and the Badge README's "Kept" badge, the `keep` glyph plus the word, which the "Downloads" frame shows in a row's meta line. The `watch_state` table holds what the user did with a video while playing it: a position and a watched mark. Nothing deletes a download by itself yet. Cleanup comes with #64.

## Goals / Non-Goals

**Goals:**

- One place in the database that says which videos are kept, simple for #64's cleanup query and #68's export to read.
- The Keep chip and the Kept badge, as the design system draws them.

**Non-Goals:**

- Cleanup, and any rule about what it deletes. ADR 0005 already says cleanup never deletes a kept video, and #64 adds that rule to the `cleanup` spec, which this change starts with the mark.
- Settings, export and import.
- Keep in the inbox, the channel page, Search YouTube or the mini player.

## Decisions

### A table of its own, `kept_videos`

Columns: `video_id` (text, primary key) and `kept_at` (the time it was kept, stored as the other tables store times). One row per kept video. Keeping inserts a row and ignores a conflict, so a second keep keeps the first time. Clearing deletes the row. No foreign key, like `watch_state`, so any video ID can be kept, and removing a download or unsubscribing never touches it.

- #64's cleanup reads it as `video_id NOT IN (SELECT video_id FROM kept_videos)`, or the matching join.
- #68's export reads the table itself, every row with its `kept_at`, not the repository's `keptIds()`, which drops the times because the Downloads screen doesn't need them.

**Alternative: a `kept_at` column on `watch_state`.** It would put the mark next to the other things the user did with a video, but keeping an unplayed video would then need a `watch_state` row with a position of zero. Today a missing row means "never played or marked", and the spec says so. A row made only by keeping would blur that, and every reader of `watch_state` would have to learn the difference. A table of its own keeps both meanings plain, costs nothing for cleanup or export, and needs no migration while the database stays at version 1.

**Alternative: a flag on the `downloads` row.** Rejected: the mark belongs to the video, and removing the download would lose it. The roadmap says "on any video".

### KeptVideosRepository in `:core:data`

A repository of its own, `:core:data`'s `keep` package, bound with Hilt like WatchStateRepository. DatabaseModule provides KeptVideoDao, and so does `:app`'s androidTest TestDatabaseModule, which replaces DatabaseModule for the emulator tests:

- `isKept(videoId): Flow<Boolean>` for the video screen.
- `keptIds(): Flow<Set<VideoId>>` for the Downloads screen.
- `keep(videoId)` and `clear(videoId)`, main-safe, finishing in the application scope even when the caller is cancelled, as the watch state's writes do.

The Flows come from Room, so a mark set on the video screen reaches the Downloads screen without anything else.

**Alternative: fold it into WatchStateRepository or DownloadsRepository.** Rejected for the same reason as the table: a separate concern with its own readers.

### The video screen's state

PlayerState gets `kept: SavedKeep`, a sealed type like SavedWatch: Unknown, Unreadable or Known(kept). New intents: `KeptChanged(kept)`, `KeptUnreadable`, `Keep` and `ClearKeep`. The reducer sets `kept` from the database's answers and changes nothing on the taps, whose answers come back through the Flow, as the watched chip does. The ViewModel collects `isKept`, and on a tap writes through the repository with the same `writeFailed` handler, so a failed write leaves the chip as the database holds it. The mark is database data, not playback state, so it may live in screen state (ADR 0002). It is never put in saved state.

### The chip

The previews' made-up page sets the mark to not kept, so every existing player preview shows the unselected Keep chip, and its references are recorded again. The watched chip's FilterChip code becomes a private ToggleChip that both chips use, so they look the same: unselected with its own glyph and an `outline` border, selected in `secondary-container` with a check. The Keep chip sits between the download chip and the watched chip, as in the "Player" frames. It shows whenever `kept` is Known, whatever the download chip does.

### The badge

`:core:designsystem` gets the `keep` glyph, `ic_keep.xml`, copied from Material Symbols Rounded at the same commit as the other glyphs, and MetaBadge(text, icon): the Badge README's `Surface(shape = extraSmall, color = surfaceContainerHigh)`, with a 14 dp glyph, a 2 dp gap and the word in `labelSmall`, `onSurfaceVariant`. `:core:ui` gets KeptBadge, which adds the "Kept" string. The glyph has no content description, because it sits next to its word, as AGENTS.md allows.

VideoRowItem gets an optional `badges` slot that goes first in the meta line's FlowRow, before the channel name, as the "Downloads" frame puts "Kept" before the channel. Rows that pass nothing look as before, so the inbox and the other lists don't change.

### The Downloads screen's state

DownloadsState gets `kept: KeptMarks`, a sealed type: Reading, until the database answers, Read(ids), and Unreadable. A helper gives the set of IDs for Read, and an empty set otherwise, so the rows show no badge until the marks are read or when they can't be. New intents: `KeptRead(ids)` and `KeptUnreadable`, which set only `kept`, so the list and the space never change because of it. The ViewModel adds a third read, `keptIds()`, next to the downloads and the space, which runs only while the screen shows, as they do. Its check for a failed read also counts `kept == Unreadable`, so the marks are read again when the screen comes back, as the other two are. The rows read the set; the Download model doesn't change, so the download engine never sees the mark. Nothing of it goes in saved state.

## Risks / Trade-offs

- [Another Phase 7 pull request also adds a table or changes `DewfallDatabase`'s entity list, or VideoRowItem] → The one that merges second rebases, and the build writes the schema file again. Both changes stay at version 1.
- [A kept video that isn't downloaded shows the mark nowhere but its own screen] → The design shows it only there and on Downloads. A kept video only matters to cleanup once it is downloaded, and then Downloads shows it.
- [Keep on a live stream does nothing visible] → It costs nothing, and the mark holds if the stream is downloaded once it ends. The roadmap says "any video".

## Migration Plan

None. The database stays at version 1 until the first public release, so the new table needs no migration.
