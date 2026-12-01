# Spec Delta

## MODIFIED Requirements

### Requirement: The inbox keeps videos private
The inbox SHALL never log a video's ID or title, or a channel's ID or name, and SHALL send nothing to any server, apart from the requests for the images it shows, as the list-images spec says, and the requests of a check for new videos that the user started or that the app runs by itself, as the background-sync spec says, and of a download that the user started, which go only to YouTube, through the YouTube layer, apart from the download's one thumbnail request to i.ytimg.com, YouTube's image host for thumbnails, as the downloads spec's "Downloads stay private" says. Showing the inbox SHALL send no request to YouTube, apart from the requests for its images, as the list-images spec says, and from going on with a download the user started that Android couldn't schedule while the app didn't show, as the downloads spec says, and from the app's own check when it is due.

#### Scenario: Opening the inbox offline
- **WHEN** the phone has no connection and the user opens the app
- **THEN** the inbox shows the new videos as the phone keeps them, and no request leaves the phone

#### Scenario: Checking for new videos
- **WHEN** the user taps "Check for new videos"
- **THEN** the check's requests go to YouTube, for the subscribed channels' uploads, no request leaves the phone for anywhere but YouTube, and the app's log holds no channel or video ID, name or title

#### Scenario: Downloading a video
- **WHEN** the user taps a row's download button
- **THEN** the only requests that leave the phone go to YouTube, for that video's stream links and files, and to i.ytimg.com, for its thumbnail, and the app's log holds no video ID or title

### Requirement: The inbox has a button that checks for new videos
While the user subscribes to at least one channel and the inbox could be read, its top bar SHALL show a button after the search button, which a screen reader SHALL hear as "Check for new videos". A tap SHALL start a check for new videos, as the subscriptions spec's "A check for new videos saves every subscribed channel's uploads" says. Besides the check that the app runs by itself, as the background-sync spec says, nothing else SHALL start one: not opening the app, and not pulling the list.

#### Scenario: Checking from the inbox
- **WHEN** the user subscribes to a channel whose uploads were never saved, and taps "Check for new videos"
- **THEN** the inbox shows that channel's new videos once the check has saved them, without the user doing anything else

#### Scenario: No channels yet
- **WHEN** the user subscribes to no channel
- **THEN** the top bar has no "Check for new videos" button

#### Scenario: An inbox that can't be read
- **WHEN** the inbox says "Your inbox can't be shown"
- **THEN** the top bar has no "Check for new videos" button, and the search button still works

#### Scenario: Opening the app sends nothing
- **WHEN** the user opens the app and doesn't tap "Check for new videos"
- **THEN** no request leaves the phone because of the opening, apart from the app's own check when it is already due, as the background-sync spec's "Opening the app doesn't start the app's own check" says, and the only other requests that may leave it are for the images that the inbox shows, as the list-images spec says, and for a download the user started that goes on, as "The inbox keeps videos private" says

### Requirement: Videos are grouped by channel
The inbox SHALL show one card for each channel that has videos in it. A card SHALL show the channel's emblem with its initial or its picture, its name, and "1 video" or the number of its videos, such as "3 videos", then its videos newest first, in the order the subscriptions spec's "Saved videos keep YouTube's order" gives. Each video row SHALL show what the channel page's rows show: a thumbnail box or its image, with the length, the title, and how long ago the video was published. A finished download's row SHALL show its saved thumbnail as its image, as the list-images spec's "A downloaded video's row shows its saved thumbnail" says.

#### Scenario: A card
- **WHEN** a channel has new videos published 2 hours and 3 days ago
- **THEN** its card says "2 videos" and lists both, the newer first, without the channel's name on the rows
