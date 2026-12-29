# Spec delta: player

## ADDED Requirements

### Requirement: The video screen marks searchable subtitles
Once the details show, YouTube's or the ones saved with the video's download, the video screen SHALL show the "CC" badge of the video rows before the publish line, or before "Live now", while the phone keeps the video's saved subtitles, whether or not the video is marked watched. The badge SHALL come and go at once when they are saved or deleted while the screen shows. When the two don't fit side by side, the line SHALL go under the badge, and with no publish line the badge SHALL stand alone in its place. The screen SHALL show no badge while the saved subtitles haven't been read or can't be read, and SHALL otherwise work as without it. The badge SHALL NOT react to a tap. The fullscreen player, the mini player and the media notification SHALL NOT show it.

#### Scenario: Subtitles saved before
- **WHEN** the user opens a video that was published 7 hours ago and whose subtitles the phone keeps
- **THEN** the screen shows the title, then "CC" and "Published 7 hours ago" on one line

#### Scenario: Saved while the screen shows
- **WHEN** a video's screen shows no "CC", the video is marked watched, and the app saves its subtitles
- **THEN** "CC" appears before the publish line, and playback goes on

#### Scenario: Deleted while the screen shows
- **WHEN** "Keep subtitles for" deletes the video's saved subtitles while its screen shows "CC"
- **THEN** the "CC" goes away

#### Scenario: A video without saved subtitles
- **WHEN** the phone keeps no subtitles of the video, though it keeps another video's
- **THEN** the screen shows the publish line and no "CC"

#### Scenario: No publish time
- **WHEN** YouTube gave no publish time, and the phone keeps the video's saved subtitles
- **THEN** "CC" shows alone under the title

#### Scenario: The largest font
- **WHEN** the font size is the largest, and "CC" and the publish line don't fit side by side
- **THEN** the publish line shows under "CC", and nothing is cut off

#### Scenario: Offline, with saved details
- **WHEN** YouTube can't be reached, the screen shows the details saved with the video's download, and the phone keeps its saved subtitles
- **THEN** "CC" shows before the publish line

#### Scenario: A screen reader
- **WHEN** a screen reader reads a video screen that shows "CC" and "Published 7 hours ago"
- **THEN** it reads "Searchable subtitles" and "Published 7 hours ago" as one item, which isn't a button

#### Scenario: Appearing under a screen reader
- **WHEN** a screen reader is on, a publish line shows, and the "CC" appears or goes away by itself
- **THEN** the screen reader says nothing about it, and its focus stays where it was, also when it is on that line

#### Scenario: Subtitles that can't be read
- **WHEN** the database fails when the screen reads which subtitles are saved
- **THEN** the screen shows no "CC", and the video, its details and its chips work as before

#### Scenario: Fullscreen and minimized
- **WHEN** the phone keeps the video's saved subtitles, and the user watches it in fullscreen or minimizes it
- **THEN** neither the fullscreen player nor the mini player shows "CC"
