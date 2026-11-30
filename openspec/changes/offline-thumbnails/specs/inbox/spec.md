# Spec Delta

## MODIFIED Requirements

### Requirement: The inbox keeps videos private
The inbox SHALL never log a video's ID or title, or a channel's ID or name, and SHALL send nothing to any server, apart from the requests of a check for new videos that the user started, and of a download that the user started, which go only to YouTube, through the YouTube layer, apart from the download's one thumbnail request to YouTube's image host, as the downloads spec's "Downloads stay private" says. Showing the inbox SHALL send no request to YouTube, apart from going on with a download the user started that Android couldn't schedule while the app didn't show, as the downloads spec says.

#### Scenario: Opening the inbox offline
- **WHEN** the phone has no connection and the user opens the app
- **THEN** the inbox shows the new videos as the phone keeps them, and no request leaves the phone

#### Scenario: Checking for new videos
- **WHEN** the user taps "Check for new videos"
- **THEN** the check's requests go to YouTube, for the subscribed channels' uploads, no request leaves the phone for anywhere but YouTube, and the app's log holds no channel or video ID, name or title

#### Scenario: Downloading a video
- **WHEN** the user taps a row's download button
- **THEN** the only requests that leave the phone go to YouTube, for that video's stream links and files, and to YouTube's image host, for its thumbnail, and the app's log holds no video ID or title
