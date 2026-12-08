## MODIFIED Requirements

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
