# Spec Delta

## MODIFIED Requirements

### Requirement: Each moment shows its time and its line
Under its video, each matching line SHALL show its start time, such as "03:12", or "1:02:03" from an hour on, after a play glyph in the same chip, and its whole text, with the words that matched highlighted. A screen reader SHALL hear a moment as one button: its time in words, then its text, such as "3 minutes 12 seconds. For most of history, the only reading light worth trusting came from the sky.", with the action "Play from here". The glyph SHALL add nothing to what it hears.

#### Scenario: A highlighted word
- **WHEN** a search for "light" matches "Pale plaster walls threw the light back down onto the desks." at 18:24
- **THEN** the moment shows the play glyph and "18:24", and the line, with "light" highlighted

#### Scenario: A word that matched by its start
- **WHEN** a search for "light" matches "The lighthouse threw its light far"
- **THEN** both "lighthouse" and "light" are highlighted

#### Scenario: A screen reader
- **WHEN** a screen reader reads the moment at 3:12
- **THEN** it hears "3 minutes 12 seconds", then the line, that it is a button, and the action "Play from here", and nothing for the glyph

### Requirement: Tapping a video's part of a card opens it
Tapping the video's part of a card SHALL open that video's video screen, as a row in any other list does, with Search subtitles underneath, so going back shows its query and results as they were. Tapping twice while a screen opens SHALL NOT open it twice.

#### Scenario: Opening a video
- **WHEN** results show and the user taps a card's title
- **THEN** the video's video screen opens, the video starts from its saved position, as from any other list, and going back shows the same query and results

#### Scenario: Tapping a moment
- **WHEN** results show and the user taps a moment
- **THEN** the video opens at that moment, as "Tapping a moment opens the video at its time" says, not from its saved position

### Requirement: Search subtitles keeps the query on the phone
Search subtitles SHALL send no request apart from the thumbnails of its cards, as the list-images spec says, and none that holds the query or a line's text. The app SHALL NOT log the query, its words, a line's text, a moment's time, or a video's ID or details. The only copies kept outside the screen SHALL be the field's text, and the ID of a video opened from it with the time of the moment it opened at, in the state Android saves before ending the process, and the starting text it gives Search YouTube.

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
- **WHEN** the user opens the moment at 12:30 of a video that isn't downloaded
- **THEN** the video screen's requests are those of opening any video that streams, and none holds the query or a line's text

## ADDED Requirements

### Requirement: Tapping a moment opens the video at its time
Tapping a moment SHALL open its video's video screen, with Search subtitles underneath, and start the video exactly at the line's start time, as the player spec's "Opening a video at a moment" says: from its downloaded files when its download is done and they match it, and by streaming otherwise. Going back SHALL show the same query and results. Tapping twice while the screen opens SHALL open one screen.

#### Scenario: A downloaded video
- **WHEN** results show the line at 18:24 of a video whose download is done and whose files match it, and the user taps that moment
- **THEN** the video screen opens, and the video plays from its files from 18:24

#### Scenario: A video that isn't downloaded
- **WHEN** the phone has a connection, results show the line at 12:30 of a video that isn't downloaded, and the user taps that moment
- **THEN** the video screen opens, and the video streams from 12:30

#### Scenario: Going back
- **WHEN** the user opened a moment from results for "light" and goes back
- **THEN** Search subtitles shows "light" and the same results

#### Scenario: Two taps
- **WHEN** the user taps a moment twice quickly, or taps a moment and then another
- **THEN** one video screen opens, for the first tap's moment

### Requirement: A moment of a video that can't stream offline says why
Until the offline text view is added, tapping a moment of a video that can't play from its files while the phone has no connection SHALL open the video screen as for any other video that streams, which says once that YouTube can't be reached, with "Try again". "Try again" SHALL start from the moment.

#### Scenario: Offline, not downloaded
- **WHEN** the phone has no connection, and the user taps the line at 12:30 of a video that isn't downloaded
- **THEN** the video screen opens and says once that YouTube can't be reached, with "Try again"

#### Scenario: Trying again online
- **WHEN** that screen shows, the connection comes back, and the user taps "Try again"
- **THEN** the details load, and the video streams from 12:30
