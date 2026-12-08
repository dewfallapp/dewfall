## ADDED Requirements

### Requirement: The inbox says when the app's own downloads wait for space
While the app's own downloads wait for space, as the downloads spec's "The app says when its own downloads wait for space" says, the inbox SHALL show a banner above its cards, or above "You're all caught up", with the `pause_circle` glyph in the neutral color and, with the count of the app's own downloads that wait:
- "Downloads paused at your 10 GB limit. 3 new videos are waiting for space." when the space that downloads take is at or above the storage limit;
- "Downloads paused near your 10 GB limit. 3 new videos are waiting for space." when it is below the limit;
- "Downloads paused because Dewfall can't check its storage right now. 3 new videos are waiting." while the space or the limit can't be read.

With one video, the sentence SHALL be "1 new video is waiting for space." or "1 new video is waiting.". The first two SHALL offer "Raise limit", a text button that opens the Settings screen, and "Manage downloads", a tonal button that opens the Downloads screen. The third SHALL offer only "Manage downloads". The banner SHALL have no close button, and SHALL go by itself when the wait ends. The inbox SHALL show one banner at a time: while the banner of a check that stopped early shows, the storage banner SHALL wait, and it SHALL show once that banner goes. A screen reader SHALL read the banner when it appears, and each button SHALL be a control of its own. The banner SHALL NOT show in the "No channels yet" state or when the inbox can't be read. When the app can't read whether its downloads wait for space, the inbox SHALL show no storage banner and work as before.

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
- **WHEN** the banner shows, the user chooses 20 GB in Settings, then goes back to the inbox
- **THEN** the banner is gone

#### Scenario: A check's banner first
- **WHEN** the storage banner shows and the user's check can't reach YouTube
- **THEN** the inbox shows the check's banner instead, and the storage banner again once the next check starts

## MODIFIED Requirements

### Requirement: Each inbox video shows its download
Each video row in the inbox SHALL end its meta line with the design system's download status, which follows the video's download as the downloads spec describes:

- Not downloaded: an outlined icon button with the `download` glyph, which a screen reader hears as "Download". A tap starts the download.
- Waiting: the `schedule` glyph and "Waiting to download", and no button.
- Waiting for space: a download that the app queued by itself and that waits while the app's own downloads wait for space, as the downloads spec says: the `pause_circle` glyph and "Waiting for space", and no button.
- Downloading: "Downloading, 42%" and a 40dp progress ring with the `pause` glyph, which a screen reader hears as "Pause download". A tap pauses it. While the size is unknown, the words are "Downloading" and the ring turns without a percentage.
- Paused: "Paused, 42%" and the download button, heard as "Go on downloading". A tap goes on.
- Failed: the `error` glyph in the error color, "Download failed" or "Not enough space on this phone", and the download button, heard as "Try downloading again". A tap tries again.
- Downloaded: the 32dp round `check` mark, which is not a button and which a screen reader hears as "Downloaded".

Tapping the row anywhere else SHALL still open the video. The row's text SHALL read as one node, and the status control SHALL be a focus target of its own. When the download states can't be read, the rows SHALL show no status control, and the inbox SHALL work as before.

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
- **THEN** each of the app's waiting downloads shows the `pause_circle` glyph and "Waiting for space" at the end of its meta line, with no button, and a waiting download that the user asked for still says "Waiting to download"

### Requirement: A check leaves no trace after the app's process ends
A check SHALL keep its state only while the app's process lives, apart from where the app's own check stopped, which the background-sync spec keeps on the phone. After the system ends the process, the inbox SHALL show no check's banner, and no running check unless the app's own check runs again, as the background-sync spec says, and SHALL keep no copy of the check's state in what Android saves for the screen.

#### Scenario: Process death during a check
- **WHEN** a check that the user started runs, and the system ends the app's process in the background
- **THEN** the user comes back to an inbox that reads "Inbox", with no check's banner, and the videos the check saved before the process ended

#### Scenario: Process death during the app's own check
- **WHEN** the app's own check runs, and the system ends the app's process
- **THEN** the inbox shows no check's banner, and reads "Checking for new videos" only while the app's own check goes on where it stopped

### Requirement: The inbox says when a check can't reach YouTube
When the last check stopped because YouTube couldn't be reached, and the user asked for that check, the inbox SHALL show a banner above its cards with the wifi_off glyph and "Couldn't check for new videos. YouTube can't be reached. Check your connection." When it stopped because YouTube isn't loading, and the user asked for it, the banner SHALL show the error glyph and "Couldn't check for new videos because YouTube isn't loading." Both SHALL offer "Try again", which starts a check. The banner SHALL go when the next check starts. A check that only the app asked for SHALL show no check's banner.

#### Scenario: No connection
- **WHEN** the phone has no connection and the user taps "Check for new videos"
- **THEN** the inbox still shows the videos it had, with the banner "Couldn't check for new videos. YouTube can't be reached. Check your connection." and "Try again"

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

### Requirement: The inbox says nothing about a channel that fails on its own
When a check skips a channel that YouTube closed or can't show, as the subscriptions spec says, and the check goes on, the inbox SHALL show no check's banner or message about it. When a check ends with no new video, the inbox SHALL say nothing more than it did before the check.

#### Scenario: One closed channel
- **WHEN** the user subscribes to 3 channels, YouTube closed one of them, and the user taps "Check for new videos"
- **THEN** the check ends with no check's banner, and the other two channels' new videos show

#### Scenario: Nothing new
- **WHEN** a check finds no new video
- **THEN** the line reads "Inbox" again and the inbox shows what it showed before
