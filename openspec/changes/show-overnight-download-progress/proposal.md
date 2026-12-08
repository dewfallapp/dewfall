# Proposal

## Why

Phase 7's roadmap asks for a "Notification with progress while downloads run" ([#62](https://github.com/dewfallapp/dewfall/issues/62)). The downloads that the user taps already show "Downloading a video" with a percent, because Android gives their job a notification. The downloads that the app starts by itself at night show nothing while they run: the background-sync spec's "The app's downloads work quietly" says so, and ADR 0012 leaves the notification to #62. A user who plugs in at night and looks at the phone can't tell whether new videos are coming. The design brief's "Download notification" screen (NotifRun) shows overnight progress.

## What Changes

- **A progress notification for the app's own downloads.** While the app's overnight run downloads a video, the app posts one silent notification in its "Downloads" channel: the title "Downloading new videos", the text "Video 3 of 6, 45%", and a progress bar for the video that downloads. 6 is the run's videos that already ended plus the app's downloads that still wait or run. The percent is left out, and the bar moves without an end, while the video's size is unknown. It updates only when the video, the count or the percent changes, at most once a second, and never makes a sound.
- **It shows only while a download of the app's runs.** It shows from the first progress of the run's first download, not during the check for new videos or cleanup. It goes when the run ends, when Android stops it, when the run gives way to a download that the user tapped (which shows its own notification), and when the app's downloads wait for space, where "Downloads paused" shows as today.
- **It names no video.** It holds no title, channel name or ID, unlike the design mock, which shows the video's title. It shows the current video's percent where the mock shows "1.4 of 2.8 GB", because a video's size isn't known before its links are. On the lock screen, when the user hides sensitive notification content, it shows only "Downloading new videos". The count and the percent are a third exception to the user-data rule, like #310's limit and count.
- **The user can swipe it away.** It isn't ongoing on any Android version. Once swiped, it stays away for the rest of that run, and the next run shows it again. A notification that an ended process left behind goes at the process's next start.
- **Tapping it opens the Downloads screen.**
- **No permission request.** The app still never asks for the notification permission. Without it, Android shows nothing and the downloads run as today.
- **The overnight work stays a plain job.** The run posts a plain notification. The worker never becomes a foreground service. ADR 0012 gets a dated note.
- **Unchanged:** the user's tapped downloads keep their job notification, "Downloading a video", as it is. "Downloads paused" doesn't change.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `downloads`: new requirements for the overnight progress notification: what it says, when it shows and goes, privacy and the lock screen, swiping it away, a notification left by an ended process, and no permission request. "A notification shows while a download runs" no longer says that the app's own downloads get no notification.
- `background-sync`: "The app's downloads work quietly" allows the progress notification, and its "No notification" scenario changes to match.

## Impact

- `:core:download`: a new notice for the app's run, its Android notification (ID 2003, the "Downloads" channel, a public version for the lock screen, a tap that opens the Downloads screen through `AppScreens`), and the runner's app path, which tells the notice which video of how many runs and when its turn ends. `QueueAppDownloads` in `OvernightWork.kt` passes the notice to the runner. The overnight work's scheduling doesn't change.
- `:core:data` and `:core:database`: one count of the app's downloads that wait or run, with a DAO test. No schema change.
- `:app`: `DewfallApplication` takes a leftover progress notification away at the process's start.
- Docs: ADR 0012's dated note, docs/architecture.md, PRIVACY.md's download notification section, AGENTS.md's user-data rule (a third exception) and openspec/config.yaml's context, which repeats it.
- No new dependency and no new permission.
