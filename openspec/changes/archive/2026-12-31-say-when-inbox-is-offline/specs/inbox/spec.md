# Spec Delta

## ADDED Requirements

### Requirement: The inbox says when the phone is offline
While the phone is offline, the inbox SHALL show a banner above its cards, or above "You're all caught up", with the `wifi_off` glyph in the neutral color and "You're offline. Downloaded videos still play." The banner SHALL have no button and no close button, and SHALL go by itself when the phone has a network again. It SHALL NOT show in the "No channels yet" state or when the inbox can't be read.

#### Scenario: Going offline
- **WHEN** the inbox shows its cards and the user turns airplane mode on, with Wi-Fi off
- **THEN** after about a second the inbox shows, above its cards, the `wifi_off` glyph and "You're offline. Downloaded videos still play.", and a screen reader reads it

#### Scenario: Coming back online
- **WHEN** the offline banner shows and the phone connects to a network
- **THEN** the banner goes, and the rows show their download status as before

#### Scenario: All caught up offline
- **WHEN** the inbox says "You're all caught up" and the phone is offline
- **THEN** the banner shows above "You're all caught up"

### Requirement: Offline means that the phone has no network
For the inbox, the phone is offline when Android reports no network that is set up for the internet, or blocks the network for the app. A network without confirmed internet access, and a connection that the app can't read, SHALL count as online. The first answer after the inbox starts to read the connection SHALL count at once, a network lost after that only once the loss has lasted 1 second, and a network that returns at once.

#### Scenario: Opening the app offline
- **WHEN** the phone is offline and the user opens the app
- **THEN** the banner shows with the cards, without waiting a second

#### Scenario: From Wi-Fi to mobile data
- **WHEN** the phone leaves Wi-Fi and mobile data takes over within a second
- **THEN** no offline banner shows

#### Scenario: A network without confirmed internet
- **WHEN** the phone is on a Wi-Fi that needs a sign-in page
- **THEN** the inbox shows no offline banner, and its rows look as they do online

### Requirement: Reading the connection stays on the phone
The inbox SHALL ask only Android whether the phone is offline. It SHALL send no request to find out, and SHALL NOT log or keep the answer.

#### Scenario: Finding out sends nothing
- **WHEN** the inbox shows and the phone goes offline and online again
- **THEN** no request leaves the phone to find out whether it is offline, and the app's log holds no line about it

### Requirement: The offline banner comes first
The inbox SHALL show one banner at a time: the offline banner first, then the banner of a check that stopped early, then the storage banner.

#### Scenario: Several banners
- **WHEN** the phone is offline, the user's last check couldn't reach YouTube, and the app's own downloads wait for space
- **THEN** only the offline banner shows; once the phone has a network, the check's banner shows; and once the next check starts, the storage banner shows

### Requirement: An offline row says that it can't stream
While the phone is offline, the row of a video with no download, or with a waiting download that the app queued by itself, for space or not, SHALL show the `cloud_off` glyph and "Can't stream right now" on its meta line, in place of its download words, and no download button. Every other row SHALL keep its words and control: a downloaded video, the user's own waiting download, and one that runs, is paused or failed.

#### Scenario: A video that isn't downloaded
- **WHEN** the phone is offline and a video in the inbox has no download
- **THEN** its row shows the `cloud_off` glyph and "Can't stream right now", with no download button

#### Scenario: A video the night missed, offline
- **WHEN** a download that the app queued by itself still waits in the morning, and the phone is offline
- **THEN** its row says "Can't stream right now" with no button, and "Waiting to download" with its "Download now" button again once the phone has a network

#### Scenario: A downloaded video offline
- **WHEN** the phone is offline and a video in the inbox is downloaded
- **THEN** its row shows its check mark, as it does online, and a tap opens the video, which plays from the phone

#### Scenario: The user's own waiting download offline
- **WHEN** the user tapped a row's download button, and the phone went offline before the download was done
- **THEN** the row says "Waiting to download" once the download stopped, with no button, and the download goes on by itself once the phone is connected

#### Scenario: Paused and failed downloads offline
- **WHEN** the phone is offline, and one video's download is paused at 42 percent and another's failed
- **THEN** their rows say "Paused, 42%" and "Download failed", with their buttons

#### Scenario: Download states that can't be read
- **WHEN** the phone is offline and the app can't read the download states
- **THEN** the rows show no status, as they do online

### Requirement: The offline inbox still opens videos and stays quiet
Tapping a row that says "Can't stream right now" SHALL open the video's screen, as any row does. A screen reader SHALL read the offline banner when it appears, and nothing about the connection when it returns. It SHALL read a row's words with its title, length and time ago as one item, and SHALL NOT announce the rows' change by itself.

#### Scenario: Tapping a row that can't stream
- **WHEN** the user taps a row that says "Can't stream right now"
- **THEN** the video's screen opens, and one back gesture returns to the inbox

#### Scenario: A screen reader while the phone goes offline
- **WHEN** a screen reader is on and the phone goes offline while the inbox shows
- **THEN** it reads the banner once and nothing from the rows, and a row that the user reaches reads its title, length, time ago and "Can't stream right now" as one item

### Requirement: A check while offline has the banner read again
When a check that the user started while the offline banner showed ends, and the phone has been offline since, a screen reader SHALL read the offline banner again, after each such check, unless the user has scrolled the banner off the screen. Nothing SHALL change on the screen. A check that only the app started SHALL stay silent, and a check during which the phone goes offline SHALL NOT have the banner read a second time.

#### Scenario: Checking while offline with a screen reader
- **WHEN** a screen reader is on, the offline banner shows, and the user taps "Check for new videos"
- **THEN** once the check has ended, the screen reader reads "You're offline. Downloaded videos still play." again, and it does so again after a second check

#### Scenario: Going offline during a check
- **WHEN** a screen reader is on and the phone goes offline while a check that the user started runs
- **THEN** the screen reader reads the offline banner once, when it appears

#### Scenario: The app's own check while offline
- **WHEN** a screen reader is on, the offline banner shows, and a check that only the app started ends
- **THEN** the screen reader reads nothing about it

## MODIFIED Requirements

### Requirement: The inbox says when a check can't reach YouTube
When the last check stopped because YouTube couldn't be reached, and the user asked for that check, the inbox SHALL show a banner above its cards with the wifi_off glyph and "Couldn't check for new videos. YouTube can't be reached. Check your connection." When it stopped because YouTube isn't loading, and the user asked for it, the banner SHALL show the error glyph and "Couldn't check for new videos because YouTube isn't loading." Both SHALL offer "Try again", which starts a check. The banner SHALL go when the next check starts. A check that only the app asked for SHALL show no check's banner. While the phone is offline, the check's banner SHALL wait, as "The offline banner comes first" says.

#### Scenario: No connection
- **WHEN** the phone has a network that doesn't reach YouTube, and the user taps "Check for new videos"
- **THEN** the inbox still shows the videos it had, with the banner "Couldn't check for new videos. YouTube can't be reached. Check your connection." and "Try again"

#### Scenario: A check while offline
- **WHEN** the phone is offline and the user taps "Check for new videos"
- **THEN** the line reads "Checking for new videos", then "Inbox" again, and the inbox shows the offline banner and no check's banner until the phone has a network again

#### Scenario: YouTube isn't loading
- **WHEN** YouTube refuses the check's requests
- **THEN** the inbox shows the banner "Couldn't check for new videos because YouTube isn't loading." and "Try again"

#### Scenario: Trying again
- **WHEN** the banner shows and the user taps "Try again"
- **THEN** the banner goes, and the line reads "Checking for new videos"

#### Scenario: All caught up
- **WHEN** the inbox says "You're all caught up" and a check can't reach YouTube
- **THEN** the banner shows above "You're all caught up"

#### Scenario: The app's own check fails
- **WHEN** the app's own check stops because the Wi-Fi's internet is down
- **THEN** the line reads "Inbox" again, with no check's banner, and the inbox shows what it showed before

### Requirement: Each inbox video shows its download
Each video row in the inbox SHALL end its meta line with the design system's download status, which follows the video's download as the downloads spec describes:

- Not downloaded: an outlined icon button with the `download` glyph, which a screen reader hears as "Download". A tap starts the download.
- Waiting: the `schedule` glyph and "Waiting to download". A download that the user asked for has no button. A download that the app queued by itself has the outlined icon button with the `download` glyph, which a screen reader hears as "Download now". A tap makes it the user's download, as the background-sync spec's "A download of the app's that the user touches becomes the user's" says.
- Waiting for space: a download that the app queued by itself and that waits while the app's own downloads wait for space, as the downloads spec says: the `pause_circle` glyph and "Waiting for space", and the download button, heard as "Download now", which does the same.
- Downloading: "Downloading, 42%" and a 40dp progress ring with the `pause` glyph, which a screen reader hears as "Pause download". A tap pauses it. While the size is unknown, the words are "Downloading" and the ring turns without a percentage.
- Paused: "Paused, 42%" and the download button, heard as "Go on downloading". A tap goes on.
- Failed: the `error` glyph in the error color, "Download failed" or "Not enough space on this phone", and the download button, heard as "Try downloading again". A tap tries again.
- Downloaded: the 32dp round `check` mark, which is not a button and which a screen reader hears as "Downloaded".

Tapping the row anywhere else SHALL still open the video. The row's text SHALL read as one node, and the status control SHALL be a focus target of its own. When the download states can't be read, the rows SHALL show no status control, and the inbox SHALL work as before. While the phone is offline, some rows show other words and no control, as "An offline row says that it can't stream" says.

#### Scenario: Downloading from the inbox
- **WHEN** the user taps a row's download button
- **THEN** the video doesn't open, and the row says "Waiting to download" or "Downloading", then shows the check mark once the download is done

#### Scenario: Pausing from the inbox
- **WHEN** the user taps the progress ring of a row that downloads
- **THEN** the row says "Paused" with its percentage and shows the download button again

#### Scenario: A screen reader
- **WHEN** a screen reader moves through a downloaded row
- **THEN** it reads the row's title, length and time ago as one item, then "Downloaded" as the next

#### Scenario: A large font
- **WHEN** the font size is at its largest
- **THEN** the status words wrap, and the button stays at the end of the meta line, at least 48dp square to touch

#### Scenario: Waiting for space
- **WHEN** the app's own downloads wait for space
- **THEN** each of the app's waiting downloads shows the `pause_circle` glyph and "Waiting for space" at the end of its meta line, with the download button, and a waiting download that the user asked for still says "Waiting to download", with no button

#### Scenario: A video the night missed
- **WHEN** a download that the app queued by itself still waits in the morning, and the user taps its row's download button
- **THEN** the video doesn't open, the button goes, and the video downloads on any connection, after any download that the user asked for earlier, and the row then shows the check mark

#### Scenario: A screen reader on a missed video
- **WHEN** a screen reader moves through the row of a download that the app queued by itself and that waits
- **THEN** it reads the row's title, length, time ago and "Waiting to download" as one item, then "Download now" as the next, a button

#### Scenario: The user's own waiting download
- **WHEN** a download that the user asked for waits for its turn
- **THEN** its row says "Waiting to download" with no button

### Requirement: The inbox says when the app's own downloads wait for space
While the app's own downloads wait for space, as the downloads spec's "The app says when its own downloads wait for space" says, the inbox SHALL show a banner above its cards, or above "You're all caught up", with the `pause_circle` glyph in the neutral color and, with the count of the app's own downloads that wait:
- "Downloads paused at your 10 GB limit. 3 new videos are waiting for space." when the space that downloads take is at or above the storage limit;
- "Downloads paused near your 10 GB limit. 3 new videos are waiting for space." when it is below the limit;
- "Downloads paused because Dewfall can't check its storage right now. 3 new videos are waiting." while the space or the limit can't be read.

With one video, the sentence SHALL be "1 new video is waiting for space." or "1 new video is waiting.". The first two SHALL offer "Raise limit", a text button that opens the Settings screen, and "Manage downloads", a tonal button that opens the Downloads screen. The third SHALL offer only "Manage downloads". The banner SHALL have no close button, and SHALL go by itself when the wait ends. The inbox SHALL show one banner at a time: while the offline banner or the banner of a check that stopped early shows, the storage banner SHALL wait, and it SHALL show once that banner goes. A screen reader SHALL read the banner when it appears, and each button SHALL be a control of its own. The banner SHALL NOT show in the "No channels yet" state or when the inbox can't be read. When the app can't read whether its downloads wait for space, the inbox SHALL show no storage banner and work as before.

#### Scenario: Paused at the limit
- **WHEN** the limit is 10 GB, downloads take 10.2 GB, and 3 of the app's own downloads wait for space
- **THEN** the inbox shows, above its cards, the `pause_circle` glyph, "Downloads paused at your 10 GB limit. 3 new videos are waiting for space.", "Raise limit" and "Manage downloads"

#### Scenario: Paused below the limit
- **WHEN** the limit is 10 GB, downloads take 9.5 GB, and one of the app's own downloads waits for space because it needs 800 MB more
- **THEN** the banner says "Downloads paused near your 10 GB limit. 1 new video is waiting for space."

#### Scenario: The storage can't be checked
- **WHEN** the app's own downloads wait for space and the phone can't read the space that downloads take
- **THEN** the banner says "Downloads paused because Dewfall can't check its storage right now. 3 new videos are waiting." with only "Manage downloads"

#### Scenario: Raise limit
- **WHEN** the banner shows and the user taps "Raise limit"
- **THEN** the Settings screen shows, with "Settings" selected in the navigation bar

#### Scenario: Manage downloads
- **WHEN** the banner shows and the user taps "Manage downloads"
- **THEN** the Downloads screen shows, with "Downloads" selected in the navigation bar

#### Scenario: The wait ends
- **WHEN** the banner shows after the app's downloads met a 10 GB limit, the user chooses 20 GB in Settings, then goes back to the inbox
- **THEN** the banner is gone

#### Scenario: A check's banner first
- **WHEN** the storage banner shows and the user's check can't reach YouTube
- **THEN** the inbox shows the check's banner instead, and the storage banner again once the next check starts
