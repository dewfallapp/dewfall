## MODIFIED Requirements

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
- **WHEN** the banner shows after the app's downloads met a 10 GB limit, the user chooses 20 GB in Settings, then goes back to the inbox
- **THEN** the banner is gone

#### Scenario: A check's banner first
- **WHEN** the storage banner shows and the user's check can't reach YouTube
- **THEN** the inbox shows the check's banner instead, and the storage banner again once the next check starts
