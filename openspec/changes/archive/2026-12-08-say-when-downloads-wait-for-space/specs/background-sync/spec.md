## MODIFIED Requirements

### Requirement: A download of the app's that the user touches becomes the user's
A download that the app queued SHALL say "Waiting to download" while it waits, as any waiting download does, or "Waiting for space" while the app's own downloads wait for space, as the downloads spec says, and the user SHALL be able to pause or cancel it on the Downloads screen. When the user goes on with a paused one, or tries a failed one again, it SHALL become the user's download, which starts right away on any connection, as the downloads spec says.

#### Scenario: Going on with a paused one
- **WHEN** the user paused one of the app's downloads at 20 percent, and later taps its download button on mobile data
- **THEN** it goes on from about 20 percent at once, on mobile data

#### Scenario: A failed one
- **WHEN** one of the app's downloads failed, and the user taps "Try downloading again"
- **THEN** it downloads at once on any connection

### Requirement: The app's downloads work quietly
The app's downloads SHALL show no notification while they run, and make no sound. The one notification they may cause is the silent one that says they wait for space, as the downloads spec's "A notification says when the app's own downloads wait for space" says. They SHALL send only the requests that a download the user asks for sends. The app's log lines for them SHALL be constant text with counts, and SHALL hold no video ID, title, channel or link.

#### Scenario: No notification
- **WHEN** the app downloads its videos at night with Dewfall's notifications allowed
- **THEN** no notification shows for them, unless they wait for space

#### Scenario: What the log keeps
- **WHEN** the app queues and downloads its videos
- **THEN** the log says how many it queued and that its downloads started and ended, and names no video or channel
