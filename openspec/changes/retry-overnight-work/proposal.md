# Proposal

## Why

Since #60, a night whose check fails, or whose download waits for a connection, for YouTube or for space under the storage limit, ends the app's overnight work until its next period, 12 hours or more later. So a router that restarts at midnight, a short block by YouTube, or a storage limit that the user raises in the evening costs the whole night's videos. That includes a download that saw its connection drop before Android stopped the work. [#61](https://github.com/dewfallapp/dewfall/issues/61) and the roadmap's decision 7 ask for automatic retries with a growing wait between attempts.

## What Changes

- **The overnight work tries again.** When a run ends with its check failed, or with one of the app's downloads waiting for a connection, for YouTube or for space under the storage limit, the work runs again about 15 minutes later, then after 30 minutes, 1 hour, 2 hours and 4 hours. Each try still runs only while the phone charges on an unmetered network, so a try that falls due while the phone is unplugged waits for the conditions, as any run does.
- **A limit.** After five tries in a row that end the same way, the work waits for its next period, 12 hours or more later, as it does today, and the count starts again. A run that ends with nothing to try again, or a run that the phone's lack of room ends, starts the count again too. So a problem that lasts adds at most five runs before each 12-hour wait.
- **A failed check goes on.** A check that stopped because YouTube couldn't be reached, wasn't loading, or because the phone failed, no longer counts as this period's check. The next try goes on with it from the channel where it stopped, as a check stopped by Android already does. A check that went through every channel still counts for 12 hours, so the app still checks at most once every 12 hours.
- **No room ends the night, as before.** A download of the app's that fails with "Not enough space on this phone" still ends the night's downloads with no try, because each try would fail one more video, which the app then never queues again. The next period tries the next one.
- **Nothing the user sees changes.** No new words, notification or setting. A waiting download still says "Waiting to download". The log gains constant-text lines with the try's number and wait.
- **The user's downloads don't change.** Their own backoff, their 3 tries for YouTube and their jobs stay as they are.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `background-sync`: two new requirements for the work's tries and their limit; a failed check goes on at the next try instead of waiting 12 hours; a download whose connection dropped first goes on at the next try; the requirement that every wait ends the night is replaced by one that keeps only the case of no room on the phone.

The downloads spec needs no change: its storage limit says a download that waits for space waits "until the app's next overnight run tries it again", and a try is such a run.

## Impact

- `:core:download`: OvernightWorker's run records how it ended, keeps a count of tries in a row in a small file in noBackupFilesDir, and sets the next run's time with WorkManager's `setNextScheduleTimeOverride`, through an UPDATE of the unique periodic work `overnight`. `runForApp` tells a run that no room ended apart from the other waits. The check-ended file is written only after a check that went through every channel. JVM tests in OvernightWorkTest and AppRunTest.
- No change to `:core:data`, the database, the screens, the user's schedulers, or the request's interval and constraints. The request at each start of the process stays KEEP.
- Docs: a dated note for #61 in ADR 0012, docs/architecture.md's overnight work and storage limit sections, docs/testing.md's hand checks.
- No new dependency, and no new request: each try sends what a run sends today.
- Left to their own issues: WorkManager's jobless race for the overnight worker (#288), the overnight notification (#62), the storage-limit check order (#318), the waiting-for-space words (#310).

## The maintainer's answers

Answered by the coordinating session under the maintainer's delegation of December 1, 2026, in a cross-session message on December 7, 2026, to four choices about this change at commit 4eeba423:

1. "Approve the change as it stands at 4eeba423?" Answer: "Approve (Recommended)".
2. "NO_SPACE: "No try, ends the night as today (Recommended)" / "Try it too"." Answer: "No try, ends the night as today (Recommended)".
3. "A failed check: "Tries too, only a finished check counts for 12 h (Recommended)" / "Only downloads try; a failed check waits 12 h as today"." Answer: "Tries too, only a finished check counts for 12 h (Recommended)".
4. "ADR 0012's decision (success + override instead of a changed Result mapping), recorded in a dated note: "Approve (Recommended)" / "No"." Answer: "Approve (Recommended)".

After the maintainer subagent's first plan check, the coordinating session approved the changed spec under the same delegation, in a cross-session message on December 7, 2026:

5. "Do you approve the changed spec at 384281c7 ...? ... tries wait for a network that Android sees as connected to the internet; "A try that works" uses the next night's run; the 12-hour rule counts from the last check that reached the last channel." Answer: "Approve (Recommended)" for retry-overnight-work at 384281c7: tries only on a validated unmetered network while charging, with the reworded scenarios, the corrected "A try that works", and the 12-hour rule counted from the last check that reached the last channel.

Every answer from 1 to 5 was answered by the coordinating session under the maintainer's delegation of December 1, 2026.
