## MODIFIED Requirements

### Requirement: A notification shows while a download runs
While a download runs in a job that Android gave a notification to, the app SHALL give it Dewfall's download notification, in its own notification channel named "Downloads", with the words "Downloading a video" and its progress. Android SHALL show it in the notification shade when the user allows Dewfall's notifications. The app SHALL NOT ask for that permission, so on Android 13 and later, where a new install starts without it, Android shows a download in the user-initiated job only in its Task Manager. A download that WorkManager starts while the app is in the background on Android 12 or 13, such as after a reboot, may run with no notification, because Android may refuse it a foreground service there. On Android 14 and later, a download that goes on by itself after the app's process ended may run in a backup job, because Android doesn't always start its user-initiated job again by itself, and Android doesn't list a backup job in its Task Manager, so without the permission it shows a backup job's download nowhere. While a backup job downloads, the app SHALL give it the same notification, which Android shows when the user allows Dewfall's notifications, SHALL NOT show it again during that run once the user swipes it away, and SHALL take it away when the run ends or the user-initiated job takes the download back. If the process ends during a backup run, its notification may stay until the next run replaces it or takes it away. A download that the app queued by itself runs in a background job that Android gives no notification, and the app SHALL NOT give it this one. This rule is about the download notification. The app's own downloads show the separate progress notification that "A notification shows the progress of the app's own downloads" describes, and may cause the separate "Downloads paused" notification that "A notification says when the app's own downloads wait for space" describes. Apart from those, the notification SHALL go when no download runs. It SHALL hold no video title, channel name or ID, and tapping it SHALL open the app.

#### Scenario: While downloading, notifications allowed
- **WHEN** the user allowed Dewfall's notifications, a video that the user asked for downloads, and the user pulls down the notification shade
- **THEN** a notification says "Downloading a video" with a progress bar, and shows no title

#### Scenario: While downloading, notifications not allowed
- **WHEN** Dewfall's notifications aren't allowed on Android 14 or later, and a video downloads in the user-initiated job
- **THEN** the download runs, the notification shade shows nothing for it, and Android's Task Manager lists Dewfall as running

#### Scenario: Going on after the process ended
- **WHEN** on Android 14 or later, the user allowed Dewfall's notifications, the app's process ended during a download, and the download went on by itself in a backup job without the app showing
- **THEN** a notification says "Downloading a video" with a progress bar, and Android's Task Manager doesn't list the backup job

#### Scenario: Swiping away the backup job's notification
- **WHEN** a download goes on in a backup job on Android 14 or later, and the user swipes its notification away
- **THEN** the notification doesn't come back while that run goes on

#### Scenario: Nothing left to download
- **WHEN** the last download finishes
- **THEN** the download notification goes away

#### Scenario: The app's own download
- **WHEN** Dewfall's notifications are allowed, and the app downloads a video it queued by itself at night
- **THEN** no "Downloading a video" notification shows for it, the "Downloading new videos" notification shows instead, and a "Downloads paused" notification shows if its downloads wait for space

## ADDED Requirements

### Requirement: A notification shows the progress of the app's own downloads
While the app's own run downloads a video, the app SHALL show one notification in its "Downloads" channel, which makes no sound, with the title "Downloading new videos", the text "Video N of M, P%" and a progress bar for that video. M SHALL be the run's videos that already ended plus the app's downloads that still wait or run, and N the place of the video that runs. Tapping it SHALL open the Downloads screen.

#### Scenario: The third video of six
- **WHEN** Dewfall's notifications are allowed, the app's overnight run ended 2 of its videos, 4 of its downloads still wait or run, and the one that runs is 45% done
- **THEN** a silent notification says "Downloading new videos" and "Video 3 of 6, 45%", with its bar at 45%

#### Scenario: A video whose size isn't known yet
- **WHEN** the run's fourth video of 6 has begun and its size isn't known yet
- **THEN** the notification says "Video 4 of 6" with no percent, and its bar moves with no end

#### Scenario: One video
- **WHEN** the app's overnight run has one video to download, and it is 10% done
- **THEN** the notification says "Video 1 of 1, 10%"

#### Scenario: A video that leaves the queue during the run
- **WHEN** the run shows "Video 2 of 5", and one of the app's waiting downloads is removed because its video left the inbox
- **THEN** the next video shows as "Video 3 of 4"

#### Scenario: Calm updates
- **WHEN** the run's video downloads for a minute
- **THEN** the notification changes at most once a second, only when its words or its bar change, and never makes a sound or shows as a pop-up

#### Scenario: Tapping the progress notification
- **WHEN** the user taps the progress notification
- **THEN** the app opens on the Downloads screen

### Requirement: The progress notification names no video
The progress notification SHALL hold no video title, channel name or video ID, and no link, only its title, the count of videos and the percent. It SHALL be private on the lock screen: when the user hides sensitive notification content, the lock screen SHALL show only "Downloading new videos". Apps that may read notifications can read the count and the percent.

#### Scenario: What the notification holds
- **WHEN** the app's overnight run downloads a video whose title and channel the inbox shows
- **THEN** the progress notification shows neither, nor any ID or link

#### Scenario: Lock screen that hides sensitive content
- **WHEN** the user's lock screen hides sensitive notification content, the phone is locked, and the progress notification shows
- **THEN** the lock screen shows only "Downloading new videos", with no count or percent

### Requirement: The progress notification shows only while the app's download runs
The progress notification SHALL show from the first progress of a download in the app's own run. It SHALL NOT show during the check for new videos or cleanup, or for a run with nothing to download. It SHALL go when the run ends, when Android stops it, when the run gives way to a download that the user asked for, and when the app's downloads begin to wait for space. Between two videos of a run, it SHALL stay and show the next video's place.

#### Scenario: A night with no new video
- **WHEN** the app's overnight run checks for new videos and finds none to download
- **THEN** no progress notification shows

#### Scenario: The run ends
- **WHEN** the app's overnight run downloads its last video
- **THEN** the progress notification goes

#### Scenario: Unplugged during the run
- **WHEN** the progress notification shows, and the user unplugs the phone, so Android stops the run
- **THEN** the progress notification goes

#### Scenario: The user taps a download during the run
- **WHEN** the progress notification shows, and the user taps Download on another video
- **THEN** the progress notification goes while the user's download runs, which shows "Downloading a video" when Android shows its job's notification, and once the user's downloads end and the app's run goes on, the progress notification shows again

#### Scenario: The run waits for space
- **WHEN** the progress notification shows, and the app's next download finds no room under the storage limit
- **THEN** the progress notification goes, and "Downloads paused" shows as "A notification says when the app's own downloads wait for space" says

#### Scenario: A try that finds no room
- **WHEN** the app's downloads wait for space, and a try of the overnight work still finds no room
- **THEN** no progress notification shows

### Requirement: A swiped progress notification stays away for the run
The user SHALL be able to swipe the progress notification away on every Android version. Once the user swipes it away, it SHALL NOT show again during that run of the overnight work, even after the run gave way to the user's download and went on. The overnight work's next run, such as a try or the next night, SHALL show it again.

#### Scenario: Swiping it away
- **WHEN** the user swipes the progress notification away while the run downloads its third of 6 videos
- **THEN** it doesn't show again while that run goes on

#### Scenario: The next night
- **WHEN** the user swiped the progress notification away one night, and the next night's run downloads a video
- **THEN** the progress notification shows again

### Requirement: A progress notification left by an ended process goes
If the app's process ends while the progress notification shows, such as when Android ends it for memory, the notification may stay until the process starts again. At the process's next start, the app SHALL take it away before any run of its downloads can post it again.

#### Scenario: The process ended during the run
- **WHEN** Android ended the app's process while the progress notification showed, and the app's process starts again, such as when the user opens the app
- **THEN** the progress notification goes, and shows again only when a run of the app's downloads has progress

### Requirement: The progress notification needs no permission request
The app SHALL NOT ask for the notification permission for the progress notification. Without that permission, Android shows it nowhere, and the app's own downloads SHALL run as they do with it.

#### Scenario: Notifications not allowed
- **WHEN** Dewfall's notifications aren't allowed on Android 13 or later, and the app's overnight run downloads its videos
- **THEN** the videos download, and no notification shows for them
