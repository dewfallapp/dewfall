# Proposal

## Why

Before each file of a download, the app asks Android to make room for the rest of the download's files, and Android may clear other apps' cache to make it. Only after that does the app check the storage limit for a download that it started by itself. So a download of the app's that the limit stops can still make Android clear other apps' cache, and then write nothing (#318, from CodeRabbit's review of PR #315). Since #60, this can happen every night.

## What Changes

- For a download that the app started by itself, the storage limit is checked first, before each file. The app asks Android to make room only for a file that the limit lets start: its known rest fits, or, for a file whose size YouTube didn't give, the first part of about 10 MB that the download would ask for fits. So Android never clears cache for a download that the limit stops before it writes anything more.
- When the phone is full and the limit is reached too, such a download waits for space, as the limit says, instead of failing with "Not enough space on this phone". Today it fails. Both end the night's downloads, as the background-sync spec says, but a download that waits is tried again on the next night, and a failed one is not.
- A download that the user taps is unchanged: the limit doesn't apply to it, and the free space check runs as before.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `downloads`: "The storage limit stops the app's own downloads" says that the limit comes first, for a file of unknown size too, that such a download waits even when the phone is full too, and that the app doesn't ask Android to clear cache for it. "A download that can't finish says why" points to that exception for "Not enough space on this phone".

## Impact

- `:core:download`: the order of the two checks in VideoDownloader's step before each file, which for a file of unknown size checks the writer's first range, FormatWriter's range size made readable for that, and tests in StorageLimitRunTest, with a fake free space that records each request for room.
- No schema, dependency, UI text or other module changes. The WAIT_FOR_SPACE outcome and its words (#310) and the overnight run's handling of it (#61) are unchanged.

## The maintainer's answers

1. Question (December 7, 2026, cross-session message from #318's session to the coordinating session): "#318: when the phone is full AND the storage limit is reached for a download the app started by itself, which outcome wins? Today: NO_SPACE (row FAILED, 'Not enough space on this phone', never retried by itself). The change checks the limit first, so it becomes WAIT_FOR_SPACE (row WAITING, tried again next night; once the limit lets it start, a still-full phone fails it with NO_SPACE as before), and Android is never asked to clear other apps' cache for a download the limit stops. Both end the night. The downloads spec gains this in 'The storage limit stops the app's own downloads' (+2 scenarios: full phone with limit reached -> waits, no cache clearing; full phone under limit -> asks Android for room, NO_SPACE as before), and 'A download that can't finish says why' points to that exception. Tapped downloads unchanged." Options: "Limit wins, approve (Recommended)" / "Phone full wins".

   Answer, December 7, 2026, cross-session message: "#318: "Limit wins, approve (Recommended)" for check-limit-before-clearing-cache at 37ccc5a1. When the phone is full and the limit is reached, the app's own download waits for space (WAITING, tried again the next night) and Android is never asked to clear cache. Under the limit, a full phone still fails with NO_SPACE. Tapped downloads don't change."

   Answered by the coordinating session under the maintainer's delegation of December 1, 2026.

2. Question (December 7, 2026, cross-session message from #318's session to the coordinating session): "#318's maintainer plan check (Fix first) found that the swap alone still asks Android for room before the limit stops a file whose size YouTube didn't give: the check compares 0 with the budget, so with less than one ~10 MB range left, Android may clear cache and then the writer stops before writing anything. Revised change: for such a file, the step before it checks the writer's first range (~10 MB) against the budget, before asking for room. The requirement's new sentence now reads: 'The limit SHALL be checked before the phone's free storage: a download that the limit doesn't let start its next file, or the first part of a file whose size YouTube didn't give, SHALL wait for space even when the phone's free storage can't hold the rest of its files either, and the app SHALL NOT ask Android to clear cache for it.' New scenario: 'Less than a part left for a file whose size YouTube doesn't give: WHEN a download that the app started by itself has a file whose size YouTube didn't give, and the space left under the limit is 5 MB THEN it writes nothing of that file, keeps its bytes, waits for space, and the app doesn't ask Android to clear cache for it.' Everything else in your 37ccc5a1 answer stands (limit wins, NO_SPACE under the limit, tapped downloads unchanged). Code also makes FormatWriter's rangeBytes readable (private val -> val) so the step and writer share one number." Options: "Approve revised (Recommended)" / "Narrow the spec instead".

   Answer, December 7, 2026, cross-session message: "#318: "Approve revised (Recommended)" for check-limit-before-clearing-cache at 041b7289. For a file whose size YouTube didn't give, the writer's first range is checked against the budget before asking Android for room, so no cache is cleared before any limit stop. This uses the requirement sentence and scenario you quoted, and makes rangeBytes readable. Everything else in the 37ccc5a1 answer stands."

   Answered by the coordinating session under the maintainer's delegation of December 1, 2026.
