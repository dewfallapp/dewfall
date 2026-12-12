# Spec Delta

## MODIFIED Requirements

### Requirement: The inbox keeps videos private
The inbox SHALL never log a video's ID or title, or a channel's ID or name, and SHALL send nothing to any server, apart from the requests for the images it shows, as the list-images spec says, the requests of a check for new videos that the user started or that the app runs by itself, as the background-sync spec says, and the requests of a download that the user started. A check's requests SHALL go only to YouTube, through the YouTube layer, and to YouTube's image hosts for the subscribed channels' pictures, as the subscriptions spec's "A check keeps each subscribed channel's picture" says. A download's requests SHALL go only to YouTube, through the YouTube layer, and to i.ytimg.com, YouTube's image host for thumbnails, for the download's one thumbnail request, as the downloads spec's "Downloads stay private" says, which also allows the requests that save a finished download's subtitles. Showing the inbox SHALL send no request to YouTube, apart from the requests for its images, as the list-images spec says, and from going on with a download the user started that Android couldn't schedule while the app didn't show, as the downloads spec says, and from the app's own check when it is due.

#### Scenario: Opening the inbox offline
- **WHEN** the phone has no connection and the user opens the app
- **THEN** the inbox shows the new videos as the phone keeps them, and no request leaves the phone

#### Scenario: Checking for new videos
- **WHEN** the user taps "Check for new videos"
- **THEN** the check's requests go to YouTube, for the subscribed channels' uploads, and, for the channel pictures that the subscriptions spec's "A check keeps each subscribed channel's picture" asks for, to yt3.ggpht.com or yt3.googleusercontent.com, YouTube's image hosts for channel pictures, no request leaves the phone for anywhere but YouTube, and the app's log holds no channel or video ID, name or title

#### Scenario: Downloading a video
- **WHEN** the user taps a row's download button
- **THEN** the only requests that leave the phone go to YouTube, for that video's stream links and files, and, once it finishes, for its page and subtitle track, to save its subtitles, and to i.ytimg.com, for its thumbnail, and the app's log holds no video ID or title
