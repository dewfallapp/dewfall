## MODIFIED Requirements

### Requirement: The app says when its own downloads wait for space
When a download that the app started by itself stops to wait for space, as "The storage limit stops the app's own downloads" says, the app's own downloads SHALL wait for space until one of these happens: a download of the app's that met the limit writes new bytes; one of the app's own downloads finishes; the user chooses in Settings a storage limit higher than the highest one that the app's downloads met during the wait, or any higher limit when none of them could read the limit; a download that holds bytes is cancelled or removed, by the user, by the app's cleanup, or by the app because its video left the inbox, which frees room; or none of the app's own downloads is left to wait. Pausing, resuming or the failure of the download that met the limit, or cancelling it while it holds no bytes, SHALL NOT end the wait for the others. The app's later tries of its downloads, the same night or on a later night, SHALL NOT end the wait or begin a new one while they find no room, and neither SHALL a lower limit, a higher one that isn't above the highest limit that the app's downloads met during the wait, or a cancel of a download with no bytes. After the user chose a limit above that one, which ends the wait, a try that still finds no room SHALL begin a new wait, even when the app couldn't yet record the old one's end. While the storage limit for downloads is above the highest one that the app's downloads met during the wait, the wait SHALL count as ended, even before the app could record its end: the rows, the banner and the notification SHALL stop saying that the downloads wait, and the app SHALL try again to record the end, at the latest every 30 seconds while the app's process runs and at its next start, with no second raise. While they wait for space, each download that the app queued by itself and that waits SHALL say "Waiting for space" with the `pause_circle` glyph instead of "Waiting to download", the inbox SHALL show its storage banner, as the inbox spec says, and the app SHALL post the notification that "A notification says when the app's own downloads wait for space" describes. A download that the user asked for SHALL never say "Waiting for space". The app SHALL keep on the phone only that a wait holds, a number that tells the wait from every other, whether its notification was posted, the highest storage limit that the app's downloads met during the wait, and the bytes of the downloads that met the limit then, and SHALL NOT log them. A wait that ended SHALL stay ended: a video that the app queues later SHALL NOT bring it back.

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
- **WHEN** the notification shows after the app's downloads met a 10 GB limit, and the user chooses 20 GB in Settings
- **THEN** the notification goes

#### Scenario: Swiped away
- **WHEN** the user swipes the notification away, then opens the app while the app's downloads still wait for space
- **THEN** the notification doesn't show again, and the inbox's storage banner still shows

#### Scenario: The lock screen
- **WHEN** the user's lock screen hides sensitive notification content, the phone is locked and the notification shows
- **THEN** the lock screen shows "Downloads paused" with no limit and no count
