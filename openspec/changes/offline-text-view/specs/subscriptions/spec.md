# Spec Delta

## MODIFIED Requirements

### Requirement: The Channels screen keeps its state
A configuration change SHALL keep the Channels screen's scroll position. After the system ends the app's process in the background, the Channels screen SHALL come back with what the phone keeps, and its scroll position. It SHALL keep no copy of the channels outside the screen beyond what "What Dewfall keeps stays on the phone" covers.

#### Scenario: A theme change
- **WHEN** the user scrolled down the Channels screen and the theme changes
- **THEN** it shows the same channels at the same scroll position

#### Scenario: Process death
- **WHEN** the system ends the app's process in the background while the Channels screen shows, and the user comes back
- **THEN** it shows the same channels at the same scroll position, and the state Android saved holds no channel name, and no channel ID or search text beyond the IDs of open channel pages, the text of open Search YouTube screens, with the start text that Search subtitles gave one, the text of open Search subtitles screens, and the video ID, line ID, time and places of open saved subtitles screens, in either destination
