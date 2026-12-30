# Spec Delta

## MODIFIED Requirements

### Requirement: Downloads run one at a time without any screen
Downloads SHALL run in a background job that no screen owns, one video at a time: first the ones the user asked for, in the order the user asked for them, then the ones the app queued by itself, as the background-sync spec says. A download SHALL go on after the user leaves the screen it started from, leaves the app or turns the screen off. A download that the user asked for and that stopped because the app's process ended, the phone restarted or the connection dropped SHALL go on by itself from the bytes it already has, once the phone is connected again. A download that Android refused to schedule, such as one asked for just as the app left the screen, SHALL go on the next time the app shows. When the user stops Dewfall while a download that the user asked for runs, such as with the Stop button in Android's Task Manager or Force stop in its settings, every download that the user asked for and that was waiting or running SHALL count as paused, and SHALL go on only when the user taps its download control; on Android 10, which can't tell the app such a stop apart, it SHALL go on the next time the app shows. Such a stop SHALL NOT pause a download that the app queued by itself, as the background-sync spec says. Updating the app SHALL NOT pause a download, and on stock Android neither SHALL swiping Dewfall away from Android's recent apps; on a phone whose maker ends a running download's process on that swipe, the download SHALL count as paused, as after a Stop, unless the phone records that end exactly as stock Android records a swipe, which the app can't tell apart from stock Android, so the download SHALL go on as it does there. While no download can run, its video SHALL say "Waiting to download", or "Waiting for space" where "The app says when its own downloads wait for space" says so. In the inbox, a waiting download that the app queued by itself says "Can't stream right now" instead while the phone is offline, as the inbox spec's "An offline row says that it can't stream" says. A download that the app queued by itself goes on only as the background-sync spec says.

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

### Requirement: The app says when its own downloads wait for space
When a download that the app started by itself stops to wait for space, as "The storage limit stops the app's own downloads" says, the app's own downloads SHALL wait for space until one of these happens: a download of the app's that met the limit writes new bytes; one of the app's own downloads finishes; the user chooses in Settings a storage limit higher than the highest one that the app's downloads met during the wait, or any higher limit when none of them could read the limit; a download that holds bytes is cancelled or removed, by the user, by the app's cleanup, or by the app because its video left the inbox, which frees room; or none of the app's own downloads is left to wait. Pausing, resuming or the failure of the download that met the limit, or cancelling it while it holds no bytes, SHALL NOT end the wait for the others. The app's later tries of its downloads, the same night or on a later night, SHALL NOT end the wait or begin a new one while they find no room, and neither SHALL a lower limit, a higher one that isn't above the highest limit that the app's downloads met during the wait, or a cancel of a download with no bytes. After the user chose a limit above that one, which ends the wait, a try that still finds no room SHALL begin a new wait, even when the app couldn't yet record the old one's end. While the storage limit for downloads is above the highest one that the app's downloads met during the wait, the wait SHALL count as ended, even before the app could record its end: the rows, the banner and the notification SHALL stop saying that the downloads wait, and the app SHALL try again to record the end, at the latest every 30 seconds while the app's process runs and at its next start, with no second raise. While they wait for space, each download that the app queued by itself and that waits SHALL say "Waiting for space" with the `pause_circle` glyph instead of "Waiting to download", the inbox SHALL show its storage banner, as the inbox spec says, and the app SHALL post the notification that "A notification says when the app's own downloads wait for space" describes. While the phone is offline, the inbox's offline banner and its rows' "Can't stream right now" SHALL take the place of the storage banner and of "Waiting for space" in the inbox, as the inbox spec says. A download that the user asked for SHALL never say "Waiting for space". The app SHALL keep on the phone only that a wait holds, a number that tells the wait from every other, whether its notification was posted, the highest storage limit that the app's downloads met during the wait, and the bytes of the downloads that met the limit then, and SHALL NOT log them. A wait that ended SHALL stay ended: a video that the app queues later SHALL NOT bring it back.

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

#### Scenario: Lowering, then raising, the limit
- **WHEN** the app's downloads wait for space at a 20 GB limit, the user chooses 5 GB, then 10 GB
- **THEN** they still say "Waiting for space", and the banner and the notification stay, because they didn't fit under 20 GB either

#### Scenario: Raising the limit when the app can't record the end
- **WHEN** the app's downloads wait for space at a 10 GB limit, the user chooses 20 GB in Settings, and the phone's database refuses the write that ends the wait
- **THEN** they say "Waiting to download", the banner and the notification go, and the app ends the wait's record once a later write succeeds, with no second raise

#### Scenario: A try at the raised limit that still finds no room
- **WHEN** the app's downloads waited for space at a 10 GB limit, the user chose 20 GB, so the wait ended and "Downloads paused" went, and the next try still finds no room
- **THEN** a new wait begins, they say "Waiting for space" again, and "Downloads paused" shows again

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
