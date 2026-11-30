# Proposal

## Why

New videos reach the inbox only when the user taps "Check for new videos" or opens a channel page. Phase 7's goal is that the user plugs the phone in at night and finds new videos waiting in the morning, so the app must check its channels by itself while the phone charges on Wi-Fi ([#59](https://github.com/dewfallapp/dewfall/issues/59)). This is the first task of Phase 7: the overnight downloads (#60), their retries (#61), their notification (#62) and the fallback on app open (#67) build on it.

## What Changes

- **A check the app runs by itself.** While the phone charges on an unmetered network, such as home Wi-Fi, the app runs the same check for new videos that the inbox's button starts, at most once every 12 hours. Android picks the moment, so the app doesn't have to be open, and the check goes on after a restart or an app update. The first one comes no sooner than an hour after the app first opens with this change, so opening the app still sends no request.
- **It stops when the conditions end.** When the phone is unplugged or leaves the unmetered network during a check that the app started, the check stops and sends no more requests. What it saved stays saved, and the next check comes when the conditions hold again. If the user tapped "Check for new videos" during it, the check is the user's too, and goes on.
- **One check at a time.** When the app's check is due while the user's check runs, it doesn't start a second one. When the user taps the button while the app's check runs, no second check starts either.
- **The inbox shows it.** While the app's check runs and the inbox shows, the line under "Dewfall" reads "Checking for new videos", as for a tapped check. When the app's check can't reach YouTube, the inbox shows no banner, because the app tries again by itself later. A banner still shows when the user tapped the button for that check.
- **No downloads yet, and no notification.** This change only saves the new uploads, so they show in the inbox. Downloading them comes with #60, and a progress notification with #62. When a check that the app started fails, it waits for the next time; growing waits between tries come with #61.

## Capabilities

### New Capabilities

- `background-sync`: the work the app runs by itself in the background, starting with the check for new videos: when it runs, what stops it, and how it shares the check with the user's.

### Modified Capabilities

- `inbox`: the button's requirement no longer says nothing else starts a check, the running line shows any check, and the banner shows only for a check the user asked for.

## Impact

- `:core:data`: UploadsChecker gains a suspend function for the background job, which starts a check or waits for the one that runs, returns how it ended, and stops a check it started when its caller is cancelled, unless the user asked for that check too. The check's state shows a failure only when the user asked for the check. JVM tests in UploadsCheckerTest.
- `:core:download`: the overnight worker, a periodic WorkManager work with unmetered and charging constraints, its request and its scheduling, made by the existing worker factory, with JVM tests. `:core:download` holds it because Phase 7's overnight downloads will run the download runner in the same worker, as ADR 0010 planned.
- `:app`: DewfallApplication schedules the work as the process starts, keeping a schedule that exists.
- Docs: a new ADR for the overnight work, docs/architecture.md (the check, the jobs, `:core:download`'s row), docs/testing.md (hand checks), AGENTS.md's line on `:core:download`.
- No new dependency and no schema change. The check's requests go only to YouTube, through the YouTube layer, as the tapped check's do. Nothing new is logged beyond constant text and counts.
