# Proposal

## Why

Before each file of a download, the app asks Android to make room for the rest of the download's files, and Android may clear other apps' cache to make it. Only after that does the app check the storage limit for a download that it started by itself. So a download of the app's that the limit stops can still make Android clear other apps' cache, and then write nothing (#318, from CodeRabbit's review of PR #315). Since #60, this can happen every night.

## What Changes

- For a download that the app started by itself, the storage limit is checked first, before each file. The app asks Android to make room only for a file that the limit lets start. So Android never clears cache for a download that the limit stops.
- When the phone is full and the limit is reached too, such a download waits for space, as the limit says, instead of failing with "Not enough space on this phone". Today it fails. Both end the night's downloads, as the background-sync spec says, but a download that waits is tried again on the next night, and a failed one is not.
- A download that the user taps is unchanged: the limit doesn't apply to it, and the free space check runs as before.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `downloads`: "The storage limit stops the app's own downloads" says that the limit comes first, that such a download waits even when the phone is full too, and that the app doesn't ask Android to clear cache for it. "A download that can't finish says why" points to that exception for "Not enough space on this phone".

## Impact

- `:core:download`: the order of the two checks in VideoDownloader's step before each file, and its tests in StorageLimitRunTest, with a fake free space that records each request for room.
- No schema, dependency, UI text or other module changes. The WAIT_FOR_SPACE outcome and its words (#310) and the overnight run's handling of it (#61) are unchanged.
