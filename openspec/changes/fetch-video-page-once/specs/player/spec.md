# Spec Delta

## ADDED Requirements

### Requirement: Opening a video fetches its page once
When a request for a video's details and a request for its stream links follow each other, the second SHALL read the page that the first fetched, if it comes within a minute of that fetch, for the same country, with no other request for details or stream links in between. So opening a video that streams fetches its page once. A page SHALL answer at most one request for the details and one for the links, so a second request of the same kind SHALL never read the page that answered the first.

#### Scenario: Opening a video that streams
- **WHEN** the user opens a video that has no finished download, the first of the screen's and the player's requests fetches the video's page, and the second comes within a minute of that fetch, for the same country, with no other request for details or stream links in between
- **THEN** the app fetches the video's page from YouTube once, and the screen's details and the player's stream links both come from it

#### Scenario: A download that fetched the page first
- **WHEN** a download's request for a video's links fetched its page, and the user opens that video less than a minute later, before the download finishes
- **THEN** the screen's details come from that page, and the player fetches the page again for its links, because the download's request already read the links from it

#### Scenario: A download between the two requests
- **WHEN** the user opens a video while a download fetches another video's page between the screen's request for the details and the player's request for the links
- **THEN** the player fetches the opened video's page again for its links

#### Scenario: Links refused right after opening
- **WHEN** a video was opened less than a minute ago, its links came from the page that the details request fetched, and YouTube refuses one of its links
- **THEN** the player fetches the video's page again for new links, as "Expired links are fetched again" says

#### Scenario: Trying again after a shared failure
- **WHEN** the details and the playback failed with the same message, the user taps "Try again", the first of the screen's and the player's requests fetches the video's page, and the second comes within a minute of that fetch, for the same country, with no other request for details or stream links in between
- **THEN** the app fetches the video's page again once, and the new details and the new links both come from it

#### Scenario: Trying again while YouTube still fails
- **WHEN** the details and the playback failed with the same message, the user taps "Try again", and the page's fetch fails again
- **THEN** the app keeps no page, so the details request and the links request each fetch the page, and each shows its failure as before

#### Scenario: Pressing play after process death
- **WHEN** the system ended the app's process while it showed a video, the user returns to it, and presses play more than a minute later
- **THEN** the player fetches the video's page again for its links

## MODIFIED Requirements

### Requirement: Video details stay private
The app SHALL never log the video's ID, title, channel name or description. It SHALL send them nowhere but YouTube, except the title and channel name, which it SHALL give only to Android's media session, for the media notification, while the video's playback lasts. The only copies kept outside the screen SHALL be the video's ID and its paused position, also user data, in the state Android saves for a process that it ends in the background; the video's watch state, the details of videos saved with a channel's uploads, and, for a video the user downloads, its summary (ID, title, channel ID and name, length, publish time, kind and thumbnail links) and its download's record (state, chosen formats, sizes and progress), in the app's own database on the phone, which no backup or phone transfer copies; the downloaded video's files, in the app's own storage, which no backup or phone transfer copies either; in memory while its playback lasts, the playing video's ID, title, channel name and stream links, or the paths of its downloaded files, in the playback service, which it SHALL drop when that playback is replaced or stops, once that playback's last save of its position has run; and, in memory for at most a minute, the last video page that the app fetched from YouTube for a video's details or stream links, with the video's ID and the country it was asked for, which it SHALL drop once both the details and the stream links were read from it, when it fetches another page for either, or a minute after it fetched it. The media session SHALL identify the video only by a random playback ID, and SHALL hold no video ID.

#### Scenario: Logs after opening a video
- **WHEN** the user opens a video, once with details showing and once with the network off
- **THEN** the app's log lines hold no ID, title, channel name or description, and the failure's line names only the call and its category

#### Scenario: After closing the video screen
- **WHEN** the user minimizes the video screen, then closes the mini player
- **THEN** Android's media session no longer holds the video's title or channel name

#### Scenario: After minimizing a video that couldn't start
- **WHEN** the user minimizes a video whose stream links failed to load
- **THEN** the playback service holds nothing about that video

#### Scenario: A saved watch state
- **WHEN** a video's position is saved or it is marked watched
- **THEN** the app's database holds the video's ID, position and times, beside the copies this requirement already allows, and the app's log lines hold none of them

#### Scenario: A downloaded video
- **WHEN** the user downloads a video
- **THEN** the app's database holds its summary and its download's record, its files sit in the app's own storage, and the app's log lines hold none of them

#### Scenario: A page kept for the other request
- **WHEN** the user opens a video that plays from its files, so the player asks for no links
- **THEN** the page that the details came from stays in memory for at most a minute, and nothing of it is written to the phone's storage or logged
