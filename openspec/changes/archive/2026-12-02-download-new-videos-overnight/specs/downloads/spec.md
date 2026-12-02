## MODIFIED Requirements

### Requirement: Downloads run one at a time without any screen
Downloads SHALL run in a background job that no screen owns, one video at a time: first the ones the user asked for, in the order the user asked for them, then the ones the app queued by itself, as the background-sync spec says. A download SHALL go on after the user leaves the screen it started from, leaves the app or turns the screen off. A download that the user asked for and that stopped because the app's process ended, the phone restarted or the connection dropped SHALL go on by itself from the bytes it already has, once the phone is connected again. A download that Android refused to schedule, such as one asked for just as the app left the screen, SHALL go on the next time the app shows. When the user stops Dewfall while a download that the user asked for runs, such as with the Stop button in Android's Task Manager or Force stop in its settings, every download that the user asked for and that was waiting or running SHALL count as paused, and SHALL go on only when the user taps its download control; on Android 10, which can't tell the app such a stop apart, it SHALL go on the next time the app shows. Such a stop SHALL NOT pause a download that the app queued by itself, as the background-sync spec says. Updating the app SHALL NOT pause a download, and on stock Android neither SHALL swiping Dewfall away from Android's recent apps; on a phone whose maker ends a running download's process on that swipe, the download SHALL count as paused, as after a Stop, unless the phone records that end exactly as stock Android records a swipe, which the app can't tell apart from stock Android, so the download SHALL go on as it does there. While no download can run, its video SHALL say "Waiting to download". A download that the app queued by itself goes on only as the background-sync spec says.

#### Scenario: Leaving the screen
- **WHEN** the user taps "Download", goes back to the inbox and opens another video
- **THEN** the first video goes on downloading

#### Scenario: Two downloads
- **WHEN** the user asks for two videos to download, one after the other
- **THEN** the first downloads while the second says "Waiting to download", and the second starts when the first is done

#### Scenario: The connection drops
- **WHEN** a download the user asked for is at 40 percent and the phone loses its connection, then gets it back
- **THEN** the video says "Waiting to download" while the phone has no connection, and goes on from about 40 percent once it is back, without fetching the first 40 percent again

#### Scenario: The app's process ends
- **WHEN** a download the user asked for is at 40 percent, the app isn't showing, and Android ends the app's process
- **THEN** the download goes on from about 40 percent by itself, within about a minute while the phone is awake and connected, without the user opening the app or turning the screen on

#### Scenario: Stopped from the Task Manager
- **WHEN** a download the user asked for is at 40 percent and the user stops Dewfall from Android's Task Manager, then opens the app again
- **THEN** the video says "Paused, 40%", and goes on from about 40 percent only when the user taps its download button

#### Scenario: Swiped away from the recent apps
- **WHEN** a download the user asked for waits for a connection and the user swipes Dewfall away from the recent apps, then the connection comes back
- **THEN** the download goes on by itself, and the video never says "Paused"

#### Scenario: Swiped away while downloading in the background
- **WHEN** on stock Android 12 or 13, a download the user asked for goes on in the background after the phone restarted, and the user opens the app, leaves it and swipes it away from the recent apps
- **THEN** the download goes on from its bytes, and the video never says "Paused"

#### Scenario: The phone restarts
- **WHEN** a download the user asked for is at 40 percent and the phone restarts
- **THEN** the download goes on from about 40 percent once the phone is connected, without the user opening the app

#### Scenario: The user's download and the app's
- **WHEN** the app queued 5 videos last night, 2 of them still wait, and the user taps "Download" on another video
- **THEN** the user's video downloads first, and the app's 2 wait for the next time the phone charges on an unmetered network

#### Scenario: Stopped while the app's downloads wait
- **WHEN** the user's download runs, 3 of the app's own downloads wait, and the user stops Dewfall from Android's Task Manager
- **THEN** the user's download says "Paused", and the app's 3 still say "Waiting to download"

#### Scenario: Stopped before the user's download takes over from the app's
- **WHEN** one of the app's own downloads runs, the user taps "Download" on another video, and stops Dewfall from Android's Task Manager before that video starts downloading
- **THEN** no download says "Paused", and the user's video downloads by itself after the app opens again, on any connection

#### Scenario: Stopped while the user's download waits for its next try
- **WHEN** the user's download waits for its next try, one of the app's own downloads runs, and the user force-stops Dewfall in Android's settings
- **THEN** no download says "Paused", and the user's download goes on by itself after the app opens again, on any connection

### Requirement: A notification shows while a download runs
While a download runs in a job that Android gave a notification to, the app SHALL give it Dewfall's download notification, in its own notification channel named "Downloads", with the words "Downloading a video" and its progress. Android SHALL show it in the notification shade when the user allows Dewfall's notifications. The app SHALL NOT ask for that permission, so on Android 13 and later, where a new install starts without it, Android shows a download in the user-initiated job only in its Task Manager. A download that WorkManager starts while the app is in the background on Android 12 or 13, such as after a reboot, may run with no notification, because Android may refuse it a foreground service there. On Android 14 and later, a download that goes on by itself after the app's process ended may run in a backup job, because Android doesn't always start its user-initiated job again by itself, and Android doesn't list a backup job in its Task Manager, so without the permission it shows a backup job's download nowhere. While a backup job downloads, the app SHALL give it the same notification, which Android shows when the user allows Dewfall's notifications, SHALL NOT show it again during that run once the user swipes it away, and SHALL take it away when the run ends or the user-initiated job takes the download back. If the process ends during a backup run, its notification may stay until the next run replaces it or takes it away. A download that the app queued by itself runs in a background job that Android gives no notification, and the app SHALL give it none, as the background-sync spec says. Apart from that, the notification SHALL go when no download runs. It SHALL hold no video title, channel name or ID, and tapping it SHALL open the app.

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
- **THEN** no download notification shows for it

### Requirement: The Downloads screen lists every download
The Downloads screen SHALL list every download in two sections, each in one card. "Downloading" SHALL hold every download that waits, runs, is paused or failed: first the ones the user asked for, in the order the user asked for them, then the ones the app queued by itself, newest first, as the background-sync spec says. "On this phone" SHALL hold every finished download, the most recently finished first. A section with no download SHALL not show. Showing the screen SHALL send no request to YouTube, apart from the thumbnails, as the list-images spec says.

#### Scenario: Both sections
- **WHEN** one video downloads, another waits, and two finished downloads are on the phone
- **THEN** "Downloading" lists the running one, then the waiting one, and "On this phone" lists the two finished ones, the one that finished last first

#### Scenario: Only finished downloads
- **WHEN** every download has finished
- **THEN** the screen shows "On this phone" and no "Downloading" section

#### Scenario: A download finishes while the screen shows
- **WHEN** the Downloads screen shows and a running download finishes
- **THEN** its row leaves "Downloading" and shows at the top of "On this phone", without the user doing anything

#### Scenario: The user's download and the app's
- **WHEN** the app queued 2 videos last night that still wait, and the user then taps "Download" on another video
- **THEN** "Downloading" lists the user's video first, then the app's 2, the newer one first

### Requirement: A download can be paused and go on
Tapping a running download's control SHALL pause it, and the files it has so far SHALL stay. A paused download SHALL say "Paused" with how far it got, and SHALL go on only when the user taps the download control again, from the bytes it already has. Pausing a download SHALL let the next one in the queue that can run start: a download the app queued by itself runs only as the background-sync spec says.

#### Scenario: Pausing
- **WHEN** a download is at 42 percent and the user taps its progress ring
- **THEN** it stops within a few seconds, says "Paused, 42%", and stays paused after the app is closed and opened again

#### Scenario: Going on
- **WHEN** the user taps the download button of a video paused at 42 percent
- **THEN** it says "Waiting to download" or "Downloading, 42%", and goes on from there

### Requirement: Cancelling a download
"Cancel" SHALL end the download, whatever its state, and delete every file it has so far, without asking first. A running download SHALL stop within a few seconds, and the next one in the queue that can run SHALL start: a download the app queued by itself runs only as the background-sync spec says. The video SHALL then show the "Download" button wherever it shows a download control.

#### Scenario: Cancelling a running download
- **WHEN** a download is at 42 percent and the user taps its "Cancel"
- **THEN** its row goes, its files are deleted from the phone, the next waiting download that can run starts, and the video's screen shows "Download"

#### Scenario: Cancelling a failed download
- **WHEN** a download failed with its partial files kept and the user taps "Cancel"
- **THEN** its row goes and its partial files are deleted
