# Proposal

## Why

The "Downloads paused" notification (#310, PR #328) posts once when the app's own downloads begin to wait for space and is never updated, so its count of waiting videos and its storage limit can go stale while it shows (#337). A hand check of #67 on December 8, 2026 saw it: after "Download now" on one of two waiting rows, the inbox banner said 1 video and the notification still said 2. The same happens when a video joins or leaves the wait, or when the user lowers the limit. PR #328's maintainer merge check noted it too.

## What Changes

- **The notification follows the wait while it shows.** When the count of the app's own downloads that wait, the storage limit, or which of its three sentences applies (at the limit, near it, or the storage can't be checked) changes, the app updates the notification in place: same notification, no sound or vibration, same place among the notifications and the same time shown. "Raise limit" comes and goes with the sentence, as when it was posted.
- **A swiped notification stays away.** The app updates only a notification that still shows. Once the user swiped it away, no change during the same wait brings it back, as the spec already says for opening the app and later tries.
- Nothing new is shown or kept: the notification holds the same limit and count that AGENTS.md's second exception to the user-data rule allows.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `downloads`: "A notification says when the app's own downloads wait for space" gains the update in place and its scenarios.

## Impact

- `:core:download`: SpaceWaitNotice remembers what it last showed for which wait and updates the notification when the wait changes while it shows; AndroidSpaceWaitNotifications reads whether it still shows and keeps the first post's time on an update. Unit tests, and a hand check on an emulator.
- docs/architecture.md's "The wait for space".
- One pull request, which closes #337 and archives this change as its last commit. It starts after the pull request of the OpenSpec change end-space-wait-by-its-limit (#331, #340) merges, because it uses that change's wait ID.
