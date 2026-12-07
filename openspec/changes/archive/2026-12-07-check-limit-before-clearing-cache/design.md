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

The budget check comes first; `outOfSpace` runs only when there is no budget, or the budget holds what the file needs to start. The budget is already read before `stepBeforeFile`, in `writeAll`, so no new read is added.

What the file needs to start:

- A file whose size YouTube gave: its known rest, as today. `budgetFor` already reserves the later files' known rest and the thumbnail, so a file that passes never meets the limit inside the same download, unless the user lowers the limit meanwhile, which the spec already covers.
- A file whose size YouTube didn't give, and that isn't complete on the phone: the first range FormatWriter would ask for, its range size, about 10 MB, because FormatWriter throws BudgetReached before a range that the budget can't hold. Today the check compares 0 with the budget, so with less than a range left, `makeRoom` runs and the writer then stops before its first request, having written nothing. FormatWriter's `rangeBytes` becomes readable (`val` instead of `private val`), so the step and the writer use one number, and tests with a 100 KiB range keep working.
- A file that is already complete on the phone: nothing, as `write` skips it.

A wait at this step first records the bytes on the phone in the row, as the wait after BudgetReached does. Before this change, a file of unknown size with less than a range left reached the wait through BudgetReached, which records them; without the record here, a row that an earlier run left mid-range could lag its files by up to about a second of writing, and the Downloads card, which counts from the rows, would read slightly low.

Alternatives considered:

- **Keep the phone-full outcome first, without clearing anything.** Check `getAllocatableBytes` (which clears nothing) first, then the budget, then `allocateBytes`. This keeps today's NO_SPACE outcome when both hold, but splits FreeSpace into two calls and adds a third step. And it gives the worse outcome: an app's download that fails with NO_SPACE is never tried again by itself, while one that waits is tried each night, and fails with NO_SPACE only once the limit lets it start and the phone is still full. The user chose the limit, so the limit's words fit what they see ("New videos won't download overnight until there's room."). Rejected.
- **Skip `makeRoom` for the app's downloads and use `usableBytes`.** That would never clear cache for them, even under the limit, which changes more than #318 asks, and Android's guide to querying free space recommends calling `allocateBytes` once `getAllocatableBytes` shows there is room. Rejected.

- **Narrow the spec to files of known size**, and leave a file of unknown size checked range by range after room was asked. Simpler, but it leaves the cache clearing of #318 for every file of unknown size with less than a range left under the limit. Rejected.

### The test seam

RunnerFixture's SpaceOf fake records the bytes of each `makeRoom` call in a list that the fixture exposes, as it does with the budget's reserves. StorageLimitRunTest then asserts that list is empty for an app download over the limit, with the phone full too, and that the row is WAITING, not FAILED, and for a file of unknown size with less than a range left.

## Risks / Trade-offs

- [A download that the limit stops while the phone is full now waits each night instead of failing once] → It costs one link call a night, as any download that waits for space does today, and ends the night at once, as the background-sync spec says. Once the limit lets it start, a still-full phone fails it with "Not enough space on this phone", as before.
- [The banner and notification words for a download that waits for space (#310) may now show while the phone is also full] → They say the limit stops it, which is true; the phone's storage is Android's to report.
