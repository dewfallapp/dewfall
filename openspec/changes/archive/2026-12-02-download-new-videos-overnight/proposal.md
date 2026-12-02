# Proposal

## Why

Since #59, the app checks its channels by itself while the phone charges on an unmetered network, so new videos reach the inbox overnight. They still don't download. Phase 7's goal is that the user plugs the phone in at night and finds new videos ready to play offline in the morning, so the app must download them by itself, and only while the phone charges on an unmetered network ([#60](https://github.com/dewfallapp/dewfall/issues/60), the roadmap's decision 7).

## What Changes

- **The app downloads by itself.** After the overnight work's check, the app queues every video that the inbox shows and that never had a download in Dewfall, and downloads them one at a time, newest first, in the same overnight work, so only while the phone charges on an unmetered network. Each download keeps the same files, quality and thumbnail as a tapped one.
- **Removed means removed.** A video whose download the user cancelled or removed, or that had a download before, is never queued by the app again. Watched videos, live streams, premieres and Shorts aren't in the inbox, so the app never queues them.
- **The user goes first.** A download the user asks for, or one that goes on by itself after a tap, runs before the app's own. When one comes while the app downloads, the app's download stops within a moment, keeps its bytes, and waits until the user's downloads are done.
- **A stop never strands them.** A swipe from the recent apps, Force stop or the end of the app's process during the app's downloads doesn't pause them: they go on from their bytes the next time the conditions hold, after Force stop once the app was opened. A Stop during the user's download pauses only the user's downloads.
- **It stops when the conditions end.** When the phone is unplugged or leaves the unmetered network, the app's download stops, keeps its bytes, and goes on from them the next time the conditions hold, without checking for new videos again in the same night.
- **What the user sees.** A video the app queued says "Waiting to download", as any waiting download does, until it runs. On the Downloads screen the user can pause it, which keeps it paused, or cancel it. A tap that goes on with a paused one, or tries a failed one again, makes it the user's download, which starts at once on any connection. The channel page's card gets the design's words back: "New videos download overnight while your phone charges." and "Subscribe and this channel's new videos download overnight with the rest."
- **Quiet, for now.** The app's downloads show no notification: #62 adds the overnight progress notification. A download of the app's that waits for a connection or for YouTube waits for the next night: #61 adds retries. The storage limit, which stops downloading instead of deleting, comes with #63, in the same download path.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `background-sync`: the app's overnight work now also downloads the inbox's videos that never had a download, after its check, with the user's downloads first, goes on where it stopped without checking again, and a stop by the user doesn't pause the app's downloads.
- `downloads`: the queue's order puts the user's downloads before the app's own, a Stop pauses only the user's downloads, and a download that the app started runs without a notification.
- `subscriptions`: the channel page's subscription card says that new videos download overnight.

## Impact

- `:core:database`: the `downloads` table gets a column that marks a download the app started by itself, and a new table of the videos that ever had a download. The database stays at version 1, as AGENTS.md allows before the first public release, so no migration. New DAO queries with DAO tests on an emulator.
- `:core:data`: DownloadQueue's claim, reset and "a download waits" read either the user's downloads or the app's, a new write queues the inbox's videos for the app, and a tap that goes on with an app's download makes it the user's. JVM tests.
- `:core:download`: DownloadRunner gains a run for the app's downloads, which waits for its turn and yields to any run of the user's; OvernightWorker runs it after the check, and skips the check when its own check already ended this night. JVM tests.
- `:feature:channel-page-ui`: two strings, and the screenshot reference images that show them.
- Docs: dated notes in ADR 0012 and ADR 0010, docs/architecture.md (the queue, the overnight work, the tables), docs/testing.md (hand checks), PRIVACY.md (the list of videos that had a download, the downloads the app runs by itself, and that they show no notification), the roadmap's Phase 7 status if needed.
- No new dependency. The app's downloads send the same requests as a tapped download, to YouTube and its media hosts through the YouTube layer, and to YouTube's image hosts for the thumbnail, as ADR 0011 allows. Logs stay constant text and counts.
- Left to their own issues: WorkManager's jobless race for the overnight worker (#288, whose swipe part this change settles for the app's downloads); retries (#61); the notification (#62); the storage limit (#63); the morning's "Missed last night" offer and "Queued for tonight" words (#67).

## The maintainer's answers

Answered by the coordinating session under the maintainer's delegation of December 1, 2026, in a cross-session message on December 2, 2026, to four choices about this change at commit 3fc08ff4:

1. "#60: which videos: (a) every video the inbox shows, so a new subscription or Takeout import downloads each channel's 2 latest; (b) only videos published after subscribing; (c) only the inbox's new ones, not old ones the user started." Answer: "(a) every video the inbox shows".
2. "Never again: (a) a video that ever had a download, whoever asked and however it ended (cancelled, removed, failed, paused), is never queued by the app again; (b) only videos the app itself queued before." Answer: "(a) a video that ever had a download, whoever asked and however it ended, is never queued by the app again".
3. "What a queued video shows: (a) the existing "Waiting to download" with no button; "Queued for tonight" and "Missed last night / Download now" come with #67; (b) add "Queued for tonight" now." Answer: "(a) the existing "Waiting to download"; "Queued for tonight" and "Missed last night" come with #67".
4. "Channel page card: (a) restore the design's words now; the unsubscribe dialog keeps its inbox words until cleanup (#64); (b) leave both as they are." Answer: "(a) restore the design's words now; the unsubscribe dialog keeps its inbox words until #64".

The approval of the OpenSpec change that AGENTS.md's "Spec first" asks for, in the same message: "Approved."

After the maintainer subagent's first plan check, the change at commit 476dab2c kept the app's own downloads out of the stop check, and queued only in a run whose check ran and ended. The coordinating session approved both under the same delegation, in a cross-session message on December 2, 2026:

5. "Stops (new background-sync requirement "A stop by the user leaves the app's downloads for later", and the downloads spec's Stop sentence) ... the app's own downloads stay out of the stop check altogether. A swipe, Force stop or any end of the process during them never pauses them ... A Task Manager Stop or Force stop during the user's download pauses only the user's downloads, and the app's waiting ones stay "Waiting to download"." Answer: "Yes. The app's own downloads stay out of the stop check: a swipe, Force stop or any end of the process never pauses them, and they go on from their bytes the next time the phone charges on an unmetered network after Android lets the app run. A Stop pauses only the user's downloads."
6. "When the app queues: only in a run whose own check ran and ended. A later run that only goes on with the downloads ... queues nothing new." Answer: "Yes. The app queues only in a run whose own check ran and ended. A run that only goes on with downloads queues nothing new."

After the maintainer subagent's second plan check, the coordinating session answered one more question under the same delegation, in a cross-session message on December 2, 2026:

7. "The stop change also changes ADR 0010's decision: ADR 0010 says a stop by the user pauses every waiting and running download, and a dated ADR 0010 note for #60 will narrow that to the user's downloads, keeping the app's own downloads out of the stop check (no run record for the app's runs, `hasDownloading()` and `pauseQueued` read only the user's rows). Do you approve changing ADR 0010's decision that way, with the OpenSpec change as it stands at e73f7c39?" Answer: "Yes, approved: change ADR 0010's decision so a stop by the user pauses only the user's downloads, keeping the app's own downloads out of the stop check, with a dated ADR 0010 note for #60, and the OpenSpec change as it stands at e73f7c39."

After the maintainer subagent's third plan check, the coordinating session approved a third batch at commit 051e088e under the same delegation, in a cross-session message on December 2, 2026:

8. "Newest first across nights: the app's claim orders all of its waiting rows by publish time, newest first, whichever night queued them, so a new upload never waits behind an import's backlog." Answer: "Yes: the app's claim orders all its waiting rows newest first by publish time, whichever night queued them."
9. "Leaving the network: ... when Android stops the app's work first (unplug, or leaving the unmetered network), the app's downloads go on the next time the phone charges on an unmetered network, with no new check; when the download sees its connection drop first, as can happen when the phone leaves Wi-Fi, they go on after the app's next check, 12 h or more later, until #61's retries." Answer: "Yes: the spec names both outcomes of leaving the network; a download that saw its connection drop first waits for the app's next check until #61's retries."
10. "No room: a download of the app's that fails with "Not enough space on this phone" ends the app's downloads for the night, so the rest stay "Waiting to download" instead of each failing (and never being queued again)." Answer: "Yes: "Not enough space on this phone" ends the app's downloads for the night, and the rest stay waiting."
11. "While the user's download waits out its own retry, the app's downloads may run until that try starts." Answer: "Yes: while the user's download waits for its own next try, the app's may run until that try starts."

After the maintainer subagent's fourth plan check, the coordinating session approved one more requirement at commit eafe564f under the same delegation, in a cross-session message on December 2, 2026:

12. "New background-sync requirement "A queued video that leaves the inbox isn't downloaded": before each download of its own, the app removes every download it queued that still waits and whose video the inbox no longer shows (unsubscribed channel, marked watched, watched by streaming), with any bytes it has, and never queues that video again. Paused or failed downloads of the app's stay as they are." Answer: "Yes: before each of its own downloads, the app removes every download it queued that still waits and whose video the inbox no longer shows, with its bytes, and never queues that video again; the app's paused or failed downloads stay as they are."

After the maintainer subagent's fifth plan check, the coordinating session approved one more change at commit fccb8ea0 under the same delegation, in a cross-session message on December 2, 2026:

13. "MODIFIED: "Downloading" lists first the ones the user asked for, in the order asked, then the ones the app queued by itself, newest first (the order they run in). ... Also two existing swipe scenarios now say "a download the user asked for"." Answer: "Yes: "Downloading" lists the user's downloads first, in the order asked, then the app's, newest first, the order they run in; and the two swipe scenarios say "a download the user asked for"."

After the maintainer subagent's sixth plan check, the coordinating session approved three more changes at commit bf94e26c under the same delegation, in a cross-session message on December 2, 2026:

14. "Keep wins over the removal ...: the app doesn't remove a waiting download of a video the user keeps, even when it leaves the inbox, and goes on downloading it." Answer: "Yes: Keep wins; a waiting download of a kept video stays and finishes on a night when the conditions hold, even after the video leaves the inbox."
15. "Downloads spec scenario "Stopped from the Task Manager" now says "a download the user asked for"." Answer: "Yes: "Stopped from the Task Manager" says "a download the user asked for"."
16. "Downloads spec "A download can be paused and go on": "Pausing a download SHALL let the next one in the queue start" becomes "...the next one in the queue that can run start: a download the app queued by itself runs only as the background-sync spec says."" Answer: "Yes: pausing lets the next download that can run start; the app's own run only as the background-sync spec says."

Every answer from 1 to 16 was answered by the coordinating session under the maintainer's delegation of December 1, 2026.

After the reviewer's first round, the coordinating session approved one more sentence under the maintainer's delegation of December 1, 2026, in a cross-session message on December 2, 2026:

17. "Proposed addition to that requirement: "After WorkManager's race at a new process's start, which #288 fixes, a second end of the app's process during that run MAY leave the app's downloads until the app's process next starts." No behavior change; it makes the living spec match the build until #288. Approve?" Answer: "Yes: add "After WorkManager's race at a new process's start, which #288 fixes, a second end of the app's process during that run MAY leave the app's downloads until the app's process next starts." as a known gap until #288."
18. "OpenSpec's validator rejected it inside the existing requirement (over 500 characters), so it is its own requirement, "A second end of the process can hold the app's downloads until #288", with your sentence word for word, plus "They SHALL then go on from their bytes the next time the phone charges on an unmetered network." ... and a scenario "Two ends of the process in one night"." Answer: "Yes: the #288 gap as its own requirement, with "They SHALL then go on from their bytes the next time the phone charges on an unmetered network." and the scenario "Two ends of the process in one night"." The same message added: "Make "then" clearly mean after the app's process next starts, so the two sentences don't read as contradicting each other." So the sentence reads "Once the app's process starts again, they SHALL go on from their bytes the next time the phone charges on an unmetered network."

After the reviewer's second round, the coordinating session approved one more narrowing under the maintainer's delegation of December 1, 2026, in a cross-session message on December 2, 2026:

19. "The downloads spec's "Cancelling a download" says "A running download SHALL stop within a few seconds, and the next one in the queue SHALL start." and its scenario "...the next waiting download starts...". During the day an app's waiting row doesn't start. Proposed MODIFIED text: "...and the next one in the queue that can run SHALL start: a download the app queued by itself runs only as the background-sync spec says.", and the scenario "...the next waiting download that can run starts...". No behavior change. Approve?" Answer: "Yes: cancelling starts the next download that can run; the app's own run only as the background-sync spec says, and the scenario says "the next waiting download that can run starts"."

After the reviewer's fifth round, the coordinating session answered one more question under the maintainer's delegation of December 1, 2026, in a cross-session message on December 2, 2026. Answered by the coordinating session under the maintainer's delegation of December 1, 2026:

20. "#60 question, for an answer under the delegation: the downloads spec's Stop sentence says "When the user stops Dewfall while a download runs, ... every download that the user asked for and that was waiting or running SHALL count as paused". With #60, "a download runs" can now be one of the app's own. In two cases a Stop then pauses nothing: (a) a user's tapped download whose job has started but waits a few seconds (7 s in the Android 17 check) for the app's run to step aside, before its run record exists; (b) a user's download waiting out a retry backoff while the app's download runs. On main, case (b) with nothing running pauses nothing too, because the sentence only applies "while a download runs". Proposal: narrow the sentence to "while a download that the user asked for runs", so a Stop during the app's own download behaves exactly as a Stop while nothing runs does on main today; the user's waiting download then goes on later by itself, on any connection, as a tapped download does. The other way is a code change: a marker for the app's run that the stop check reads, which reopens #60's decision that a Stop or swipe during the app's downloads pauses nothing. Options: "Narrow the wording (Recommended)" / "Pause in code"." Answer: ""Narrow the wording (Recommended)". The Stop sentence becomes "while a download that the user asked for runs". A Stop during the app's own download then behaves like a Stop while nothing runs does on main, and keeps #60's decision that a Stop or swipe during the app's downloads pauses nothing. The user's waiting download in cases (a) and (b) goes on later by itself, on any connection, as a tapped download already does under the accepted answers for #269 and #280. Add a scenario for each of the two cases, so the narrowed sentence is pinned."
