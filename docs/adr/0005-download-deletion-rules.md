# 0005. Download deletion rules

## Status

Accepted

## Context

Dewfall downloads new videos from the user's channels every night. Without cleanup, the downloads would keep growing until the phone runs out of space. The app needs rules for when a downloaded video is deleted, and for what happens when storage runs short.

Three questions shaped the rules.

**When does a video count as watched?** People often stop before the end screen, outro or credits. Requiring 100 percent would leave many finished videos marked as unwatched. About 90 percent is a starting value that can be tuned if users report problems.

**When is a watched video deleted?** Deleting it the next night gives the user a day to rewatch something or go back to a part they missed, so a file never disappears the moment a video ends. Cleanup also runs in the same overnight job as downloads, while the phone is charging, so the app does no file work during the day.

**What happens when storage is full?** An unwatched video is one the user still wants, and they may be counting on having it offline. Deleting it silently would break that trust. Stopping downloads is visible and easy to fix: the user watches or removes something, or raises the limit. The storage limit is a promise the app never breaks.

## Decision

- A video counts as watched at about 90 percent.
- By default, the following night's cleanup deletes watched videos.
- Users can change this to delete right away, after a week, or never.
- Users can mark any video as "keep", and cleanup never deletes it.
- Users set a storage limit. When the limit is reached, the app stops downloading. It does not delete unwatched videos to make room.
- When downloads stop because of the storage limit, the app always tells the user. It never fails silently.
- Clearing unwatched videos after two weeks is an optional setting.
- Subtitles of watched videos are saved separately and are not deleted with the video file, so search inside videos still works afterward.

## Consequences

- When the storage limit is reached, new videos stop arriving until space is freed.
- The planned way to tell the user is a banner at the top of the inbox saying downloads are paused because the storage limit was reached, with buttons to manage downloads or raise the limit. The overnight download notification says the same thing. Videos that did not download stay in the inbox and stream when tapped. The exact wording and layout are decided in the Phase 7 OpenSpec change.
- Search inside an old video still finds the moment. Tapping the result streams the video from there. Offline, the app shows the matching text with a few lines around it.
- Cleanup runs in the overnight background job, so it shares the same conditions as downloads: Wi-Fi and charging.

  Note, November 26, 2026: manual downloads don't share these conditions. A download the user taps runs right away on any connection, charging or not, as the maintainer chose for #54 and [ADR 0010](0010-download-engine.md) records. Cleanup still runs only in the overnight job.

## Note, December 2, 2026: the storage limit (#63)

The add-storage-limit OpenSpec change built the storage limit, and the coordinating session answered its questions under the maintainer's delegation of December 1, 2026, in cross-session messages on December 2, 2026, as its proposal and pull request quote. Two parts of the decision above change:

- **A download the user taps runs past the limit, and counts toward it.** The user asked for it then and there, so the limit doesn't stop it. Its bytes count in the space, so the app's own downloads wait sooner. Answer 1: "Yes. A download the user taps may run past the limit and counts toward it; add a dated note to ADR 0005 that says why (the user asked for it then and there) and that the app's own downloads still never pass it."
- **The app's own downloads never pass it.** A download the app starts by itself starts no file, and no part of about 10 MB of a file, that could take the space past the limit, counting the rest of its files and its thumbnail, a file whose size YouTube didn't give included, and one being written when the user lowers the limit stops before its next part (answers 6 and 8). While the settings can't be read, the app's own downloads wait (answer 9). Nothing is ever deleted to make room.
- **Until #310 lands, the app doesn't always tell the user.** The Downloads screen's storage card tells the user at or above the limit: "New videos won't download overnight until there's room." with "Raise limit" (answer 2). A download of the app's own that waits while the space is still below the limit, because the rest of its files doesn't fit, or while the space or the limit can't be read, goes untold until #310 adds the waiting row's words, the inbox banner and the notification. #310 is in Phase 7 and must merge before any release. The wait while the space or the limit can't be read rests on answers 8 and 9, which approved that the app's own downloads then wait, and the coordinating session added it to #310 with answer 8. Answer 7: "Yes, accept as a stopgap: until #310, a download waiting for space below the limit goes untold, ADR 0005's note says so, #310 stays in Phase 7 and must merge before any release, and #60 may merge before #310."

The downloads spec's "The storage limit stops the app's own downloads" and "A tapped download ignores the limit but counts toward it" hold the rules.
