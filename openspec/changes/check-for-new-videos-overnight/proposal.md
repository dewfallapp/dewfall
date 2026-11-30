# Proposal

## Why

New videos reach the inbox only when the user taps "Check for new videos" or opens a channel page. Phase 7's goal is that the user plugs the phone in at night and finds new videos waiting in the morning, so the app must check its channels by itself while the phone charges on Wi-Fi ([#59](https://github.com/dewfallapp/dewfall/issues/59)). This is the first task of Phase 7: the overnight downloads (#60), their retries (#61), their notification (#62) and the fallback on app open (#67) build on it.

## What Changes

- **A check the app runs by itself.** While the phone charges on an unmetered network, such as home Wi-Fi, the app runs the same check for new videos that the inbox's button starts, at most once every 12 hours. Android picks the moment, so the app doesn't have to be open, and the check goes on after a restart or an app update. The first one comes no sooner than an hour after the app first opens with this change, so opening the app still sends no request.
- **It stops when the conditions end.** When the phone is unplugged or leaves the unmetered network during a check that the app started, the check stops and sends no more requests. What it saved stays saved, and the next check comes when the conditions hold again.
- **A long check goes on where it stopped.** Android ends a background job after about 10 minutes. When that, an unplug, the end of the app's process or a failure stops the app's check, its next run starts with the channel after the last one whose answer it kept, and ends at the last channel, so each channel is asked for about once per check, however many runs it takes.
- **One check at a time.** When the app's check is due while the user's check runs, it doesn't start a second one. While the app's check runs, the inbox's button can't be tapped, as for any running check.
- **The inbox shows it.** While the app's check runs and the inbox shows, the line under "Dewfall" reads "Checking for new videos", as for a tapped check. When the app's check can't reach YouTube, the inbox shows no banner, because the app tries again by itself later.
- **No downloads yet, and no notification.** This change only saves the new uploads, so they show in the inbox. Downloading them comes with #60, and a progress notification with #62. When a check that the app started fails, it waits for the next time; growing waits between tries come with #61.

## Capabilities

### New Capabilities

- `background-sync`: the work the app runs by itself in the background, starting with the check for new videos: when it runs, what stops it, and how it shares the check with the user's.

### Modified Capabilities

- `inbox`: the button's requirement no longer says nothing else starts a check, the running line shows any check, and the banner shows only for a check the user asked for.
- `subscriptions`: a check for new videos may start after the channel where the app's last check stopped, and a tap right after the app's check was cancelled may overlap that check's last request and save for a moment.

## Impact

- `:core:data`: UploadsChecker gains a suspend function for the background job, which starts a check or waits for the one that runs, returns how it ended, and stops a check it started when its caller is cancelled, unless the user asked for that check too. The check's state shows a failure only when the user asked for the check. JVM tests in UploadsCheckerTest.
- `:core:download`: the overnight worker, a periodic WorkManager work with unmetered and charging constraints, its request and its scheduling, made by the existing worker factory, with JVM tests. `:core:download` holds it because Phase 7's overnight downloads will run the download runner in the same worker, as ADR 0010 planned.
- `:app`: DewfallApplication schedules the work as the process starts, keeping a schedule that exists.
- Docs: a new ADR for the overnight work, docs/architecture.md (the check, the jobs, `:core:download`'s row), docs/testing.md (hand checks), AGENTS.md's line on `:core:download`.
- No new dependency and no schema change. The check's requests go only to YouTube, through the YouTube layer, as the tapped check's do. Nothing new is logged beyond constant text and counts.

## The maintainer's answers

On November 30, 2026, in the coordinating session's question dialog, the maintainer answered three questions:

1. "#59: how often may Dewfall check your channels by itself, while charging on Wi-Fi?" Answer: "Every 12 hours (Recommended)". The option said: "at most once per 12 h, counted from the end of the last check, so a phone charged every night checks every night even if a daytime charge on Wi-Fi ran one. One request (two for most channels) per subscribed channel each time."
2. "#59: when the check Dewfall runs by itself can't reach YouTube, should the inbox show the 'Couldn't check for new videos' banner?" Answer: "No banner, show it running (Recommended)". The option said: "while the app's own check runs and the inbox is open, the line reads "Checking for new videos" as for a tap; if it fails, no banner, since the app tries again later by itself. If you tapped "Check for new videos" during it, the banner shows as for any tapped check."
3. "#59: approve the OpenSpec change check-for-new-videos-overnight? A periodic background check, only while charging on an unmetered network, first run no sooner than 1 h after the app's first start with this version; it stops if unplugged or off Wi-Fi, keeping what it saved; a tap during it joins it; a failed one waits for the next period. No downloads, notifications or retries yet (#60, #62, #61). It uses your two answers above." Answer: "Approve (Recommended)". This is the approval that AGENTS.md's "Spec first" asks for.

After the first plan check, the spec gained "The app's check goes on where it stopped" and "A tapped check asks for every channel", and the scenario "Mobile data or a metered network" became "A metered network, such as most mobile data plans". Later on November 30, 2026, in the coordinating session's question dialog, the maintainer approved that addition:

4. "The maintainer subagent won't accept OpenSpec approvals that I give for you, because AGENTS.md says only your own words count. #65 is blocked, and #59 and #181 will hit the same thing. Do you approve these three spec changes yourself? (1) #65 keep-videos at 614f0e57: the Keep design you already approved, plus the time each video was kept, stored on the phone only and never backed up; the spec text moves into the cleanup, player and downloads areas; PRIVACY.md lists kept videos; the mark leaves the phone only in an export file you choose. (2) #181 fetch-video-page-once: a fetched video page stays in memory up to a minute, so opening a video fetches it once (about half the data). (3) #59 addition: the overnight check carries on from the channel where Android stopped it, so each channel is asked once per check." Answer: "Approve all three (Recommended)".

After the reviewer's first round, the maintainer answered two more questions on November 30, 2026, in the coordinating session's question dialog:

5. "#59: the overnight check runs on any network Android calls unmetered: Wi-Fi not marked metered, Ethernet, and the rare mobile plans (some 5G) that the carrier marks unmetered. Your earlier answers said Wi-Fi, and the spec you approved said 'no check on mobile data'. Which should it be?" Answer: "Any unmetered network (Recommended)". The background-sync spec's scenario "A metered network, such as most mobile data plans" follows it.
6. "#59: approve one more spec change? The subscriptions spec says a check asks for every channel and only one check runs at a time. With the overnight check: (a) a run the app starts by itself may start after the channel where its last one stopped (the resume you approved), and (b) when the app's check is cancelled (phone unplugged) and you tap 'Check for new videos' right away, the cancelled check's last request and save may finish while your new check starts, for a moment. No behavior change from what's built; this makes the subscriptions spec say so, so the specs don't contradict each other." Answer: "Approve (Recommended)". The subscriptions delta follows it.
7. Later on November 30, 2026, in the same dialog: "#59: approve a one-line wording fix in the background-sync spec? The scenario 'A new install while charging' said 'no request leaves the phone in the first hour', which is wrong if you search or play in that hour. It now says 'no request leaves the phone in the first hour because of the opening', as the inbox spec's 'Opening the app sends nothing' already says. No behavior change." Answer: "Approve (Recommended)".
8. After the reviewer's third round, later on November 30, 2026, in the same dialog: "#59: one last batch of spec wording. The reviewer found that while Dewfall's own check runs, the inbox's 'Check for new videos' button is greyed out (as for any running check), so the 'tap during the app's check joins it' parts you approved can't happen. Recommended: keep the button greyed out and drop those parts. The batch also names exceptions the living specs didn't allow for: (1) opening the app can start the app's own check if it's already overdue, such as after a force stop or if the process ended mid-check, and the inbox then reads 'Checking for new videos'; after clearing app data the first check waits an hour again; (2) after the process ends mid-check, the app's own check may go on where it stopped, and the saved 'where it stopped' channel ID lives on the phone (never backed up, listed with what Dewfall keeps); (3) the inbox's privacy rule and the 'can't reach YouTube' banner rule name the app's own check (no banner for it); (4) 'each channel once per check' becomes 'about once': a channel whose answer was on its way when Android stopped the run is asked again; (5) 'one check at a time' points to the brief overlap after a cancel you approved. No behavior change from what's built and tested." The options were "Keep it greyed out; approve the batch (Recommended)" and "Make the button work during the app's check". Answer: "Keep it greyed out; approve the batch (Recommended)". It replaces the tap during the app's check in answer 2's option and answer 3, and the specs follow it.
