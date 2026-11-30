# Spec Delta

## ADDED Requirements

### Requirement: The video screen keeps a video or clears its mark
Once the details show, YouTube's or the ones saved with the video's download, and the video's mark has been read, the video screen SHALL show a toggle chip in the chip row under the publish line, after the download chip and before the watched chip: "Keep", unselected, with the `keep` glyph, while the video isn't kept, and "Kept", selected, with a check, while it is. A tap SHALL keep the video or clear its mark. The chip SHALL follow the mark as the database holds it.

#### Scenario: Keeping from the video screen
- **WHEN** the user taps "Keep" on a video's screen
- **THEN** the video is kept, and the chip says "Kept", selected, with a check, and playback goes on as it was

#### Scenario: Clearing from the video screen
- **WHEN** the user taps "Kept" on a kept video's screen
- **THEN** the video is no longer kept, and the chip says "Keep"

#### Scenario: Any video
- **WHEN** the video screen shows a live stream, a video waiting to start, or a video with no download
- **THEN** the Keep chip shows

#### Scenario: Fullscreen and the mini player
- **WHEN** the video shows in fullscreen or in the mini player
- **THEN** no Keep chip shows

#### Scenario: Opened again
- **WHEN** the user kept a video, left its screen, and opens it again
- **THEN** the chip says "Kept"

#### Scenario: A screen reader
- **WHEN** a screen reader reads the chip
- **THEN** it reads the chip's text and whether it is selected, and its glyph adds nothing

#### Scenario: Large font
- **WHEN** the font size is at its largest
- **THEN** the chip's text shows in full, wrapping if it needs to, and the chips wrap onto a new line

### Requirement: The Keep chip works when the mark can't be read or written
When the video's mark can't be read, no Keep chip SHALL show, and the rest of the screen, the download chip and the watched chip included, SHALL work as before. When a tap can't change the mark, the chip SHALL stay as it was, so it shows what the database holds, and the app SHALL NOT crash.

#### Scenario: The mark can't be read
- **WHEN** the video screen shows a video's details and the app can't read the video's mark
- **THEN** no Keep chip shows, and the download and watched chips show as before

#### Scenario: A write that fails
- **WHEN** the database refuses the write of a tap on "Keep"
- **THEN** the chip stays "Keep", and the app stays open

## MODIFIED Requirements

### Requirement: The video screen marks a video watched or unwatched
Once the details show, YouTube's or the ones saved with the video's download, and the video's watch state has been read, the video screen SHALL show a toggle chip under the publish line: "Mark as watched", unselected, while the video isn't watched, and "Watched", selected, with a check, while it is. It SHALL show no watched chip when the watch state can't be read. Tapping it SHALL mark the video watched or unwatched and keep its saved position. It SHALL follow the video's watch state, so it changes when playback marks the video too.

#### Scenario: Fullscreen and the mini player
- **WHEN** the video shows in fullscreen or in the mini player
- **THEN** no watched chip shows

#### Scenario: Marking by hand
- **WHEN** the user taps "Mark as watched" while a video plays at 20 minutes
- **THEN** the video is marked watched, the chip says "Watched" with a check, playback goes on, and the saved position isn't changed by the tap

#### Scenario: Unmarking by hand
- **WHEN** the user taps "Watched" on a watched video
- **THEN** the video is no longer marked watched, and the chip says "Mark as watched"

#### Scenario: Playback marks it
- **WHEN** the video screen shows a video that plays from below to past 90 percent of its length and pauses
- **THEN** the chip changes to "Watched" without the user touching it

#### Scenario: A screen reader
- **WHEN** a screen reader reads the chip
- **THEN** it reads the chip's text and whether it is selected, and its glyph adds nothing

#### Scenario: Large font
- **WHEN** the font size is at its largest
- **THEN** the chip's text shows in full, wrapping if it needs to

#### Scenario: The watch state can't be read
- **WHEN** the video screen shows a video's details and the app can't read the video's watch state
- **THEN** no watched chip shows, and the rest of the screen, the download and Keep chips included, works as before

### Requirement: Video details stay private
The app SHALL never log the video's ID, title, channel name or description. It SHALL send them nowhere but YouTube, except the title and channel name, which it SHALL give only to Android's media session, for the media notification, while the video's playback lasts. The only copies kept outside the screen SHALL be the video's ID and its paused position, also user data, in the state Android saves for a process that it ends in the background; the video's watch state, whether the video is kept and when it was kept, the details of videos saved with a channel's uploads, and, for a video the user downloads, its summary (ID, title, channel ID and name, length, publish time, kind and thumbnail links) and its download's record (state, chosen formats, sizes and progress), in the app's own database on the phone, which no backup or phone transfer copies; the downloaded video's files, in the app's own storage, which no backup or phone transfer copies either; and, in memory while its playback lasts, the playing video's ID, title, channel name and stream links, or the paths of its downloaded files, in the playback service, which it SHALL drop when that playback is replaced or stops, once that playback's last save of its position has run. The media session SHALL identify the video only by a random playback ID, and SHALL hold no video ID.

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
