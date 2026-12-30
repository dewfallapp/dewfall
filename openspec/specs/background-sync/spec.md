# background-sync Specification

## Purpose
The work Dewfall runs by itself in the background, without the user asking and without a screen open, so new videos are waiting in the morning: when it runs, what stops it, and how it shares its work with what the user starts.

## Requirements

### Requirement: The app checks for new videos by itself while charging on an unmetered network
The app SHALL run the check for new videos that the subscriptions spec describes by itself, at most once every 12 hours, counted from the end of its last check that reached the last channel without failing, and only while the phone charges and is on an unmetered network, such as home Wi-Fi. Android SHALL pick the moment within those limits. The app SHALL NOT need to be open, and the schedule SHALL survive a restart of the phone and an update of the app.

#### Scenario: Overnight on Wi-Fi
- **WHEN** the user subscribes to channels, plugs the phone in at night on home Wi-Fi and leaves the app closed
- **THEN** a check runs during the night, and in the morning the inbox shows the channels' new videos

#### Scenario: Not charging
- **WHEN** the phone is on Wi-Fi but not charging
- **THEN** the app starts no check by itself

#### Scenario: A metered network
- **WHEN** the phone charges while on a metered network, such as most mobile data plans, or a Wi-Fi network that is marked metered
- **THEN** the app starts no check by itself

#### Scenario: Twice in a night
- **WHEN** a check that the app started reached the last channel without failing at 23:00 and the phone stays plugged in on Wi-Fi until 07:00
- **THEN** the app starts no other check by itself before 11:00

#### Scenario: After a restart
- **WHEN** the phone restarts and is then plugged in on Wi-Fi, and the app isn't opened
- **THEN** the app's checks go on as before the restart

### Requirement: Opening the app doesn't start the app's own check
The first check that the app runs by itself SHALL come no sooner than an hour after the app's first start since it was installed, updated to a version with this behavior, or had its data cleared. Later starts of the app SHALL NOT make the app's check due or move when it is due. A check that is already due, such as after a force stop kept Android from running it, or after the app's process ended during it, MAY run as the app starts, while the phone charges on an unmetered network.

#### Scenario: A new install while charging
- **WHEN** the user installs the app, opens it while the phone charges on Wi-Fi, and doesn't tap "Check for new videos"
- **THEN** no request leaves the phone in the first hour because of the opening

#### Scenario: Opening the app often
- **WHEN** the user opens and leaves the app several times a day
- **THEN** each opening changes nothing about when the app's own check is due

#### Scenario: Opening the app after a force stop
- **WHEN** the user force-stopped the app two days ago, and opens it while the phone charges on Wi-Fi
- **THEN** the app's own check, which is overdue, may run at once, and the inbox reads "Checking for new videos" while it runs

### Requirement: The app's check stops when its conditions end
When the phone is unplugged or leaves the unmetered network while a check that the app started runs, the check SHALL stop and send no more requests. What it saved SHALL stay saved. The app SHALL go on with its check once the conditions hold again, without waiting another 12 hours, as "The app's check goes on where it stopped" says.

#### Scenario: Unplugged during a check
- **WHEN** the app's check has saved 3 of 10 channels and the user unplugs the phone
- **THEN** no request is sent for the other 7, the 3 channels' new videos stay in the inbox, and the inbox's line reads "Inbox"

#### Scenario: Plugged in again
- **WHEN** the app's check stopped because the phone was unplugged, and the phone is plugged in again on Wi-Fi an hour later
- **THEN** the app goes on with its check, from the channel after the last one whose answer it kept

### Requirement: The app's check goes on where it stopped
When a check that the app started stops before the last channel, because its conditions ended, Android ended its run, the app's process ended or it failed, the app's next run SHALL start with the channel after the last one whose answer it kept, in the order of the channels' names, and end with the last channel. A check that went through the last channel, whoever started it, SHALL let the app's next check start with the first.

#### Scenario: A long list of channels
- **WHEN** the user subscribes to 600 channels, and Android ends the app's run after it asked for 300 of them
- **THEN** the next run asks only for the other 300, and the app's next check after that comes 12 hours or more later

#### Scenario: Unplugged, then plugged in again
- **WHEN** the app's check stopped after the third of 10 channels because the phone was unplugged, and it is plugged in again on Wi-Fi
- **THEN** the app asks for channels 4 to 10, and not again for the first 3 until its next check

#### Scenario: A failure in the middle
- **WHEN** the app's check saved 3 of 10 channels, and stops at the fourth because YouTube can't be reached
- **THEN** the app's next try, about 15 minutes later, starts with the fourth channel

### Requirement: A check that goes on asks for each channel about once
The app's own checks SHALL ask for each channel about once per check, however many runs a check takes. Only a channel whose answer was on its way when a run stopped, or a channel whose name changed between two runs, MAY be asked for again or wait for the next check.

#### Scenario: Stopped during a request
- **WHEN** the app's run is stopped while YouTube's answer for the fourth of 10 channels is on its way
- **THEN** that answer isn't kept, and the next run starts with the fourth channel

### Requirement: The app's check and the user's check are one
Only one check SHALL run at a time, whoever started it, apart from the moment after a cancel that the subscriptions spec's "A check for new videos saves every subscribed channel's uploads" allows. When the app's check is due while the user's check runs, the app SHALL NOT start a second check, and SHALL count the user's check as its own. While the app's check runs, the inbox's "Check for new videos" button SHALL NOT start another check, as the inbox spec's "The inbox shows a running check" says.

#### Scenario: Due during the user's check
- **WHEN** the user's check runs and the app's check comes due, and the user's check reaches the last channel without failing
- **THEN** no second check starts, and the app's next check comes 12 hours or more later

#### Scenario: The button during the app's check
- **WHEN** the app's check runs while the inbox shows
- **THEN** the "Check for new videos" button can't be tapped, and the line reads "Checking for new videos" until the check ends, then "Inbox", and the button can be tapped again

#### Scenario: Due during the user's check that fails
- **WHEN** the user's check runs and the app's check comes due, and the user's check stops because YouTube can't be reached
- **THEN** no second check starts then, and the app's next try, about 15 minutes later, runs the app's own check, starting after the last channel that the app's own check reached, or with the first

### Requirement: A failed check of the app's goes on at the next try
When a check that the app started fails because YouTube can't be reached or isn't loading, or because the phone failed, early or at the last channel, it SHALL NOT count as the app's check for the next 12 hours, and the app's next try SHALL go on with it, as "The app's check goes on where it stopped" says. Only a check that reached the last channel without failing SHALL count.

#### Scenario: No connection overnight
- **WHEN** the phone charges on home Wi-Fi whose internet works, YouTube can't be reached, and the app's check runs
- **THEN** the check stops at its first channel, and the app's next try, about 15 minutes later, checks again from that channel

#### Scenario: A failure at the last channel
- **WHEN** the app's check asks for both of its 2 channels, and YouTube answers both in a way the app can't read
- **THEN** the check doesn't count, and the app's next try, about 15 minutes later, asks for both channels again

### Requirement: The app's check works quietly
A check that the app started SHALL show no notification and make no sound. It SHALL send requests only to YouTube, through the same path as the user's check: the YouTube layer's requests, and the requests for the subscribed channels' pictures to YouTube's image hosts that the subscriptions spec's "A check keeps each subscribed channel's picture" allows. The app's log lines for it SHALL be constant text with its outcome and counts, and SHALL hold no channel ID, name, video ID or title.

#### Scenario: What the log keeps
- **WHEN** the app's check runs and ends
- **THEN** the log says that the background check started and how it ended, with the check's counts, and names no channel or video

#### Scenario: No notification
- **WHEN** the app's check runs at night
- **THEN** no notification shows for it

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
The app SHALL NOT queue a video by itself when the video had a download in Dewfall at any time before, whether the user asked for it or the app did, and however it ended: finished, cancelled, removed, paused or failed, nor when an imported export file listed it as a video that had a download. Dewfall SHALL keep the list of videos that had a download on the phone, and SHALL NOT send it anywhere but an export file the user picks, as the data-export spec says.

#### Scenario: Cancelled by the user
- **WHEN** the app queued a video, and the user cancelled its download on the Downloads screen
- **THEN** the app never queues that video again, though the inbox still shows it

#### Scenario: Removed after watching part of it
- **WHEN** the user downloaded a video by hand, then removed the download while it is still in the inbox
- **THEN** the app doesn't download it again by itself

#### Scenario: Paused
- **WHEN** the user paused a download of the app's
- **THEN** it stays paused, and the app doesn't start it again by itself

#### Scenario: Listed in an imported file
- **WHEN** the user imports a file that lists a video as one that had a download, and the inbox shows that video
- **THEN** the app doesn't queue it by itself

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
When the phone is unplugged or leaves the unmetered network during one of the app's downloads, it SHALL stop and keep its bytes. When Android stopped the app's work first, the app's downloads SHALL go on the next time the phone charges on an unmetered network, with no new check, other than going on with a check that failed. When the download saw its connection drop first, they SHALL go on at the app's next try, or, after the fifth try, at the app's next time, 12 hours or more later. The scenarios below give the words that the video has while the phone has a network. In the inbox, a waiting download that the app queued by itself says "Can't stream right now" instead while the phone is offline, as the inbox spec's "An offline row says that it can't stream" says.

#### Scenario: Unplugged in the morning
- **WHEN** the app's download is at 40 percent and the user unplugs the phone
- **THEN** no more of it downloads, the video says "Waiting to download", and the next time the phone charges on Wi-Fi it goes on from about 40 percent

#### Scenario: Leaving home Wi-Fi
- **WHEN** the app's download is at 40 percent and the phone, still plugged in, leaves home Wi-Fi
- **THEN** no more of it downloads, the video says "Waiting to download", and it goes on from about 40 percent the next time the phone charges on an unmetered network, or, if the download saw the connection drop before Android stopped the app's work, at the app's next try, once the phone charges on an unmetered network

#### Scenario: Android ends a long run
- **WHEN** the app has 10 videos to download, and Android ends its background run after 3 of them
- **THEN** the next run downloads the other 7 without checking every channel again

### Requirement: A download of the app's that the user touches becomes the user's
A download that the app queued SHALL say "Waiting to download" while it waits, as any waiting download does, or "Waiting for space" while the app's own downloads wait for space, as the downloads spec says, and the user SHALL be able to pause or cancel it on the Downloads screen. While it waits, its row in the inbox and its chip on the video screen SHALL offer to download it now, as the inbox and player specs say, and the user SHALL be able to stream it by opening it, as any video. While the phone is offline, its row in the inbox SHALL say "Can't stream right now" and offer nothing instead, as the inbox spec's "An offline row says that it can't stream" says. When the user taps "Download now" on a waiting one, goes on with a paused one, or tries a failed one again, it SHALL become the user's download, which goes after the user's other downloads and starts right away on any connection, charging or not, keeps the bytes it has, and ignores the storage limit, as the downloads spec says. A waiting one that becomes the user's SHALL no longer count among the app's own downloads that wait for space. A tap that comes after the app's own run started the download SHALL NOT make it the user's: the app's download MAY stop for a moment and wait, keeping its bytes, and SHALL then go on as the app's while the app's conditions hold. Streaming the video SHALL leave its download as it is.

The rows keep their own words rather than the design's "Missed last night", because the app's check, which queues its downloads, also runs during a daytime charge on an unmetered network, so "last night" isn't always true.

#### Scenario: Going on with a paused one
- **WHEN** the user paused one of the app's downloads at 20 percent, and later taps its download button on mobile data
- **THEN** it goes on from about 20 percent at once, on mobile data

#### Scenario: A failed one
- **WHEN** one of the app's downloads failed, and the user taps "Try downloading again"
- **THEN** it downloads at once on any connection

#### Scenario: Missed in the night
- **WHEN** the phone was unplugged at 07:00 while 3 of the app's downloads still waited, and at 08:00 on mobile data the user taps "Download now" on one of their rows in the inbox
- **THEN** that video downloads at once on mobile data, without the phone charging, and the other 2 still say "Waiting to download" and wait for the app's next time

#### Scenario: Partly downloaded
- **WHEN** one of the app's downloads stopped at 40 percent when the phone was unplugged, and the user taps "Download now" on its row
- **THEN** it goes on from about 40 percent at once

#### Scenario: Waiting for space
- **WHEN** the limit is 10 GB, downloads take 10.2 GB, 3 of the app's downloads wait for space, and the user taps "Download now" on one of them
- **THEN** that video downloads past the limit, its row no longer says "Waiting for space", and the inbox's banner says "2 new videos are waiting for space."

#### Scenario: The last one waiting for space
- **WHEN** one of the app's downloads waits for space, no other of the app's downloads waits or runs, and the user taps "Download now" on it
- **THEN** it downloads past the limit, and the inbox's banner and the "Downloads paused" notification go

#### Scenario: Streaming instead
- **WHEN** one of the app's downloads waits, and the user taps its row in the inbox
- **THEN** the video screen opens and streams the video, and the row still says "Waiting to download" when the user goes back

#### Scenario: The app's run starts it first
- **WHEN** the app's own run starts one of its waiting downloads just before the user taps "Download now" on its row
- **THEN** the download stays the app's: it may stop for a moment, while the row says "Waiting to download" with its button, and then goes on from its bytes as the app's, with its progress ring; if the app's run then stops, such as when the phone is unplugged, the row says "Waiting to download" with its "Download now" button again, so the user can tap it again

### Requirement: The app's downloads work quietly
The app's downloads SHALL make no sound. While they run, they SHALL show only the silent progress notification that the downloads spec's "A notification shows the progress of the app's own downloads" describes. The one other notification they may cause is the silent one that says they wait for space, as the downloads spec's "A notification says when the app's own downloads wait for space" says. They SHALL send only the requests that a download the user asks for sends. The app's log lines for them SHALL be constant text with counts, and SHALL hold no video ID, title, channel or link.

#### Scenario: No notification
- **WHEN** the app downloads its videos at night, and Dewfall's notifications aren't allowed
- **THEN** no notification shows for them, and they make no sound

#### Scenario: Only the progress notification
- **WHEN** the app downloads its videos at night with Dewfall's notifications allowed
- **THEN** only the silent "Downloading new videos" notification shows for them while they run, and "Downloads paused" if they wait for space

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

### Requirement: The app's overnight work tries again with a growing wait
When a run of the app's overnight work ends with its check failed, or with one of the app's downloads waiting for a connection or for space under the storage limit, or stopped by a failure on the phone, the app SHALL run the work again about 15 minutes later, then wait twice as long after each next such end, up to 4 hours, unless the two requirements below say otherwise. Each try SHALL run only while the phone charges on an unmetered network that Android sees as connected to the internet.

#### Scenario: A short drop of the connection
- **WHEN** one of the app's downloads is at 40 percent at 23:00, the internet of the home Wi-Fi drops for 5 minutes while the phone stays plugged in, and the download sees the connection drop
- **THEN** the app goes on with it from about 40 percent about 15 minutes later, without checking every channel again

#### Scenario: The limit raised in the evening
- **WHEN** one of the app's downloads waits for space under the storage limit at 22:00, and the user raises the limit at 22:20
- **THEN** the app's try at about 22:15 finds no room yet, and its try at about 22:45 downloads it

#### Scenario: Unplugged before a try
- **WHEN** the app's next try is due at 23:30, and the user unplugs the phone at 23:20 and plugs it in on Wi-Fi at 07:00
- **THEN** the try doesn't run before 07:00, and runs once the phone charges on an unmetered network

#### Scenario: What the log keeps
- **WHEN** the app's overnight work sets a try
- **THEN** the log says the try's number and its wait in minutes, and names no video or channel

### Requirement: The app's tries stop after five in a row
After the fifth try in a row that ends as "The app's overnight work tries again with a growing wait" says, the app SHALL NOT try again, and SHALL wait for its next time, 12 hours or more later. A run that ends with nothing to try again, a run that a download failing for want of room or a YouTube block of a download ends, and the end of the fifth try SHALL start the count of tries again. A run that Android stops SHALL neither count as a try nor start the count again.

#### Scenario: YouTube not loading all night
- **WHEN** the phone charges on home Wi-Fi whose internet works, YouTube isn't loading from 23:00 until the morning, none of the app's downloads waits, and the app's work runs at 23:00
- **THEN** the app tries again at about 23:15, 23:45, 00:45, 02:45 and 06:45, and then doesn't run its work by itself before about 18:45

#### Scenario: No internet
- **WHEN** a try is due at 23:15, and the internet of the home Wi-Fi is down from 23:10 until 01:00 while the phone stays plugged in
- **THEN** the try doesn't run before Android sees the internet again, and runs soon after 01:00

#### Scenario: A try that works
- **WHEN** the app's second try of the night downloads every waiting video, and the app's run on the next night ends with its check stopped because YouTube isn't loading
- **THEN** the app tries again about 15 minutes after that run, not after 1 hour

#### Scenario: Android ends a try's run
- **WHEN** Android ends the run of the app's first try after 10 minutes of downloads, while the phone still charges on Wi-Fi
- **THEN** the app goes on with its downloads as soon as Android lets it, and that end is not a try

### Requirement: A download of the app's that finds no room or that YouTube blocks ends the night
When one of the app's downloads fails because the phone has no room for it, or waits because YouTube blocked it or answered in a way the app can't read, the app SHALL stop downloading by itself until its next check is due, 12 hours or more later, with no try in between, also when the run's check failed. A download that fails otherwise, such as one that YouTube blocked three times in a row, SHALL fail as the downloads spec says, and the app SHALL go on with its other downloads.

#### Scenario: No room on the phone
- **WHEN** one of the app's downloads fails with "Not enough space on this phone" and 5 more of the app's wait
- **THEN** the app stops downloading by itself that night, with no try, and the 5 still say "Waiting to download"

#### Scenario: YouTube blocks a download at night
- **WHEN** YouTube blocks one of the app's downloads at night for the first time, and the download waits
- **THEN** the app downloads nothing more by itself that night, with no try, and goes on with its downloads after its next check

### Requirement: A run that loses its place in Android's schedule ends and runs again
When a new process goes on with a run of the app's overnight work while Android's job scheduler holds no job for it, the run SHALL end by itself within about a minute of its start, as a run that Android stops ends, keeping what its check saved and its download's bytes. The app SHALL then run the work again about 15 minutes later, only while the phone charges on an unmetered network.

#### Scenario: Two ends of the process in one night
- **WHEN** the app's process ends during one of its downloads at 40 percent, a new process goes on with it without a job, and a minute later that process ends too
- **THEN** the download goes on from about 40 percent about 15 minutes after the new process started, while the phone charges on an unmetered network, without the app being opened

#### Scenario: Unplugged after a new process's start
- **WHEN** a new process goes on with the app's download without a job, and the user unplugs the phone 5 minutes later
- **THEN** no more of it downloads while the phone is unplugged, and it goes on from its bytes the next time the phone charges on an unmetered network

### Requirement: A run that ends for its lost place is no try, once per process
A run that ends because it lost its place in Android's schedule SHALL neither count as a try nor start the count of tries again. Each start of the app's process SHALL end at most one run this way. A process that ends again in the seconds before the run ends MAY leave the app's downloads until the app's process next starts, and they SHALL then go on from their bytes the next time the phone charges on an unmetered network.

#### Scenario: During a try
- **WHEN** the run of the app's second try of the night goes on in a new process without a job
- **THEN** the run ends by itself, the work runs again about 15 minutes later, and a run that then asks for a try waits for the third try's wait, 1 hour

### Requirement: The overnight work tries waiting subtitle saves after its downloads
Each run of the overnight work SHALL, after the app's own downloads, try the waiting subtitle saves again, as the transcript-search spec's "A save that fails tries again in the overnight work" says. That step SHALL NOT count as one of the overnight work's tries, and a step that fails SHALL NOT change how the run ends or when the work tries again. A stop while it runs SHALL stop it, as it stops the downloads.

#### Scenario: A night with waiting saves
- **WHEN** the overnight run's check, cleanup and downloads end, and two subtitle saves wait
- **THEN** the run tries the two saves, then ends as the downloads decided

#### Scenario: The step fails
- **WHEN** the step that tries waiting saves fails on the phone
- **THEN** the run ends as its downloads decided, and the work's next try is the same as without the step

#### Scenario: The phone leaves its charger during the step
- **WHEN** WorkManager stops the overnight work while it tries a waiting save
- **THEN** the try stops, the save keeps waiting, and the work runs again once its conditions hold

### Requirement: The overnight subtitle step skips a run that YouTube blocked or that has no job
The step that tries waiting subtitle saves SHALL NOT run, so it sends nothing, in a run whose downloads ended because YouTube blocked or broke one, which ends the night, or in a run that ends by itself because Android's job scheduler holds no job for it. Once any subtitle save has failed during a run for one of the reasons that stop the step at a try, which are no connection, YouTube's bot check, or an answer the YouTube layer can't read, that run SHALL start no try of a waiting save, however its downloads ended. Such a save MAY be one after a download or one after a watch mark, and it counts when it fails between the run's start and the step's end, whatever the phone's clock says. A save that failed before the run started, or in an earlier process of the app, SHALL NOT count. The waiting saves that a run doesn't try SHALL wait for a later run, and their count of tries SHALL NOT change.

#### Scenario: YouTube blocked a download
- **WHEN** the overnight run's downloads end because YouTube blocked a download, and a subtitle save waits
- **THEN** the run sends no request for the save, which waits for a later run

#### Scenario: YouTube blocked a download's subtitle save
- **WHEN** the overnight run's last download finishes, YouTube's bot check answers that download's own subtitle save, and another video's save waits with 2 tries
- **THEN** the run sends no request for the waiting save, which still has 2 tries, and the next overnight run tries it

#### Scenario: A watch mark's save fails during the run
- **WHEN** the user marks a video watched while the overnight run downloads, that video's save fails because of YouTube's bot check, and the run's downloads end well
- **THEN** the run tries no waiting save

#### Scenario: A download's subtitle save finds a private video
- **WHEN** a download's own subtitle save finds during the run that the video is now private, no other save fails, and another video's save waits
- **THEN** the run tries the waiting save after its downloads

#### Scenario: The app's process ended after the failed save
- **WHEN** a download's subtitle save fails because of YouTube's bot check, the app's process ends, and the overnight work runs again in a new process
- **THEN** the new run tries the waiting saves after its downloads, unless a save fails that way during it too

#### Scenario: The run has no job behind it
- **WHEN** an overnight run ends by itself because Android's job scheduler holds no job for it, and a subtitle save waits
- **THEN** the run tries no save, and the save waits for the work's next run

### Requirement: The overnight work deletes old subtitles after its cleanup
Each run of the overnight work SHALL, right after its cleanup of downloads and before its downloads, delete the subtitles that "Keep subtitles for" makes old, as the transcript-search spec's "Saved subtitles are kept for the chosen time" says. That step SHALL NOT count as one of the overnight work's tries, and a step that fails SHALL NOT stop the run's downloads or change when the work tries again. A stop while it runs SHALL leave every video's subtitles whole.

#### Scenario: A night with old subtitles
- **WHEN** "3 months" is chosen, the overnight run's check and cleanup end, and 12 videos' subtitles are older than 90 days
- **THEN** the run deletes those 12 videos' subtitles, then runs its downloads

#### Scenario: The step fails
- **WHEN** the step that deletes old subtitles fails on the phone
- **THEN** the run's downloads still run, the run ends as they decide, and the work's next try is the same as without the step

#### Scenario: The phone leaves its charger during the step
- **WHEN** WorkManager stops the overnight work while it deletes old subtitles
- **THEN** each video keeps either all of its saved subtitles or none of them, and a later run deletes what is still old

#### Scenario: A run whose check failed
- **WHEN** the overnight run's check can't reach YouTube, and some subtitles are old
- **THEN** the run still deletes them, because the step sends nothing
