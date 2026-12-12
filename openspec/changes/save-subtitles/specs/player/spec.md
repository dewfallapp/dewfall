# Spec Delta

## MODIFIED Requirements

### Requirement: Video details stay private
The app SHALL never log the video's ID, title, channel name or description. It SHALL send them nowhere but YouTube, except the title and channel name, which it SHALL give only to Android's media session, for the media notification, while the video's playback lasts, and the ID, which an export the user starts SHALL write to the file the user picks, as the data-export spec says. The only copies kept outside the screen SHALL be the video's ID and its paused position, also user data, in the state Android saves for a process that it ends in the background; the video's watch state, whether the video is kept and when it was kept, the details of videos saved with a channel's uploads, the video's saved subtitles, with its title, channel ID and name, length and thumbnail links, as the transcript-search spec says, and, for a video the user downloads, its summary (ID, title, channel ID and name, length, publish time, kind and thumbnail links) and its download's record (state, chosen formats, sizes and progress), in the app's own database on the phone, which no backup or phone transfer copies; the downloaded video's files, in the app's own storage, which no backup or phone transfer copies either; in memory while its playback lasts, the playing video's ID, title, channel name and stream links, or the paths of its downloaded files, in the playback service, which it SHALL drop when that playback is replaced or stops, once that playback's last save of its position has run; and, in memory, the last video page that the app fetched from YouTube for a video's details or stream links, with the video's ID and the country it was asked for, which it SHALL never read more than a minute after it fetched it, asleep or not, and SHALL drop once both the details and the stream links were read from it, when it keeps another page, or a minute after it fetched it, counting the time the phone is awake. Besides these copies, an export the user starts SHALL write the video's ID, with its watch state, its Keep mark and whether it had a download, to the file the user picks, and nothing else of the video. The media session SHALL identify the video only by a random playback ID, and SHALL hold no video ID.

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

#### Scenario: An export
- **WHEN** the user watched a video and exports their data
- **THEN** the file holds the video's ID and its watch state, and none of its title, channel name, description, links or files

### Requirement: Playback stays private
The player SHALL fetch video only through the YouTube layer, which SHALL send its requests only over HTTPS to googlevideo.com and its subdomains, and SHALL never follow a redirect to another host. A video that plays from its downloaded files SHALL send no request at all for its playback, and the player SHALL read only files in the app's download storage. Saving a video's subtitles when it is marked watched, as the transcript-search spec's "Dewfall saves a video's subtitles when it is marked watched" says, SHALL NOT count as a request of its playback: it goes to YouTube through the YouTube layer, and only while the video's subtitles aren't saved. The app SHALL never log a stream link, a video's ID, its title or a downloaded file's path or name, and Media3 SHALL write nothing to the log. Android's media session SHALL hold no video ID, link or file path, and no text but the title, the channel name and a constant error. ExoPlayer SHALL report no playback session to Android's media metrics.

#### Scenario: Logs while playing
- **WHEN** the user plays a video that doesn't play from its files, once to the end and once with the network turned off while it plays
- **THEN** the app's log lines hold no link, ID or title, and the failure's line names only its category and Media3's error code

#### Scenario: Logs while playing a downloaded video
- **WHEN** the user plays a downloaded video from its files, to the end
- **THEN** the app's log lines hold no ID, title, file path or file name

#### Scenario: A redirect to another host
- **WHEN** a request for a stream link is redirected to a host outside googlevideo.com
- **THEN** the redirected request isn't sent, and the video area says that YouTube isn't loading right now

#### Scenario: The media session
- **WHEN** a video plays and another app reads Android's media sessions
- **THEN** the session's item has a random ID, the video's title and channel name, and no video ID, link or file path

#### Scenario: The media session after a failure
- **WHEN** a video failed to play and another app reads Android's media sessions
- **THEN** the session's error message is the same constant text for every failure

#### Scenario: Marking a downloaded video watched
- **WHEN** a video plays from its downloaded files past 90 percent, and its subtitles were saved when its download finished
- **THEN** no request leaves the phone
