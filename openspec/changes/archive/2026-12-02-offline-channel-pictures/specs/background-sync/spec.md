## MODIFIED Requirements

### Requirement: The app's check works quietly
A check that the app started SHALL show no notification and make no sound. It SHALL send requests only to YouTube, through the same path as the user's check: the YouTube layer's requests, and the requests for the subscribed channels' pictures to YouTube's image hosts that the subscriptions spec's "A check keeps each subscribed channel's picture" allows. The app's log lines for it SHALL be constant text with its outcome and counts, and SHALL hold no channel ID, name, video ID or title.

#### Scenario: What the log keeps
- **WHEN** the app's check runs and ends
- **THEN** the log says that the background check started and how it ended, with the check's counts, and names no channel or video

#### Scenario: No notification
- **WHEN** the app's check runs at night
- **THEN** no notification shows for it
