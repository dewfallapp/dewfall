# Design

## Context

VideoDownloader's `writeAll` asks, before each file, for the step that ends the download. Today `stepBeforeFile` checks two things, in this order:

1. `outOfSpace`, which calls `FreeSpace.makeRoom`. Its Android implementation, StorageFreeSpace, calls StorageManager's `getAllocatableBytes`, and when that is enough, `allocateBytes`, which may clear cache, other apps' included, to make the room. When it isn't, the download fails with NO_SPACE.
2. For a download that the app started by itself only, the storage limit's budget against the file's known rest. When it doesn't fit, the download waits for space (WAIT_FOR_SPACE).

So the cache is cleared before the limit can stop the download. See proposal.md for why that is wrong.

## Goals / Non-Goals

**Goals:**

- A download of the app's that the limit stops never reaches `makeRoom`.
- The spec says which outcome wins when both hold: the limit.

**Non-Goals:**

- No change to StorageFreeSpace, to the write's own space check after an IOException (it reads `usableBytes`, which clears nothing), to the check before the thumbnail in `finishWithinLimit`, or to how the overnight run handles WAIT_FOR_SPACE or NO_SPACE (#61's area).
- A download that the user taps keeps today's behavior: it has no budget, so only the free space check runs.

## Decisions

### Swap the two checks in `stepBeforeFile`

The budget check comes first; `outOfSpace` runs only when there is no budget, or the budget holds the file's known rest. The budget is already read before `stepBeforeFile`, in `writeAll`, so no new read is added.

Alternatives considered:

- **Keep the phone-full outcome first, without clearing anything.** Check `getAllocatableBytes` (which clears nothing) first, then the budget, then `allocateBytes`. This keeps today's NO_SPACE outcome when both hold, but splits FreeSpace into two calls and adds a third step. And it gives the worse outcome: an app's download that fails with NO_SPACE is never tried again by itself, while one that waits is tried each night, and fails with NO_SPACE only once the limit lets it start and the phone is still full. The user chose the limit, so the limit's words fit what they see ("New videos won't download overnight until there's room."). Rejected.
- **Skip `makeRoom` for the app's downloads and use `usableBytes`.** That would never clear cache for them, even under the limit, which changes more than #318 asks, and Android's guide to querying free space advises `allocateBytes` before a large write. Rejected.

### The test seam

RunnerFixture's SpaceOf fake records the bytes of each `makeRoom` call in a list that the fixture exposes, as it does with the budget's reserves. StorageLimitRunTest then asserts that list is empty for an app download over the limit, with the phone full too, and that the row is WAITING, not FAILED.

## Risks / Trade-offs

- [A download that the limit stops while the phone is full now waits each night instead of failing once] → It costs one link call a night, as any download that waits for space does today, and ends the night at once, as the background-sync spec says. Once the limit lets it start, a still-full phone fails it with "Not enough space on this phone", as before.
- [The banner and notification words for a download that waits for space (#310) may now show while the phone is also full] → They say the limit stops it, which is true; the phone's storage is Android's to report.
