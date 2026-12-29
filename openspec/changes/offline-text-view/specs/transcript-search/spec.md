# Spec Delta

## ADDED Requirements

### Requirement: Offline, a moment opens the saved subtitles around it
When the user taps a moment, the phone has no confirmed internet access, and the video can't play from its downloaded files, Search subtitles SHALL open the saved subtitles screen for that moment, with Search subtitles underneath, instead of the video screen. The phone has confirmed internet access while Android reports that its current network reached the internet. The app SHALL ask Android at the tap and SHALL send no request to find out. Downloaded files count as the player spec's "A downloaded video plays from the phone" counts them; files that can't be checked SHALL count as not there. Whether the mini player holds the video SHALL NOT matter, and its playback SHALL go on as it was. Tapping twice while a screen opens SHALL open one screen, for the first tap's moment.

#### Scenario: Offline, not downloaded
- **WHEN** the phone has no network, and the user taps the line at 12:30 of a video that isn't downloaded
- **THEN** the saved subtitles around 12:30 show, no video screen opens, and no request leaves the phone

#### Scenario: Offline, downloaded
- **WHEN** the phone has no network, and the user taps a moment of a video whose download is done and whose files match it
- **THEN** the video screen opens and plays from its files from the moment

#### Scenario: Offline, with files that are gone
- **WHEN** the phone has no network, and the user taps a moment of a video whose download is done but one of whose files is missing
- **THEN** the saved subtitles around the moment show

#### Scenario: Wi-Fi without internet
- **WHEN** the phone is on a Wi-Fi network that Android says has no internet access, and the user taps a moment of a video that isn't downloaded
- **THEN** the saved subtitles around the moment show, with "Play from" and the moment's time

#### Scenario: The same video in the mini player
- **WHEN** the mini player holds a streamed video, the phone loses its network, and the user taps a moment of that video
- **THEN** the saved subtitles around the moment show, and the mini player's playback isn't moved or stopped

#### Scenario: Two taps offline
- **WHEN** the phone has no network, and the user taps a moment and then another before a screen opens
- **THEN** one saved subtitles screen opens, for the first tap's moment

### Requirement: A moment that YouTube can't play says why
When Android reports internet access and YouTube still can't be reached, a tapped moment of a video that can't play from its files SHALL open the video screen as for any other video that streams, which says once that YouTube can't be reached, with "Try again". "Try again" SHALL start from the moment.

#### Scenario: YouTube can't be reached
- **WHEN** Android reports internet access, YouTube can't be reached, and the user taps the line at 12:30 of a video that isn't downloaded
- **THEN** the video screen opens and says once that YouTube can't be reached, with "Try again"

#### Scenario: Trying again
- **WHEN** that screen shows, YouTube can be reached again, and the user taps "Try again"
- **THEN** the details load, and the video streams from 12:30

### Requirement: The saved subtitles screen shows the lines around the match
The screen SHALL show a back arrow heard as "Back", the title "Saved subtitles", the video's title, its channel, a "Watched" badge with when the video was marked watched, counted as Search subtitles' cards count it, such as "Orbit Hour, watched 4 days ago", and then the matching line with up to 3 saved lines before it and up to 3 after it, in the order of their start. Lines that start together SHALL keep the order they were saved in. Each line SHALL show its start time, written as in Search subtitles, and its whole text, a line that holds only a sound label included. The matching line SHALL stand out by its background, and the words that matched SHALL be highlighted as in Search subtitles. Saved details that are missing SHALL be left out, and a missing title SHALL show "Untitled video". A video no longer marked watched SHALL show no badge and no watched time. The lines SHALL NOT respond to taps.

#### Scenario: In the middle of a video
- **WHEN** a search for "light" opened the line at 12:30, and the video has many saved lines before and after it
- **THEN** the screen shows the 3 lines before it, the line at 12:30 with "light" highlighted, and the 3 lines after it

#### Scenario: Near the start
- **WHEN** the matching line is the video's second saved line
- **THEN** the screen shows the one line before it, the line, and the 3 after it, and nothing in the place of the missing lines

#### Scenario: The last line
- **WHEN** the matching line is the video's last saved line
- **THEN** the screen shows the 3 lines before it and the line

#### Scenario: Two lines that start together
- **WHEN** two saved lines start at 12:30 and the user opened the second
- **THEN** the first shows just before it, and the second stands out

#### Scenario: A sound label
- **WHEN** the line before the match reads "[Music]"
- **THEN** the screen shows it as one of the lines

### Requirement: The saved subtitles screen says why it shows and offers to play
While the phone has no network, the screen SHALL show "Offline" under its title, and a card with the wifi_off glyph and "You're offline and this video isn't on your phone, so here is what was said around 12:30.", with the moment's time. While the phone has a network, whether or not Android has confirmed its internet access, the card SHALL say "This video isn't on your phone, so here is what was said around 12:30.", with a "Play from 12:30" button, and "Offline" and the glyph SHALL NOT show. The screen SHALL follow the network while it shows, and SHALL never open the video by itself. The button SHALL open the video screen at the moment, as "Tapping a moment opens the video at its time" says, with the saved subtitles underneath. Tapping it twice SHALL open one screen.

#### Scenario: No network
- **WHEN** the saved subtitles around 12:30 show and the phone has no network
- **THEN** the screen says "Offline", the card says "You're offline and this video isn't on your phone, so here is what was said around 12:30.", and there is no "Play from 12:30"

#### Scenario: The network comes back
- **WHEN** that screen shows and the phone joins a network
- **THEN** the lines stay, "Offline" goes, the card says "This video isn't on your phone, so here is what was said around 12:30." and offers "Play from 12:30", and no video opens

#### Scenario: Playing from the moment
- **WHEN** the phone is online again and the user taps "Play from 12:30"
- **THEN** the video screen opens and the video streams from 12:30, and going back shows the saved subtitles

#### Scenario: The network goes away again
- **WHEN** the card offers "Play from 12:30" and the phone loses its network
- **THEN** the button goes, and the card says "You're offline" again

#### Scenario: A network that Android can't confirm
- **WHEN** the phone is on a network whose internet access Android couldn't confirm, though YouTube can be reached, and the user taps a moment and then "Play from 12:30"
- **THEN** the video streams from 12:30

### Requirement: Saved subtitles that are gone say so
When the matching line is no longer saved, whether it was deleted or replaced, before the screen opens or while it shows, the lines, the video's details and the card SHALL go at once, and the screen SHALL say "These subtitles are no longer on your phone" and "“Keep subtitles for” in Settings decides how long Dewfall keeps them." When the phone's database can't be read, it SHALL show the error glyph, "These subtitles can't be shown" and "Dewfall couldn't read what it keeps on this phone. Restarting the app may help.", and SHALL NOT crash. When the screen shows again after a read that failed, it SHALL read again. In both cases "Play from 12:30" SHALL still show while the phone has a network.

#### Scenario: Deleted while the screen shows
- **WHEN** the saved subtitles around 12:30 show and "Keep subtitles for" deletes that video's subtitles
- **THEN** the lines go, and the screen says "These subtitles are no longer on your phone"

#### Scenario: Replaced lines
- **WHEN** the video's saved lines were deleted and saved again, and the user comes back to a screen opened before that
- **THEN** the screen says "These subtitles are no longer on your phone" and never shows another line as the match

#### Scenario: The download goes
- **WHEN** the saved subtitles show and the video's unfinished download is removed
- **THEN** the lines stay, because deleting a download keeps its subtitles

#### Scenario: A database that can't be read
- **WHEN** the read of the lines fails
- **THEN** the screen says "These subtitles can't be shown", and the app stays open

### Requirement: The saved subtitles screen goes back to the results and keeps its state
The back arrow and the back gesture SHALL return to Search subtitles with the same query and results. Tapping the back arrow twice SHALL go no further. A configuration change SHALL keep the lines and the scroll position. After the system ends the app's process in the background, the screen SHALL come back with the same moment, reading its lines from the phone again, with the words that matched highlighted, and SHALL show what the network is then. It SHALL stay on this screen even when the phone is online by then.

#### Scenario: Going back
- **WHEN** the user opened the saved subtitles from the results for "light" and goes back
- **THEN** Search subtitles shows "light" and the same results

#### Scenario: Coming back after process death
- **WHEN** the system ended the app's process while the saved subtitles around 12:30 showed, and the user returns with the phone online
- **THEN** the same lines show, with the same words highlighted, and the card offers "Play from 12:30"

### Requirement: The saved subtitles screen reads at any size and in any language
On a phone the screen SHALL stay in portrait. In a wider window it SHALL keep its content in one centered column of readable width. It SHALL draw edge to edge, with no text or control under the system bars, a display cutout or the mini player. Its text SHALL grow with the font size without being cut off, and the screen SHALL scroll. A title or line in a language written right to left SHALL read right to left and start at the right side of its own space, with its time where every line has it. A screen reader SHALL hear the video's title as a heading, and each line as one item: its time in words, then its text, with "Matching line" first for the match. It SHALL announce the card when its words change, and hear the button as "Play from 12 minutes 30 seconds".

#### Scenario: The largest font
- **WHEN** the font size is at its largest
- **THEN** the card, the title and every line show whole, and the screen scrolls to the last line

#### Scenario: An Arabic line
- **WHEN** the saved line is in Arabic and ends with a full stop
- **THEN** the line starts at the right side of its space and its full stop is at its left end

#### Scenario: A screen reader
- **WHEN** a screen reader reads the match at 12:30 and the line after it at 12:47
- **THEN** it hears "Matching line. 12 minutes 30 seconds" and the match's text, then "12 minutes 47 seconds" and that line's text, and neither is a button

### Requirement: The saved subtitles screen keeps its text on the phone
Showing the saved subtitles SHALL send no request. The app SHALL NOT log a line, the video's ID or details, the moment's time, or whether a tap found the phone offline. The only copies kept outside the screen SHALL be the video's ID, the matching line's ID, the moment's time, and the places in the line where the words matched, as numbers, in the state Android saves before ending the process. That state SHALL hold no line's text and no title or channel name, and no part of the query beyond Search subtitles' own field.

#### Scenario: What is saved
- **WHEN** the system ends the app's process while the saved subtitles show
- **THEN** the state Android saved holds, for that screen, the video's ID, the line's ID, the time and the places as numbers, and no subtitle text

#### Scenario: Logs
- **WHEN** the user opens a moment offline, and the read of its lines fails
- **THEN** no log line holds a line's text, the video's ID or details, the time or the query

## MODIFIED Requirements

### Requirement: Tapping a moment opens the video at its time
Tapping a moment SHALL open its video's video screen, unless "Offline, a moment opens the saved subtitles around it" says otherwise, with Search subtitles underneath, and start the video exactly at the line's start time, as the player spec's "Opening a video at a moment" says: from its downloaded files when its download is done and they match it, and by streaming otherwise. Going back SHALL show the same query and results. Tapping twice while the screen opens SHALL open one screen.

#### Scenario: A downloaded video
- **WHEN** results show the line at 18:24 of a video whose download is done and whose files match it, and the user taps that moment
- **THEN** the video screen opens, and the video plays from its files from 18:24

#### Scenario: A video that isn't downloaded
- **WHEN** the phone has confirmed internet access, results show the line at 12:30 of a video that isn't downloaded, and the user taps that moment
- **THEN** the video screen opens, and the video streams from 12:30

#### Scenario: Going back
- **WHEN** the user opened a moment from results for "light" and goes back
- **THEN** Search subtitles shows "light" and the same results

#### Scenario: Two taps
- **WHEN** the phone has confirmed internet access, and the user taps a moment twice quickly, or taps a moment and then another
- **THEN** one video screen opens, for the first tap's moment

### Requirement: Search subtitles keeps the query on the phone
Search subtitles SHALL send no request apart from the thumbnails of its cards, as the list-images spec says, and none that holds the query or a line's text. The app SHALL NOT log the query, its words, a line's text, a moment's time, or a video's ID or details. The only copies kept outside the screen SHALL be the field's text, the ID of a video opened from it with the time of the moment it opened at, and what "The saved subtitles screen keeps its text on the phone" lists, in the state Android saves before ending the process, and the starting text it gives Search YouTube.

#### Scenario: Searching offline
- **WHEN** the phone has no connection and the user searches for "light"
- **THEN** the results show, finished downloads' cards with their saved thumbnails and the others with the plain box, and no request leaves the phone

#### Scenario: Thumbnails online
- **WHEN** the phone has a connection and the user searches for "light"
- **THEN** the only requests that leave the phone are for the thumbnails of cards whose images aren't saved or cached, and none holds "light" or a line's text

#### Scenario: Logs after a search
- **WHEN** the user searches for "starlight" and opens a result
- **THEN** no log line holds the query, a line's text, a moment's time, a video's ID or its details

#### Scenario: Opening a moment
- **WHEN** the phone has confirmed internet access, and the user opens the moment at 12:30 of a video that isn't downloaded
- **THEN** the video screen's requests are those of opening any video that streams, and none holds the query or a line's text

## REMOVED Requirements

### Requirement: A moment of a video that can't stream offline says why
**Reason**: It held only until the offline text view was added. "Offline, a moment opens the saved subtitles around it" replaces it.
**Migration**: None. When the phone has internet access but YouTube can't be reached, "A moment that YouTube can't play says why" keeps the video screen's message and its "Try again" from the moment.
