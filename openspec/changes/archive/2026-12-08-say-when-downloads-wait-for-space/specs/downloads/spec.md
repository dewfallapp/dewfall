## ADDED Requirements

### Requirement: The app says when its own downloads wait for space
When a download that the app started by itself stops to wait for space, as "The storage limit stops the app's own downloads" says, the app's own downloads SHALL wait for space until one of these happens: a download of the app's that met the limit writes new bytes; one of the app's own downloads finishes; the user chooses a higher storage limit in Settings; a download that holds bytes is cancelled or removed, by the user, by the app's cleanup, or by the app because its video left the inbox, which frees room; or none of the app's own downloads is left to wait. Pausing, resuming or the failure of the download that met the limit, or cancelling it while it holds no bytes, SHALL NOT end the wait for the others. The app's later tries of its downloads, the same night or on a later night, SHALL NOT end the wait or begin a new one while they find no room, and neither SHALL a lower limit or a cancel of a download with no bytes. While they wait for space, each download that the app queued by itself and that waits SHALL say "Waiting for space" with the `pause_circle` glyph instead of "Waiting to download", the inbox SHALL show its storage banner, as the inbox spec says, and the app SHALL post the notification that "A notification says when the app's own downloads wait for space" describes. A download that the user asked for SHALL never say "Waiting for space". The app SHALL keep on the phone only that a wait holds, whether its notification was posted, and the bytes of the downloads that met the limit then, and SHALL NOT log them. A wait that ended SHALL stay ended: a video that the app queues later SHALL NOT bring it back.

#### Scenario: At the limit overnight
- **WHEN** the limit is 10 GB, downloads take 10.2 GB, and the app's overnight run meets the first of its 3 queued videos
- **THEN** it writes nothing, and the 3 videos say "Waiting for space" in the inbox and on the Downloads screen

#### Scenario: Below the limit
- **WHEN** the limit is 10 GB, downloads take 9.5 GB, and the app's next download needs 800 MB more
- **THEN** it waits for space, and the app's waiting downloads say "Waiting for space", although the storage card shows "9.5 GB / 10 GB"

#### Scenario: The space can't be read
- **WHEN** the phone can't read the space that downloads take while the app's overnight run would start a download
- **THEN** the download waits, and the app's waiting downloads say "Waiting for space"

#### Scenario: Raising the limit
- **WHEN** the app's downloads wait for space at a 10 GB limit and the user chooses 20 GB in Settings
- **THEN** they say "Waiting to download" again, the inbox's storage banner and the notification go, and the next overnight run tries them again

#### Scenario: Lowering the limit
- **WHEN** the app's downloads wait for space at a 10 GB limit and the user chooses 5 GB
- **THEN** they still say "Waiting for space", and the banner and the notification stay

#### Scenario: Removing a download
- **WHEN** the app's downloads wait for space and the user removes a finished download
- **THEN** they say "Waiting to download" again, and if the next overnight run still finds no room, they say "Waiting for space" again and the notification shows again

#### Scenario: Cancelling the one that met the limit
- **WHEN** 3 of the app's downloads say "Waiting for space", and the user cancels the first, which had no bytes yet
- **THEN** the other 2 still say "Waiting for space", with the banner and the notification

#### Scenario: A wait that ended stays ended
- **WHEN** one of the app's downloads met the limit, the user paused it, so none of the app's downloads was left to wait, and the next night's check queues a new video
- **THEN** the new video says "Waiting to download" until a try of it meets the limit, and then a new wait begins and its notification shows

#### Scenario: Tries that find no room
- **WHEN** one of the app's downloads waits for space, and the app's later tries, the same night or on the next night, find no room either
- **THEN** the app's waiting downloads say "Waiting for space", except that the one a try is running says "Downloading" for the few seconds the try asks YouTube for its links, the inbox's storage banner stays as it is, and one "Downloads paused" notification shows for the whole wait, not one for each try

#### Scenario: A new video on a later night
- **WHEN** the app's downloads wait for space, the user swiped the notification away, and the next night's check queues a new video, which the run tries first and which finds no room either
- **THEN** the new video says "Waiting for space" too, the banner counts it, and the notification doesn't show again

#### Scenario: A try that finds room
- **WHEN** the app's downloads wait for space because the space couldn't be read, and a later try can read it and finds room
- **THEN** that download runs, and once it writes its first new bytes, the app's other waiting downloads say "Waiting to download", the banner goes and the notification goes

#### Scenario: The user's own download
- **WHEN** the app's downloads wait for space and the user taps "Download" on another video
- **THEN** that video downloads past the limit, and never says "Waiting for space"

#### Scenario: Downloading one now
- **WHEN** 3 of the app's downloads say "Waiting for space", and the user taps "Pause" on the first of them on the Downloads screen, then "Resume"
- **THEN** it becomes the user's download and runs at once, past the limit, and the other 2 still say "Waiting for space", with the banner and the notification

### Requirement: A notification says when the app's own downloads wait for space
When the app's own downloads begin to wait for space, the app SHALL post one notification in its "Downloads" channel, which makes no sound, with the title "Downloads paused" and, with the count of the app's own downloads that wait:
- "Storage is full at your 10 GB limit. 3 new videos are waiting for space." when the space that downloads take is at or above the storage limit;
- "Storage is nearly full at your 10 GB limit. 3 new videos are waiting for space." when it is below the limit;
- "Dewfall can't check its storage right now. 3 new videos are waiting." while the space or the limit can't be read.

With one video, the sentence SHALL be "1 new video is waiting for space." or "1 new video is waiting.". The first two SHALL offer "Raise limit", which opens the Settings screen, and "Manage downloads", which opens the Downloads screen. The third SHALL offer only "Manage downloads". A tap on the rest of the notification SHALL open the app. It SHALL name no video. When the user's lock screen hides sensitive notification content, the lock screen SHALL show only "Downloads paused". It SHALL go when the wait ends. Once the user swipes it away, it SHALL NOT show again until a later wait begins, and neither opening the app nor the app's later tries during the wait SHALL post it again. The app SHALL NOT ask for the notification permission, so Android shows it only when the user allows Dewfall's notifications.

#### Scenario: Paused at the limit overnight
- **WHEN** Dewfall's notifications are allowed, the limit is 10 GB, and the app's overnight run stops at the limit with 3 of its downloads waiting
- **THEN** a silent notification says "Downloads paused" and "Storage is full at your 10 GB limit. 3 new videos are waiting for space.", with "Raise limit" and "Manage downloads"

#### Scenario: Raise limit
- **WHEN** the user taps the notification's "Raise limit"
- **THEN** the app opens on the Settings screen, with "Settings" selected in the navigation bar

#### Scenario: Manage downloads
- **WHEN** the user taps the notification's "Manage downloads"
- **THEN** the app opens on the Downloads screen, with "Downloads" selected in the navigation bar

#### Scenario: The wait ends
- **WHEN** the notification shows and the user chooses a higher limit in Settings
- **THEN** the notification goes

#### Scenario: Swiped away
- **WHEN** the user swipes the notification away, then opens the app while the app's downloads still wait for space
- **THEN** the notification doesn't show again, and the inbox's storage banner still shows

#### Scenario: The lock screen
- **WHEN** the user's lock screen hides sensitive notification content, the phone is locked and the notification shows
- **THEN** the lock screen shows "Downloads paused" with no limit and no count

## MODIFIED Requirements

### Requirement: A notification shows while a download runs
While a download runs in a job that Android gave a notification to, the app SHALL give it Dewfall's download notification, in its own notification channel named "Downloads", with the words "Downloading a video" and its progress. Android SHALL show it in the notification shade when the user allows Dewfall's notifications. The app SHALL NOT ask for that permission, so on Android 13 and later, where a new install starts without it, Android shows a download in the user-initiated job only in its Task Manager. A download that WorkManager starts while the app is in the background on Android 12 or 13, such as after a reboot, may run with no notification, because Android may refuse it a foreground service there. On Android 14 and later, a download that goes on by itself after the app's process ended may run in a backup job, because Android doesn't always start its user-initiated job again by itself, and Android doesn't list a backup job in its Task Manager, so without the permission it shows a backup job's download nowhere. While a backup job downloads, the app SHALL give it the same notification, which Android shows when the user allows Dewfall's notifications, SHALL NOT show it again during that run once the user swipes it away, and SHALL take it away when the run ends or the user-initiated job takes the download back. If the process ends during a backup run, its notification may stay until the next run replaces it or takes it away. A download that the app queued by itself runs in a background job that Android gives no notification, and the app SHALL give it none, as the background-sync spec says. This rule is about the download notification. The app's own downloads may still cause the separate "Downloads paused" notification that "A notification says when the app's own downloads wait for space" describes. Apart from that, the notification SHALL go when no download runs. It SHALL hold no video title, channel name or ID, and tapping it SHALL open the app.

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
- **THEN** no download notification shows for it, though a "Downloads paused" notification shows if its downloads wait for space

### Requirement: Downloads run one at a time without any screen
Downloads SHALL run in a background job that no screen owns, one video at a time: first the ones the user asked for, in the order the user asked for them, then the ones the app queued by itself, as the background-sync spec says. A download SHALL go on after the user leaves the screen it started from, leaves the app or turns the screen off. A download that the user asked for and that stopped because the app's process ended, the phone restarted or the connection dropped SHALL go on by itself from the bytes it already has, once the phone is connected again. A download that Android refused to schedule, such as one asked for just as the app left the screen, SHALL go on the next time the app shows. When the user stops Dewfall while a download that the user asked for runs, such as with the Stop button in Android's Task Manager or Force stop in its settings, every download that the user asked for and that was waiting or running SHALL count as paused, and SHALL go on only when the user taps its download control; on Android 10, which can't tell the app such a stop apart, it SHALL go on the next time the app shows. Such a stop SHALL NOT pause a download that the app queued by itself, as the background-sync spec says. Updating the app SHALL NOT pause a download, and on stock Android neither SHALL swiping Dewfall away from Android's recent apps; on a phone whose maker ends a running download's process on that swipe, the download SHALL count as paused, as after a Stop, unless the phone records that end exactly as stock Android records a swipe, which the app can't tell apart from stock Android, so the download SHALL go on as it does there. While no download can run, its video SHALL say "Waiting to download", or "Waiting for space" where "The app says when its own downloads wait for space" says so. A download that the app queued by itself goes on only as the background-sync spec says.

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
- **WHEN** the user's download runs, 3 of the app's own downloads wait for their turn, with no wait for space, and the user stops Dewfall from Android's Task Manager
- **THEN** the user's download says "Paused", and the app's 3 still say "Waiting to download"

#### Scenario: Stopped while the app's downloads wait for space
- **WHEN** the user's download runs, 3 of the app's own downloads wait for space, and the user stops Dewfall from Android's Task Manager
- **THEN** the user's download says "Paused", and the app's 3 still say "Waiting for space"

#### Scenario: Stopped before the user's download takes over from the app's
- **WHEN** one of the app's own downloads runs, the user taps "Download" on another video, and stops Dewfall from Android's Task Manager before that video starts downloading
- **THEN** no download says "Paused", and the user's video downloads by itself after the app opens again, on any connection

#### Scenario: Stopped while the user's download waits for its next try
- **WHEN** the user's download waits for its next try, one of the app's own downloads runs, and the user force-stops Dewfall in Android's settings
- **THEN** no download says "Paused", and the user's download goes on by itself after the app opens again, on any connection

### Requirement: A row of an unfinished download
A row in "Downloading" SHALL show the video's thumbnail with its length, its title, its channel name, a progress bar once the download's size is known, a status line and two buttons. A running download SHALL say "42%, 344 of 820 MB", or "Downloading" while its size is unknown, with "Pause" and "Cancel". A waiting one SHALL say "Waiting to download", with "Pause" and "Cancel". A download that the app queued by itself and that waits while the app's own downloads wait for space SHALL instead say "Waiting for space" with the `pause_circle` glyph, with "Pause" and "Cancel". The glyph SHALL sit next to its words and add nothing for a screen reader. A paused one SHALL say "Paused, 42%", with "Resume" and "Cancel".

#### Scenario: A running download
- **WHEN** a 820 MB download has 344 MB on the phone
- **THEN** its row shows a progress bar at 42 percent, "42%, 344 of 820 MB", "Pause" and "Cancel"

#### Scenario: A paused download
- **WHEN** the user paused a download at 42 percent
- **THEN** its row says "Paused, 42%", with "Resume" and "Cancel"

#### Scenario: Waiting for space
- **WHEN** the app's own downloads wait for space, and one of them was 30 percent downloaded
- **THEN** its row shows a progress bar at 30 percent, the `pause_circle` glyph and "Waiting for space", with "Pause" and "Cancel"

### Requirement: The Downloads screen says when the limit is reached
When the space that downloads take is at or above the storage limit, or below it while the app's own downloads wait for space and both the space and the limit can be read, the storage card SHALL add, under its bar, the `pause_circle` glyph, "New videos won't download overnight until there's room." and a "Raise limit" text button, which opens the Settings screen. Otherwise it SHALL show none of them. The glyph SHALL sit next to its words and add nothing for a screen reader. The words SHALL be read with the card, and the button SHALL be a control of its own.

#### Scenario: At the limit
- **WHEN** downloads take 10.2 GB and the limit is 10 GB, and the user opens the Downloads screen
- **THEN** the card says "10 GB / 10 GB", its bar is full, and under it the `pause_circle` glyph, "New videos won't download overnight until there's room." and "Raise limit"

#### Scenario: Raising the limit
- **WHEN** the card says the limit is reached and the user taps "Raise limit", then chooses "20 GB"
- **THEN** Settings shows with "Settings" selected in the navigation bar, and when the user then taps "Downloads" in the navigation bar, the card says "10 GB / 20 GB" with no message

#### Scenario: Below the limit
- **WHEN** downloads take 3.6 GB, the limit is 10 GB, and the app's own downloads don't wait for space
- **THEN** the card shows no message and no "Raise limit"

#### Scenario: Waiting for space below the limit
- **WHEN** downloads take 9.5 GB, the limit is 10 GB, and the app's own downloads wait for space because the next one needs 800 MB more
- **THEN** the card says "9.5 GB / 10 GB", and under its bar the `pause_circle` glyph, "New videos won't download overnight until there's room." and "Raise limit"
