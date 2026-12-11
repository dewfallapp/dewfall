## MODIFIED Requirements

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
