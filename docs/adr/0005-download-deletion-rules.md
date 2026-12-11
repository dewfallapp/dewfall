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

## Note, December 7, 2026: the deletion rules and their settings (#64)

The delete-watched-downloads OpenSpec change built the rules above and their two settings on the Settings screen's Cleanup card. The coordinating session answered its questions under the maintainer's delegation of December 1, 2026, in cross-session messages on December 7, 2026, as its proposal and pull request quote. The cleanup spec holds the rules. As built:

- **"The next night", the default.** A run of the overnight work that starts between 18:00 and 06:00 in the phone's time zone deletes a download marked watched at least 3 hours before the run's reference time; a run at any other hour needs 24 hours, so a phone that only charges in the day still cleans up, a day later. Answer 11: "A run starting between 18:00 and 06:00 phone-local time deletes a download marked at least 3 h earlier. A run at any other hour deletes one marked at least 24 h earlier, so a phone that only charges in the day still cleans up, a day later."
- **A night's later runs count from its first.** A stopped job runs again at once, so a night holds many runs. Each night run counts from the start of the night's first night run, which the overnight work keeps in `cleanup-night`, so a later run never deletes more than the first would have. The one exception is a full or failing disk: when the night's first run can't save its start, it deletes nothing, and the night's next run counts from its own start, as ADR 0012's note says and answer 19 accepted. A day run counts from its own start.
- **"After a week"** is 7 days from the mark, and **"Never"** deletes no watched download.
- **"Right away" runs outside the overnight job.** This changes the note of November 26 above, "Cleanup still runs only in the overnight job". A watched download goes as soon as the player no longer holds it: another video opens, the mini player is closed, or playback ends with the app. It runs at any time, on any network, charging or not, because it only deletes local files and rows and sends nothing. Choosing it deletes every such download at once, and a download watched by streaming while it ran goes as soon as it finishes. Answer 3: "Yes, accept."
- **Android stopping the player counts as letting go.** When Android stops the player of a paused video in the background, "Right away" may delete that download, and the next play streams, or fails offline. Answer 15: "Android stopping the player of a paused video counts as the player letting go, like closing the mini player. ... I accept it because "Right away" is opt-in, not the default, and the video is already past 90 percent."
- **A watched video downloaded again** is never deleted by the watched rules, because its mark is older than its download; only the two-week switch, or the user, removes it.
- **The two-week switch**, off by default, clears a finished download that is unwatched, or watched before it was downloaded again, that finished at least 14 days before the run's reference time and whose watch state didn't change in those 14 days.
- **Never deleted:** a kept video, the video the player holds, and anything while the settings, the database or the night's record can't be read.
- **A known risk.** A settings file that can't be parsed is replaced with empty settings, as [ADR 0013](0013-small-settings-in-datastore.md) decided, so a user who chose "Never" gets "The next night" back, and their watched downloads that aren't kept go the next night. Answer 6: "Yes, accept the risk". A follow-up issue is drafted for a cleanup that skips the run after such a reset.

## Note, December 7, 2026: the app tells the user when its downloads wait for space (#310)

The note of December 2, 2026 (#63) left a wait below the limit, and a wait while the space or the limit can't be read, untold until #310. The say-when-downloads-wait-for-space OpenSpec change closes that gap, and the coordinating session answered its questions under the maintainer's delegation of December 1, 2026, in cross-session messages on December 7, 2026, as its proposal and pull request quote. Nothing about what the limit stops or deletes changes: nothing is deleted to make room.

- **The user is told every time.** While the app's own downloads wait for space, below the limit and while the space can't be read included, each of them says "Waiting for space", the inbox shows a banner with "Raise limit" and "Manage downloads", the Downloads screen's card shows its message, and one silent "Downloads paused" notification shows once per wait. So the app's own downloads never stop at the limit without telling the user.
- **One wait until room comes back.** The wait ends only when room may have come back: a download of the app's that met the limit writes new bytes, one of the app's downloads finishes, the user chooses a higher limit, a download that holds bytes is cancelled or removed, by the user or by #64's cleanup, or none of the app's downloads is left to wait (answer 10). A wait that goes on across nights is one wait, so a notification the user swiped away stays away (answer 7).

The downloads spec's "The app says when its own downloads wait for space" holds the rules, and docs/architecture.md's "The wait for space" describes the code.

## Note, December 11, 2026: a raise ends the wait only above the limit its downloads met (#331, #340)

The note of December 7, 2026 (#310) lists "the user chooses a higher limit" among the events that end the wait for space. The OpenSpec change end-space-wait-by-its-limit narrows it: each wait now keeps the highest storage limit that the app's own downloads met during it, and a limit the user chooses ends the wait only when it is above that one, or, when none of its downloads could read the limit, when it is higher than the one before. A raise to a limit no higher than the one the downloads met makes no room, since their bytes only grew during the wait, so the wait goes on and the app posts no new "Downloads paused" for the same lack of room. While the chosen limit is above the wait's, the wait counts as over even when the write that ends it failed, and the app ends it later with no second raise. Nothing about what the limit stops or deletes changes: nothing is deleted to make room.

The coordinating session accepted this on December 11, 2026, in a cross-session message, under the maintainer's delegation of December 1, 2026. Question 1: "(Users would see) PR A: each wait records the highest storage limit its downloads met (`limit_bytes`) and an AUTOINCREMENT ID. A higher limit ends the wait only when it is above that limit (or any raise when the downloads met no readable limit). So lowering 10 GB to 5 GB and then raising to 8 GB no longer ends the wait (no room under 8 either), and no new "Downloads paused" posts for the same lack of room. Retry: while the limit is above the wait's, the rows/banner/notification count the wait as over, and the notice ends the record, retrying every 30 s and at each process start, no second raise (#340), for Settings and import. Accept? Options: "Accept (Recommended)" / "Keep any raise ending the wait (then the limit compare only drives the retry)"." Answer: "Accept." Question 2: "(ADR) PR A changes ADR 0005's note of Dec 7, 2026 ("the user chooses a higher limit" ends the wait) and ADR 0013's note of Dec 8, 2026 (a higher limit from a file ends the wait) to "a limit above the highest one the downloads met"; dated notes in both ADRs. Accept? "Accept (Recommended)" / "No"." Answer: "Accept."
