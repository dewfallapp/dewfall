# Spec Delta

## ADDED Requirements

### Requirement: Opening a video fetches its page once
When a request for a video's details and a request for its stream links follow each other, the second SHALL read the page that the first fetched, if the YouTube layer runs it within a minute of that fetch, for the same country, with no other request for details or stream links in between. A fetch that fails SHALL keep no page. A page SHALL answer at most one request for the details and one for the links, so a second request of the same kind SHALL never read the page that answered the first.

#### Scenario: Opening a video that streams
- **WHEN** the user opens a video that streams, the screen's request fetches the video's page, and the layer runs the player's request for the links within a minute of that fetch, for the same country, with no other request for details or stream links in between
- **THEN** the player's links come from that page, and the app fetches the page from YouTube once

#### Scenario: A link refused after opening
- **WHEN** the player's links came from a page that the screen's request fetched, and YouTube refuses one of them
- **THEN** the player's next request for links doesn't read that page, and the player goes on as "Expired links are fetched again" says

#### Scenario: A request after the minute
- **WHEN** the layer runs the player's request for the links a minute or more after the screen's request fetched the video's page, and no request fetched the video's page since
- **THEN** the player's request fetches the page itself

## MODIFIED Requirements

### Requirement: Video details stay private
The app SHALL never log the video's ID, title, channel name or description. It SHALL send them nowhere but YouTube, except the title and channel name, which it SHALL give only to Android's media session, for the media notification, while the video's playback lasts. The only copies kept outside the screen SHALL be the video's ID and its paused position, also user data, in the state Android saves for a process that it ends in the background; the video's watch state, whether the video is kept and when it was kept, the details of videos saved with a channel's uploads, and, for a video the user downloads, its summary (ID, title, channel ID and name, length, publish time, kind and thumbnail links) and its download's record (state, chosen formats, sizes and progress), in the app's own database on the phone, which no backup or phone transfer copies; the downloaded video's files, in the app's own storage, which no backup or phone transfer copies either; in memory while its playback lasts, the playing video's ID, title, channel name and stream links, or the paths of its downloaded files, in the playback service, which it SHALL drop when that playback is replaced or stops, once that playback's last save of its position has run; and, in memory, the last video page that the app fetched from YouTube for a video's details or stream links, with the video's ID and the country it was asked for, which it SHALL never read more than a minute after it fetched it, asleep or not, and SHALL drop once both the details and the stream links were read from it, when it keeps another page, or a minute after it fetched it, counting the time the phone is awake. The media session SHALL identify the video only by a random playback ID, and SHALL hold no video ID.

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

#### Scenario: A kept video
- **WHEN** the user keeps a video
- **THEN** the app's database holds the video's ID and the time it was kept, beside the copies this requirement already allows, and the app's log lines hold neither

#### Scenario: A page kept for the other request
- **WHEN** the user opens a video that plays from its files, so the player asks for no links, and the screen's request fetches the video's page
- **THEN** that page is never read after a minute, it leaves memory no later than a minute of awake time after its fetch, and nothing of it is written to the phone's storage or logged
