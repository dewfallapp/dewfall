# Spec Delta

## MODIFIED Requirements

### Requirement: Opening a video starts playing it
Opening a video SHALL start playing it, without a tap, from the moment it was opened at, as "Opening a video at a moment" says, or else from the position saved for it, or from the start when none is saved, or a live stream from its live edge, unless the mini player already plays that video, which goes on as it is, or jumps to the moment it was opened at. A video screen that comes back after Android stopped its player in the background SHALL wait for the user to press play, at the position where it paused. One that comes back after the system ended the app's process SHALL wait for play at the position saved for the video, or, when none is saved, at the position the screen saved when the user last left the app.

#### Scenario: Opening a video
- **WHEN** the user opens a video from search that has no saved position
- **THEN** the video starts playing from the start

#### Scenario: Opening a half-watched video
- **WHEN** the user opens a video whose saved position is 12 minutes 30 seconds
- **THEN** the video starts playing from 12 minutes 30 seconds

#### Scenario: Opening a half-watched video after the app restarts
- **WHEN** the user leaves a video at 20 minutes, closes the mini player, removes Dewfall from the recent apps, and opens the same video again
- **THEN** the video starts playing from 20 minutes

#### Scenario: Playback after process death
- **WHEN** the system ended the app's process while it showed a video, and the user returns to it
- **THEN** the video waits at the position saved for it, for the user to press play, and no stream links are fetched for it until then

#### Scenario: Listening on in the background before process death
- **WHEN** the user left the app at 10 minutes, listened on in the background to 40 minutes and paused there, and the system ended the app's process before the user returned
- **THEN** the video screen waits at 40 minutes, and plays on from 40 minutes when the user presses play

#### Scenario: Paused in the background after resuming, back much later
- **WHEN** the user opened a video that resumed at 12 minutes 30 seconds, it played on to 40 minutes and was paused in the background, and Android stopped the player before the user came back
- **THEN** the video screen waits at 40 minutes, and plays on from 40 minutes when the user presses play

#### Scenario: The saved position can't be read
- **WHEN** the user opens a video and the app can't read the video's saved position
- **THEN** the video starts playing from the start

#### Scenario: The saved position can't be read after process death
- **WHEN** the system ended the app's process while it showed a video at 10 minutes, and when the user returns the app can't read the video's saved position
- **THEN** the video screen waits at 10 minutes, and plays from 10 minutes when the user presses play

#### Scenario: Back after process death, after opening a moment
- **WHEN** the user opened a video at the moment 18:24, paused it at 19:00 and left the app, and the system ended the app's process before the user returned
- **THEN** the video screen waits at 19:00 for the user to press play, and doesn't go back to 18:24

### Requirement: Opening the video that already plays goes on with it
Opening, from the inbox, search results, a channel page or the Downloads screen, the video that the mini player plays SHALL open its video screen and go on with that playback, as tapping the mini player does. Opening it at a moment of Search subtitles SHALL go on with that playback too, which jumps to the moment and plays, even when it was paused, with no new request for its stream links, unless that playback failed, which then starts again at the moment. Opening another video SHALL replace it, and start the new one from its moment, or else from its saved position, or from the start when none is saved.

#### Scenario: The same video from search
- **WHEN** a video plays in the mini player and the user opens the same video from search results
- **THEN** the video screen shows it playing on from where it was

#### Scenario: Another video from search
- **WHEN** a video plays in the mini player and the user opens another video from search results, which has no saved position
- **THEN** the first video stops, and the new one starts playing from the start

#### Scenario: The same video from its channel page
- **WHEN** the user opened a video's channel page from the video screen, and taps that video in the channel's uploads
- **THEN** the video screen shows it playing on from where it was

#### Scenario: The same video from the inbox
- **WHEN** a video from the inbox plays in the mini player and the user taps it in the inbox again
- **THEN** the video screen shows it playing on from where it was

#### Scenario: The same video from the Downloads screen
- **WHEN** a video plays in the mini player and the user taps its row on the Downloads screen
- **THEN** the video screen shows it playing on from where it was

#### Scenario: The same video at a moment, playing
- **WHEN** a streamed video plays in the mini player at 5:00 and the user taps its moment at 18:24 in Search subtitles
- **THEN** the video screen shows it playing on from 18:24, and the app asks YouTube for no new stream links

#### Scenario: The same video at a moment, paused
- **WHEN** the mini player's video is paused at 5:00 and the user taps its moment at 18:24 in Search subtitles
- **THEN** the video screen shows it playing from 18:24

#### Scenario: The same video at a moment, after a failure
- **WHEN** the mini player's video failed to play, and the user taps its moment at 18:24 in Search subtitles
- **THEN** the video screen starts it again from 18:24, choosing between its files and the stream as any start does

#### Scenario: Another video at a moment
- **WHEN** a video plays in the mini player at 8:00 and the user taps a moment at 12:30 of another video in Search subtitles
- **THEN** the first video's saved position is 8:00, and the other one starts playing from 12:30

### Requirement: A live stream plays live
A live stream SHALL play from its live edge, even when it was opened at a moment. Its controls SHALL show "Live" in place of the seek bar and the times, and the play and pause button SHALL still work.

#### Scenario: Opening a live stream
- **WHEN** the user opens a live stream that is on air
- **THEN** it plays from the live edge, and the controls say "Live"

#### Scenario: A live stream opened at a moment
- **WHEN** the user taps a moment at 18:24 of a video that is live on air when it opens
- **THEN** it plays from the live edge, and the controls say "Live"

### Requirement: Video details stay private
The app SHALL never log the video's ID, title, channel name or description, or the moment it was opened at. It SHALL send them nowhere but YouTube, except the title and channel name, which it SHALL give only to Android's media session, for the media notification, while the video's playback lasts, and the ID, which an export the user starts SHALL write to the file the user picks, as the data-export spec says. The only copies kept outside the screen SHALL be the video's ID, its paused position and, when it was opened at a moment, that moment's time, also user data, in the state Android saves for a process that it ends in the background; the video's watch state, whether the video is kept and when it was kept, the details of videos saved with a channel's uploads, the video's saved subtitles, with its title, channel ID and name, length and thumbnail links, as the transcript-search spec says, and, for a video the user downloads, its summary (ID, title, channel ID and name, length, publish time, kind and thumbnail links) and its download's record (state, chosen formats, sizes and progress), in the app's own database on the phone, which no backup or phone transfer copies; the downloaded video's files, in the app's own storage, which no backup or phone transfer copies either; in memory while its playback lasts, the playing video's ID, title, channel name and stream links, or the paths of its downloaded files, in the playback service, which it SHALL drop when that playback is replaced or stops, once that playback's last save of its position has run; and, in memory, the last video page that the app fetched from YouTube for a video's details or stream links, with the video's ID and the country it was asked for, which it SHALL never read more than a minute after it fetched it, asleep or not, and SHALL drop once both the details and the stream links were read from it, when it keeps another page, or a minute after it fetched it, counting the time the phone is awake. Besides these copies, an export the user starts SHALL write the video's ID, with its watch state, its Keep mark and whether it had a download, to the file the user picks, and nothing else of the video. The media session SHALL identify the video only by a random playback ID, and SHALL hold no video ID.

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

#### Scenario: A video opened at a moment
- **WHEN** the user opens a video at a moment, and the system ends the app's process in the background
- **THEN** the state Android saves holds the moment's time beside the video's ID and position, and the app's log lines hold none of them

## ADDED Requirements

### Requirement: Opening a video at a moment
Opening a video at a moment of Search subtitles SHALL start it exactly at the moment's time, not before, whatever position is saved for it, and SHALL choose between its downloaded files and the stream as any start does. The moment SHALL apply only when the video screen first opens: a rotation, a theme change or a return after process death SHALL NOT go back to it.

#### Scenario: A half-watched video at an earlier moment
- **WHEN** a video's saved position is 40:00 and the user opens it at the moment 18:24
- **THEN** it starts playing from 18:24

#### Scenario: A moment at the very start
- **WHEN** a video's saved position is 40:00 and the user opens it at the moment 0:00
- **THEN** it starts playing from the start

#### Scenario: A rotation after the moment
- **WHEN** the user opened a video at 18:24, it played on to 20:00, and the phone turns
- **THEN** the video plays on from 20:00

#### Scenario: Trying again after a failure
- **WHEN** the user opened a video at 18:24, it failed to start, and the user taps "Try again"
- **THEN** it starts from 18:24

### Requirement: A playback opened at a moment saves and marks as any other
A playback opened at a moment SHALL save its position and mark the video watched as any playback does, as "Playback saves where the video was left" and "A video counts as watched near its end" say. Opening a video at a moment SHALL NOT itself change its saved position, mark it watched or unmark it.

#### Scenario: A watched video opened at a moment
- **WHEN** a video marked watched on Monday, with a saved position of 40:00, is opened on Wednesday at 18:24 and paused at 19:00
- **THEN** it stays marked watched since Monday, and its saved position is 19:00

#### Scenario: A moment past 90 percent
- **WHEN** a 60-minute video marked watched on Monday, with a saved position of 10:00, is opened on Wednesday at a moment at 55:00 and paused at 56:00
- **THEN** it stays marked watched since Monday, and its saved position is 56:00

#### Scenario: Played on to the end
- **WHEN** a video is opened at a moment and plays on to its end
- **THEN** it is marked watched, keeping the first time it was marked, and opens from the start next time
