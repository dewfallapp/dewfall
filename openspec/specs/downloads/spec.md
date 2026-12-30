# downloads Specification

## Purpose
Keeps a video's files on the phone so it plays without internet: a download the user starts from the video screen or the inbox, which runs in a background job that no screen owns, one video at a time, goes on after the process ends, the phone restarts or the connection drops, and says why when it can't finish.

## Requirements

### Requirement: The user can download a video
The app SHALL let the user download a video that isn't a live stream and isn't waiting to start, from the video screen and from the inbox. A download SHALL keep one video format and one audio format of the video in the app's own storage, or one format that has both, chosen as the player chooses the formats on an unmetered network, but with a shorter side of at most 720 pixels, and only formats the phone can decode. A download SHALL start right away on any connection, mobile data included, whether or not the phone charges, because the user asked for it. A video whose formats the phone can't decode SHALL fail with "Download failed". Asking again for a video that is downloading or downloaded, or whose download the user asked for and that waits, SHALL change nothing. Asking for a video whose download the app queued by itself and that waits SHALL make it the user's download, as the background-sync spec's "A download of the app's that the user touches becomes the user's" says.

#### Scenario: Downloading from the video screen
- **WHEN** the user taps "Download" on a video's screen, and the phone stays connected
- **THEN** the video downloads, and the screen says "Downloaded" once every file it keeps is on the phone

#### Scenario: Asking twice
- **WHEN** the user taps "Download" for a video in the inbox, then opens the video and taps the chip while it downloads
- **THEN** one download runs, and the tap on the chip pauses it

#### Scenario: Asking for one of the app's waiting downloads
- **WHEN** a download that the app queued by itself waits, and the user taps "Download now" on its row
- **THEN** one download of the video runs, as the user's, with the bytes it had

#### Scenario: Quality
- **WHEN** a video has video formats with a shorter side of 360, 720 and 1080 pixels, and the phone decodes all of them
- **THEN** the download keeps the 720 pixel one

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

### Requirement: A download can be paused and go on
Tapping a running download's control SHALL pause it, and the files it has so far SHALL stay. A paused download SHALL say "Paused" with how far it got, and SHALL go on only when the user taps the download control again, from the bytes it already has. Pausing a download SHALL let the next one in the queue that can run start: a download the app queued by itself runs only as the background-sync spec says.

#### Scenario: Pausing
- **WHEN** a download is at 42 percent and the user taps its progress ring
- **THEN** it stops within a few seconds, says "Paused, 42%", and stays paused after the app is closed and opened again

#### Scenario: Going on
- **WHEN** the user taps the download button of a video paused at 42 percent
- **THEN** it says "Waiting to download" or "Downloading, 42%", and goes on from there

### Requirement: A download that can't finish says why
A download SHALL fail, keep no partial files, and say "Download failed" when YouTube says the video can't be watched, or when the phone decodes none of its formats. It SHALL say "Download failed" and keep its partial files when YouTube can't be read for it after three tries in a row, because that may pass. It SHALL say "Not enough space on this phone" and keep its partial files when the phone's free storage can't hold the rest of the files, unless the storage limit already stops it, as "The storage limit stops the app's own downloads" says. A failed download SHALL show the download button, and a tap SHALL try again, from the kept bytes when there are any. A link that YouTube refuses because it expired SHALL be fetched again without failing the download.

#### Scenario: A private video
- **WHEN** the user downloads a video that becomes private before its download starts
- **THEN** the video says "Download failed" and the phone keeps none of its files

#### Scenario: A full phone
- **WHEN** the phone has less free space than the rest of the video's files, and the storage limit doesn't already stop the download
- **THEN** the video says "Not enough space on this phone", and a tap on the download button after space was freed goes on from the bytes it had

#### Scenario: An expired link
- **WHEN** a paused download goes on the next day, after its links expired
- **THEN** the app fetches new links and goes on from where it stopped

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

### Requirement: Downloads stay private
A download SHALL send requests only to YouTube, through the YouTube layer: its stream links call, and requests for the files' bytes, which SHALL follow the same rules as playback's: only HTTPS to googlevideo.com and its subdomains, with every redirect's host checked. The other requests SHALL be for the download's thumbnail, only to i.ytimg.com, YouTube's image host for thumbnails, which SHALL follow the rules of the list-images spec's "Images load only from YouTube's image hosts", and, once the download finishes, those that save the video's subtitles, as the transcript-search spec's "Dewfall saves a video's subtitles when its download finishes" says: the video's page and its subtitle track's file, from YouTube through the YouTube layer. The files SHALL live in the app's own storage, where no other app can read them and backups and phone transfers leave them out, under names that hold no video ID. The app SHALL never log a video's ID, title, link or file name for a download. WorkManager writes its own log lines, which the app can't turn off, so the work the app gives it SHALL carry no video ID, title, link or file name.

#### Scenario: Logs while downloading
- **WHEN** the user downloads a video, pauses it, goes on, and it finishes
- **THEN** the app's log lines, WorkManager's included, hold no ID, title, link or file name

#### Scenario: Where the files are
- **WHEN** a video is downloaded
- **THEN** its files are inside the app's own storage, and their folder's name is not the video's ID

#### Scenario: A thumbnail link to another host
- **WHEN** a download's saved thumbnail link points to a host other than i.ytimg.com, YouTube's image host for thumbnails, or uses plain HTTP
- **THEN** the download sends no request for it, keeps no thumbnail, and finishes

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

### Requirement: The Downloads screen's top bar
The Downloads screen's top bar SHALL show "Dewfall", "Downloads" under it, and a search button, which a screen reader SHALL hear as "Search" and which opens the "Choosing a search" sheet, as the transcript-search spec says. It SHALL have no back arrow and no menu button.

#### Scenario: The top bar
- **WHEN** the user opens the Downloads screen
- **THEN** the top bar says "Dewfall" and "Downloads", and has a search button and no back arrow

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

### Requirement: A failed download's row
A failed download's row SHALL show the error glyph and "Download failed", or "Not enough space on this phone" when that is why, with "Try again" and "Cancel". Only the glyph SHALL use the error color. "Try again" SHALL go on from the bytes the download kept, as a tap on the download button does.

#### Scenario: A full phone
- **WHEN** a download failed because the phone's storage was full
- **THEN** its row shows the error glyph, "Not enough space on this phone", "Try again" and "Cancel"

### Requirement: A finished download's row
A row in "On this phone" SHALL show the video's thumbnail with its length, its title, its channel name, the size of its video and audio files, such as "940 MB" or "1.2 GB", and a "Remove download" button. Sizes SHALL count 1,000 bytes to a kilobyte, as Android's storage settings do, with one decimal under 10 of a unit.

#### Scenario: A finished download
- **WHEN** a finished download's files take 940,000,000 bytes
- **THEN** its row says "940 MB", with a "Remove download" button

### Requirement: Pause and Resume on the Downloads screen
"Pause" SHALL pause a running or waiting download, keep its bytes, and let the next one in the queue start, as the download control does. "Resume" SHALL put a paused download back in the queue, at its end, to go on from the bytes it has. A paused download SHALL go on only when the user taps "Resume" or its download control elsewhere.

#### Scenario: Pausing a waiting download
- **WHEN** one video downloads, a second waits, and the user taps the second one's "Pause"
- **THEN** the second says "Paused", and stays paused when the first finishes

#### Scenario: Resuming
- **WHEN** the user taps "Resume" on a download paused at 42 percent
- **THEN** it says "Waiting to download" or "Downloading", and goes on from about 42 percent

### Requirement: Cancelling a download
"Cancel" SHALL end the download, whatever its state, and delete every file it has so far, without asking first. A running download SHALL stop within a few seconds, and the next one in the queue that can run SHALL start: a download the app queued by itself runs only as the background-sync spec says. The video SHALL then show the "Download" button wherever it shows a download control.

#### Scenario: Cancelling a running download
- **WHEN** a download is at 42 percent and the user taps its "Cancel"
- **THEN** its row goes, its files are deleted from the phone, the next waiting download that can run starts, and the video's screen shows "Download"

#### Scenario: Cancelling a failed download
- **WHEN** a download failed with its partial files kept and the user taps "Cancel"
- **THEN** its row goes and its partial files are deleted

### Requirement: Removing a download
"Remove download" SHALL delete a finished download's files, without asking first, and show the message "Download removed". The video SHALL then show the "Download" button wherever it shows a download control, and downloading it again SHALL fetch it anew.

#### Scenario: Removing a finished download
- **WHEN** the user taps "Remove download" on a finished download
- **THEN** its row goes, "Download removed" shows, its files are deleted from the phone, and the inbox row of that video shows its download button

### Requirement: No files stay behind
Once a download is cancelled or removed, the phone SHALL keep none of its files, also when the app's process ends in between: files that no download owns any more SHALL be deleted the next time downloads run.

#### Scenario: The process ends during a cancel
- **WHEN** the app's process ends after a download's row went but before its files were deleted, and the user later downloads another video
- **THEN** the first download's files are deleted before the new download starts

### Requirement: Tapping a row opens the video
Tapping a row of the Downloads screen, outside its buttons, SHALL open that video's video screen, with the Downloads screen underneath, so going back shows it as it was. Tapping a second time while the video screen opens SHALL NOT open it twice. A screen reader SHALL hear each row's text as one item, and each of its buttons as a separate one.

#### Scenario: Opening a finished download
- **WHEN** the user taps a row in "On this phone"
- **THEN** that video's screen opens, and one back gesture returns to the Downloads screen at the same scroll position

### Requirement: The Downloads screen says when there are no downloads
When the phone keeps no download, the Downloads screen SHALL show the download glyph in a round disc, then "No downloads yet", then "Download a video from its screen or your inbox to keep it on this phone." It SHALL show no button and SHALL NOT suggest videos.

#### Scenario: No downloads
- **WHEN** the user has never downloaded a video and opens the Downloads screen
- **THEN** it says "No downloads yet" and "Download a video from its screen or your inbox to keep it on this phone."

### Requirement: The Downloads screen says when it can't be read
When the app can't read what it keeps on the phone for the Downloads screen, it SHALL show the error glyph, "Your downloads can't be shown" and "Dewfall couldn't read what it keeps on this phone. Restarting the app may help.", and SHALL NOT crash. Its search button and the navigation bar SHALL still work. When the screen shows again after its read stopped, it SHALL read again.

#### Scenario: A damaged database
- **WHEN** the downloads can't be read and the user opens the Downloads screen
- **THEN** it says "Your downloads can't be shown", the app stays open, and tapping "Inbox" shows the inbox

### Requirement: A button that can't do its work changes nothing
When a tap on "Pause", "Resume", "Try again", "Cancel" or "Remove download" can't change what the phone keeps, the row SHALL stay as it was, so it shows what the phone holds, and the app SHALL NOT crash. "Download removed" SHALL show only once the download is gone.

#### Scenario: A write that fails
- **WHEN** the database refuses the write of a tap on "Remove download"
- **THEN** the row stays, no "Download removed" shows, and the app stays open

### Requirement: The Downloads screen fits any window
On a phone the Downloads screen SHALL stay in portrait. In any wider window it SHALL keep its content in one centered column of readable width, and its background SHALL fill the window and draw under the system bars. No text or control SHALL sit under the system bars, the display cutout, the mini player or the navigation bar. Text SHALL wrap at large font sizes and never be cut off. It SHALL work in light, dark and dynamic color.

#### Scenario: A large font
- **WHEN** the font size is at its largest
- **THEN** every title, channel name, status line and button label wraps or moves to its own line, and none is cut off

#### Scenario: The mini player
- **WHEN** a video plays in the mini player and the user scrolls the Downloads screen to the end
- **THEN** the last row's button sits fully above the mini player and the navigation bar

### Requirement: The Downloads screen keeps its state
A configuration change SHALL keep the Downloads screen's scroll position. After the system ends the app's process in the background, the Downloads screen SHALL come back with what the phone keeps, and its scroll position. The state Android saves for it SHALL hold no video ID, title or channel name.

#### Scenario: A theme change
- **WHEN** the user scrolled down the Downloads screen and the theme changes
- **THEN** the screen shows the same downloads at the same scroll position

### Requirement: The Downloads screen keeps downloads private
The Downloads screen SHALL never log a video's ID, title or file name, or a channel's name, and SHALL send nothing to any server, apart from the requests of a download that the user started or resumed, which go only to YouTube, as "Downloads stay private" says, and the thumbnails, as the list-images spec says.

#### Scenario: Opening the Downloads screen offline
- **WHEN** the phone has no connection and the user opens the Downloads screen
- **THEN** it lists the downloads as the phone keeps them, with the thumbnails that finished downloads kept and those that are in the app's cache, and no request goes to YouTube

### Requirement: The Downloads screen shows the space downloads take
The Downloads screen SHALL show a card at its top, under the top app bar and above the list of downloads, that says "Offline storage" and the space that downloads take on the phone against the storage limit, such as "3.6 GB / 10 GB", in kB, MB or GB, with 1,000 bytes to a kilobyte, and with the numbers in the phone's own number format, and under them a bar filled to the part of the limit in use. Above the limit the bar SHALL be full. Until the limit is read, the card SHALL show the space alone, with no bar. When the space can't be read, the card SHALL show its heading with no amount and no bar. A screen reader SHALL read the card as one item, with its heading, the space and the limit. The inbox SHALL NOT show the space.

#### Scenario: Opening the Downloads screen
- **WHEN** the user opens the Downloads screen with 3.6 GB of downloads on the phone and a limit of 10 GB
- **THEN** the first thing under the top app bar is a card that says "Offline storage" and "3.6 GB / 10 GB", with a bar filled to about a third

#### Scenario: Above the limit
- **WHEN** the downloads on the phone take 12 GB and the limit is 10 GB
- **THEN** the card says "12 GB / 10 GB" and its bar is full

#### Scenario: The limit changes
- **WHEN** the Downloads screen shows "3.6 GB / 10 GB" and the user chooses 20 GB in Settings, then comes back
- **THEN** the card says "3.6 GB / 20 GB", with a bar filled to about a fifth

#### Scenario: The space can't be read
- **WHEN** the limit is 10 GB and the phone can't read the space downloads take
- **THEN** the card shows "Offline storage" with no amount and no bar

#### Scenario: With a screen reader
- **WHEN** TalkBack moves to the card
- **THEN** it reads "Offline storage", the space and the limit as one item

### Requirement: The space counts every byte downloads keep
The space on the storage card SHALL count every byte that downloads keep: the video and audio files' bytes as the download job last recorded them, finished downloads' files and the partial files that waiting, downloading, paused and failed downloads keep, plus the saved thumbnails of finished downloads, by their files' sizes on the phone. It SHALL change by itself while the screen shows, as downloads grow or go. With nothing downloaded it SHALL say zero. When the phone can't read the space, the card SHALL show its heading with no amount.

#### Scenario: Finished and partial downloads
- **WHEN** one video is downloaded with 2.5 GB of files, and another is paused with 1.1 GB of its files on the phone
- **THEN** the card says "3.6 GB"

#### Scenario: While a download runs
- **WHEN** the Downloads screen is open and a download runs
- **THEN** the space on the card grows as the download's files grow, without leaving the screen

#### Scenario: A download stops between two records of its bytes
- **WHEN** a download stops between two of the download job's records of its bytes, such as when the app ends, the download pauses or the connection drops
- **THEN** the card counts that download's last recorded bytes, which can be up to about a second of downloading less than its files hold, until the download runs again

#### Scenario: A failed download that keeps nothing
- **WHEN** a download fails because the video became private, and its partial files are deleted
- **THEN** the space on the card no longer counts them

#### Scenario: Nothing downloaded
- **WHEN** the user opens the Downloads screen before downloading any video
- **THEN** the card says "Offline storage" and a space of zero

#### Scenario: The space can't be read
- **WHEN** the phone can't read the space downloads take
- **THEN** the card shows "Offline storage" with no amount, and the rest of the Downloads screen stays as it is

#### Scenario: A saved thumbnail
- **WHEN** a finished download keeps 940,000,000 bytes of video and audio files and a thumbnail of 30,000 bytes
- **THEN** the card counts 940,030,000 bytes for it

### Requirement: Only a finished download plays
A download's files SHALL play only once the download is done and its files match it, as the player spec defines that. A download that waits, runs, is paused or failed SHALL never play from its partial files, and its video SHALL stream when its playback starts. Playing a downloaded video SHALL NOT change its download, and checking its files SHALL NOT change its status, even when a file is missing.

#### Scenario: Playing while it downloads
- **WHEN** the user opens a video that the player doesn't hold while its download runs
- **THEN** the video streams, and the download goes on and finishes as it would have

#### Scenario: A finished download
- **WHEN** a download finishes, its files still match it, and the user opens its video, which the player doesn't hold
- **THEN** the video plays from the download's files, and the download still says "Downloaded"

### Requirement: The Downloads screen shows which videos are kept
Every row of a kept video on the Downloads screen, in "Downloading" and in "On this phone", SHALL show the design system's "Kept" badge, the `keep` glyph and the word "Kept", at the start of its meta line, after the "CC" badge when the row has one, as the transcript-search spec's "Video rows mark searchable subtitles" says, and before the channel name. A screen reader SHALL read "Kept" with the row's text, and the glyph SHALL add nothing. The badge SHALL follow the mark as the database holds it.

#### Scenario: A kept download
- **WHEN** a finished download's video is kept
- **THEN** its row shows "Kept" with the `keep` glyph, then the channel name and the size of its files

#### Scenario: A kept download with saved subtitles
- **WHEN** a finished download's video is kept and its subtitles are saved
- **THEN** its row shows "CC", then "Kept", then the channel name

#### Scenario: A download that isn't kept
- **WHEN** a download's video isn't kept
- **THEN** its row shows no Kept badge

#### Scenario: Kept from the video screen
- **WHEN** the user opens a download's video from the Downloads screen, taps "Keep", and goes back
- **THEN** the row shows "Kept"

#### Scenario: Cleared from the video screen
- **WHEN** the user opens a kept download's video from the Downloads screen, taps "Kept", and goes back
- **THEN** the row shows no Kept badge

#### Scenario: Large font
- **WHEN** the font size is at its largest
- **THEN** the badge's word shows in full, and the meta line wraps

### Requirement: The Downloads screen only shows the mark
The Downloads screen SHALL have no control that keeps a video or clears its mark: a row opens the video screen, where the Keep chip is. When the marks can't be read, the rows SHALL show no Kept badge, and the screen SHALL work as before.

#### Scenario: The marks can't be read
- **WHEN** the Downloads screen shows and the app can't read which videos are kept
- **THEN** the rows show no Kept badge, and the list, its buttons and the storage card work as before

### Requirement: The inbox, the channel page and Search YouTube show no Kept badge
The inbox, the channel page and Search YouTube SHALL show no Kept badge, as their frames show none.

#### Scenario: The inbox
- **WHEN** a video in the inbox is kept
- **THEN** its inbox row looks as it did before it was kept

### Requirement: A download keeps its thumbnail
Once a download's files are complete, and before it counts as finished, the app SHALL save one size of the video's thumbnail with the download, from the thumbnail links saved with it: the smallest size at least as wide as a video row's thumbnail box at twice the default font size on this phone, or the widest when none is. A thumbnail that can't be saved SHALL NOT stop the download from finishing. The thumbnail SHALL be kept and deleted with the download's files.

#### Scenario: A download finishes
- **WHEN** a video with a thumbnail link on i.ytimg.com finishes downloading while the phone has a connection, and the request for its thumbnail answers with a 200 image of at most 1 MiB
- **THEN** its thumbnail is on the phone, in the same private place as its files

#### Scenario: The thumbnail can't be saved
- **WHEN** a download's files are complete, and the thumbnail's request fails or its answer isn't a 200 image of at most 1 MiB
- **THEN** the download finishes anyway, and its rows load the thumbnail from its links, as before

#### Scenario: A video with no thumbnail
- **WHEN** a video with no thumbnail links finishes downloading
- **THEN** no request is made for a thumbnail, and the download finishes

#### Scenario: Removing the download
- **WHEN** the user removes or cancels a download that kept its thumbnail
- **THEN** the thumbnail is deleted from the phone with the download's other files

### Requirement: A saved thumbnail doesn't count as the video
A download's saved thumbnail SHALL NOT count toward the size that the download's row shows, and SHALL NOT keep a finished download from playing from its files. The space downloads take SHALL count it, by its file's size on the phone.

#### Scenario: Playing it offline
- **WHEN** a finished download kept its thumbnail, and the user plays the video without a connection
- **THEN** it plays from its files on the phone, as a download without a thumbnail does

#### Scenario: The size of a download
- **WHEN** a finished download keeps 940,000,000 bytes of video and audio files and its thumbnail
- **THEN** its row says "940 MB", and the space on the Downloads screen counts the 940,000,000 bytes and the thumbnail's bytes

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

### Requirement: The storage limit stops the app's own downloads
A download that the app starts by itself SHALL NOT start a file, or a part of a file, that could take the space that downloads take, as the Downloads screen's card counts it, past the storage limit, counting what the download still needs of its files and its thumbnail. It SHALL keep the bytes it has and wait for space, until the app's next overnight run tries it again. The limit SHALL never delete a download to make room. The limit SHALL be checked before the phone's free storage: a download that the limit doesn't let start its next file, or the first part of a file whose size YouTube didn't give, SHALL wait for space even when the phone's free storage can't hold the rest of its files either, and the app SHALL NOT ask Android to clear cache for it.

#### Scenario: The app's own download doesn't fit
- **WHEN** the limit is 10 GB, downloads take 9.5 GB, and a download that the app started by itself needs 800 MB more
- **THEN** it writes nothing more, keeps its bytes, and waits for space

#### Scenario: Waiting until the next night
- **WHEN** a download that the app started by itself waits for space during an overnight run
- **THEN** that run downloads none of the app's own downloads after it, and the next overnight run tries it again, from the bytes it has

#### Scenario: The app's own download fits
- **WHEN** the limit is 10 GB, downloads take 9.0 GB, and a download that the app started by itself needs 800 MB more
- **THEN** it downloads

#### Scenario: Lowering the limit
- **WHEN** downloads take 8 GB and the user chooses a limit of 5 GB
- **THEN** every download stays on the phone, the app's own downloads wait for space, and one of them that is writing a file just then stops before its next part of about 10 MB and keeps what it wrote

#### Scenario: The limit can't be read
- **WHEN** the user chose 5 GB, and the phone can't read the settings while a download that the app started by itself would start a file
- **THEN** it writes nothing more and waits for space, even though Settings shows the default of 10 GB, and once the settings can be read again, the user's 5 GB applies

#### Scenario: Its thumbnail counts too
- **WHEN** the limit is 10 GB, downloads take 9.6 GB, and a download that the app started by itself needs 399.5 MB more, which with its thumbnail could take up to 400.5 MB
- **THEN** it writes nothing more and waits for space

#### Scenario: Between two files of a download
- **WHEN** a download that the app started by itself has written its video file, and the user lowered the limit meanwhile, so its audio file would now take the space past the limit
- **THEN** it doesn't start the audio file, and keeps its video file

#### Scenario: A file whose size YouTube doesn't give
- **WHEN** a download that the app started by itself has a file whose size YouTube didn't give, and the space left under the limit is 25 MB
- **THEN** it writes that file in parts of at most about 10 MB while the next part still fits, keeps what it wrote, and waits for space before a part that could take the space past the limit

#### Scenario: A full phone with the limit reached too
- **WHEN** the limit is 10 GB, downloads take 9.9 GB, the phone has 100 MB free, and a download that the app started by itself needs 800 MB more
- **THEN** it writes nothing more, keeps its bytes, waits for space, doesn't say "Not enough space on this phone", and the app doesn't ask Android to clear cache for it

#### Scenario: Less than a part left for a file whose size YouTube doesn't give
- **WHEN** a download that the app started by itself has a file whose size YouTube didn't give, and the space left under the limit is 5 MB
- **THEN** it writes nothing of that file, keeps its bytes, waits for space, and the app doesn't ask Android to clear cache for it

#### Scenario: A full phone under the limit
- **WHEN** the limit is 10 GB, downloads take 5 GB, the phone has 100 MB free, and a download that the app started by itself needs 800 MB more
- **THEN** the app asks Android to make room, and when Android can't, the download says "Not enough space on this phone" and keeps its bytes

### Requirement: A tapped download ignores the limit but counts toward it
A download that the user taps SHALL run whatever the storage limit, even when it takes the space past the limit, because the user asked for it then and there. Its bytes SHALL count in the space, so the app's own downloads wait for space sooner.

#### Scenario: The user's own download past the limit
- **WHEN** the limit is 10 GB, downloads take 9.8 GB, and the user taps "Download" on a video of 800 MB
- **THEN** the video downloads, and the card then says "11 GB / 10 GB"

#### Scenario: The app's own download after it
- **WHEN** the user's own download took the space to 10.6 GB of a 10 GB limit, and a download that the app started by itself comes next
- **THEN** it writes nothing and waits for space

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

### Requirement: A notification says when the app's own downloads wait for space
When the app's own downloads begin to wait for space, the app SHALL post one notification in its "Downloads" channel, which makes no sound, with the title "Downloads paused" and, with the count of the app's own downloads that wait:
- "Storage is full at your 10 GB limit. 3 new videos are waiting for space." when the space that downloads take is at or above the storage limit;
- "Storage is nearly full at your 10 GB limit. 3 new videos are waiting for space." when it is below the limit;
- "Dewfall can't check its storage right now. 3 new videos are waiting." while the space or the limit can't be read.

With one video, the sentence SHALL be "1 new video is waiting for space." or "1 new video is waiting.". The first two SHALL offer "Raise limit", which opens the Settings screen, and "Manage downloads", which opens the Downloads screen. The third SHALL offer only "Manage downloads". A tap on the rest of the notification SHALL open the app. It SHALL name no video. When the user's lock screen hides sensitive notification content, the lock screen SHALL show only "Downloads paused". While it shows, when the count of the app's own downloads that wait, the storage limit, or which of the three sentences applies changes, the app SHALL update it in place, without sound or vibration, keeping its place among the notifications and the time it first showed. It SHALL go when the wait ends. Once the user swipes it away, it SHALL NOT show again until a later wait begins: neither opening the app, nor the app's later tries during the wait, nor a change of the count or the limit SHALL post it again. The app SHALL NOT ask for the notification permission, so Android shows it only when the user allows Dewfall's notifications.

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

#### Scenario: Downloading one of them now
- **WHEN** the notification says "3 new videos are waiting for space." and the user taps "Download now" on one of the waiting videos
- **THEN** the notification says "2 new videos are waiting for space.", with no sound, in the same place

#### Scenario: A video joins the wait
- **WHEN** the notification says "2 new videos are waiting for space." and the app's check queues a new video
- **THEN** the notification says "3 new videos are waiting for space."

#### Scenario: A lower limit
- **WHEN** the notification says "Storage is full at your 10 GB limit." and the user chooses 5 GB in Settings
- **THEN** it says "Storage is full at your 5 GB limit.", with the same count

#### Scenario: The storage can't be checked any more
- **WHEN** the notification says "Storage is full at your 10 GB limit." and the space that downloads take can't be read any more
- **THEN** it says "Dewfall can't check its storage right now." with the count, and offers only "Manage downloads"

#### Scenario: Swiped away, then the count changes
- **WHEN** the user swiped the notification away, and then a video joins the wait or the user lowers the limit
- **THEN** the notification doesn't show again

#### Scenario: The lock screen
- **WHEN** the user's lock screen hides sensitive notification content, the phone is locked and the notification shows
- **THEN** the lock screen shows "Downloads paused" with no limit and no count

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
