## ADDED Requirements

### Requirement: The app downloads the inbox's videos by itself while charging on an unmetered network
When a check that the app runs by itself ends, the app SHALL queue every video that the inbox shows and that never had a download in Dewfall, and SHALL download them, one at a time, newest first, only while the phone charges on an unmetered network, without the app being open. Each SHALL keep what a download the user asks for keeps. The app SHALL NOT queue a video by itself at any other time, so not in a later run that only goes on with its downloads.

#### Scenario: Overnight on Wi-Fi
- **WHEN** the user subscribes to channels, plugs the phone in at night on home Wi-Fi and leaves the app closed
- **THEN** the night's check saves the channels' new videos, the app downloads every video the inbox shows that never had a download, and in the morning they play without internet

#### Scenario: Newest first
- **WHEN** the app queues a video published yesterday and one published a week ago
- **THEN** it downloads yesterday's first

#### Scenario: Newest first across nights
- **WHEN** an import's videos, published last month, still wait from an earlier night, and tonight's check queues a video published today
- **THEN** the app downloads today's video before last month's

#### Scenario: Mobile data
- **WHEN** the user's check finds new videos during the day on mobile data
- **THEN** the app downloads none of them by itself until the phone charges on an unmetered network after its next check

#### Scenario: A morning charge after a stopped night
- **WHEN** the app's downloads stopped at 07:00 when the phone was unplugged, the user's check on mobile data found a new video at 08:00, and the phone charges on office Wi-Fi at 09:00
- **THEN** the app goes on with the downloads it queued in the night, and doesn't queue the 08:00 video until its next check has ended

#### Scenario: Not in the inbox
- **WHEN** a subscribed channel's saved uploads hold a video marked watched, a live stream on air, a premiere that hasn't started, a Short, and an old video that isn't new and wasn't started
- **THEN** the app queues none of them

### Requirement: A queued video that leaves the inbox isn't downloaded
Before each download of its own, the app SHALL remove every download it queued by itself that still waits, whose video the inbox no longer shows, such as after the user unsubscribes from its channel or marks it watched, and that the user doesn't keep, with any bytes it has. The app SHALL NOT queue such a video again. A paused or failed download of the app's, and one of a kept video, SHALL stay as it is, and the app SHALL go on downloading a kept one.

#### Scenario: Unsubscribed during a backlog
- **WHEN** an import queued 2 videos for each of 50 channels, 40 still wait, and the user unsubscribes from 5 of the channels before the next night
- **THEN** that night the app removes the waiting downloads of those 5 channels and downloads none of them

#### Scenario: Watched by streaming
- **WHEN** one of the app's downloads waits, and the user streams the video to the end, so it is marked watched
- **THEN** the app removes that waiting download before its next download, and never queues the video again

#### Scenario: Kept, then watched by streaming
- **WHEN** one of the app's downloads waits, and the user taps Keep on the video, then streams it to the end
- **THEN** the download stays and finishes on a night when the conditions hold

#### Scenario: Paused
- **WHEN** the user paused one of the app's downloads, then unsubscribed from its channel
- **THEN** the paused download stays, with its bytes

### Requirement: The app never queues a video that had a download
The app SHALL NOT queue a video by itself when the video had a download in Dewfall at any time before, whether the user asked for it or the app did, and however it ended: finished, cancelled, removed, paused or failed. Dewfall SHALL keep the list of videos that had a download on the phone, and SHALL NOT send it anywhere.

#### Scenario: Cancelled by the user
- **WHEN** the app queued a video, and the user cancelled its download on the Downloads screen
- **THEN** the app never queues that video again, though the inbox still shows it

#### Scenario: Removed after watching part of it
- **WHEN** the user downloaded a video by hand, then removed the download while it is still in the inbox
- **THEN** the app doesn't download it again by itself

#### Scenario: Paused
- **WHEN** the user paused a download of the app's
- **THEN** it stays paused, and the app doesn't start it again by itself

### Requirement: The user's downloads go first
A download the user asked for SHALL run before any that the app queued, also when it goes on by itself. When the user's download starts while one of the app's runs, the app's SHALL stop within a few seconds, keep its bytes and wait until the user's are done. While the user's download waits for its own next try, the app's MAY run until that try starts.

#### Scenario: A tap at night
- **WHEN** the app downloads one of its videos at 30 percent, and the user taps "Download" on another video
- **THEN** the user's video downloads next, within a few seconds, and the app's video then goes on from about 30 percent

#### Scenario: The user's download waits for its next try
- **WHEN** the user's download waits for its next try after a dropped connection, while the phone charges on Wi-Fi at night
- **THEN** the app's downloads may run until that try starts, then stop within a few seconds for it

#### Scenario: The user's download runs when the app's work starts
- **WHEN** a video the user asked for still downloads when the app's overnight work starts
- **THEN** the app's downloads wait until it is done

### Requirement: The app's downloads stop when the conditions end
When the phone is unplugged or leaves the unmetered network during one of the app's downloads, it SHALL stop and keep its bytes. When Android stopped the app's work first, the app's downloads SHALL go on the next time the phone charges on an unmetered network, with no new check. When the download saw its connection drop first, they SHALL go on after the app's next check, as "A download of the app's that can't go on waits for the next night" says.

#### Scenario: Unplugged in the morning
- **WHEN** the app's download is at 40 percent and the user unplugs the phone
- **THEN** no more of it downloads, the video says "Waiting to download", and the next time the phone charges on Wi-Fi it goes on from about 40 percent

#### Scenario: Leaving home Wi-Fi
- **WHEN** the app's download is at 40 percent and the phone, still plugged in, leaves home Wi-Fi
- **THEN** no more of it downloads, the video says "Waiting to download", and it goes on from about 40 percent the next time the phone charges on an unmetered network, or after the app's next check if the download saw the connection drop before Android stopped the app's work

#### Scenario: Android ends a long run
- **WHEN** the app has 10 videos to download, and Android ends its background run after 3 of them
- **THEN** the next run downloads the other 7 without checking every channel again

### Requirement: A download of the app's that the user touches becomes the user's
A download that the app queued SHALL say "Waiting to download" while it waits, as any waiting download does, and the user SHALL be able to pause or cancel it on the Downloads screen. When the user goes on with a paused one, or tries a failed one again, it SHALL become the user's download, which starts right away on any connection, as the downloads spec says.

#### Scenario: Going on with a paused one
- **WHEN** the user paused one of the app's downloads at 20 percent, and later taps its download button on mobile data
- **THEN** it goes on from about 20 percent at once, on mobile data

#### Scenario: A failed one
- **WHEN** one of the app's downloads failed, and the user taps "Try downloading again"
- **THEN** it downloads at once on any connection

### Requirement: A download of the app's that can't go on waits for the next night
When one of the app's downloads waits for a connection or for YouTube, or fails because the phone has no room for it, the app SHALL stop downloading by itself until its next check is due, 12 hours or more later. A download of the app's that fails, such as one whose formats the phone can't decode, SHALL say why, as the downloads spec says, and the app SHALL NOT try it again by itself.

#### Scenario: No room on the phone
- **WHEN** one of the app's downloads fails with "Not enough space on this phone" and 5 more of the app's wait
- **THEN** the app stops downloading by itself that night, and the 5 still say "Waiting to download"

#### Scenario: YouTube blocks a download at night
- **WHEN** YouTube blocks one of the app's downloads at night
- **THEN** the app downloads nothing more by itself that night, and goes on with its downloads after its next check

### Requirement: The app's downloads work quietly
The app's downloads SHALL show no notification and make no sound. They SHALL send only the requests that a download the user asks for sends. The app's log lines for them SHALL be constant text with counts, and SHALL hold no video ID, title, channel or link.

#### Scenario: No notification
- **WHEN** the app downloads its videos at night with Dewfall's notifications allowed
- **THEN** no notification shows for them

#### Scenario: What the log keeps
- **WHEN** the app queues and downloads its videos
- **THEN** the log says how many it queued and that its downloads started and ended, and names no video or channel

### Requirement: A stop by the user leaves the app's downloads for later
When the user stops Dewfall, such as with Force stop in Android's settings, or swipes it away from the recent apps, or Android ends the app's process, while one of the app's downloads runs or waits, the app's downloads SHALL NOT count as paused. The app's download that ran SHALL keep its bytes, and the app's downloads SHALL go on the next time the phone charges on an unmetered network, once Android lets the app run again; after Force stop, Android lets it run again only once the user opens it.

#### Scenario: Swiped away at night
- **WHEN** the app downloads one of its videos at 40 percent at night, and the user swipes Dewfall away from the recent apps
- **THEN** none of the app's downloads says "Paused", and the download goes on from about 40 percent the next time the app's overnight work runs

#### Scenario: Force stop at night
- **WHEN** the app downloads one of its videos at night and the user force-stops Dewfall
- **THEN** no more of it downloads that night, none of the app's downloads says "Paused", and they go on from their bytes on a night after the user opens the app again

### Requirement: A second end of the process can hold the app's downloads until #288
After WorkManager's race at a new process's start, which #288 fixes, a second end of the app's process during that run MAY leave the app's downloads until the app's process next starts. Once the app's process starts again, they SHALL go on from their bytes the next time the phone charges on an unmetered network.

#### Scenario: Two ends of the process in one night
- **WHEN** the app's process ends during one of its downloads, a new process goes on with it, and that process ends too
- **THEN** the app's downloads may wait until the app is opened or the phone restarts, and then go on from their bytes the next time the conditions hold
