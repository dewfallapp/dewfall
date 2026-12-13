## MODIFIED Requirements

### Requirement: The Channels screen's top bar
The Channels screen's top bar SHALL show "Dewfall", "Channels" under it, and a search button, which a screen reader SHALL hear as "Search" and which opens the "Choosing a search" sheet, as the transcript-search spec says. It SHALL have no back arrow and no menu button.

#### Scenario: The top bar
- **WHEN** the user opens the Channels screen
- **THEN** its top bar shows "Dewfall", "Channels" and the search button, and tapping the search button opens the "Choosing a search" sheet

### Requirement: The Channels screen says when it can't be read
When the app can't read what it keeps on the phone for the Channels screen, the screen SHALL show the error glyph, "Your channels can't be shown" and "Dewfall couldn't read what it keeps on this phone. Restarting the app may help.", and SHALL NOT crash. Its search button and the navigation bar SHALL still work. When the screen shows again after its read stopped, it SHALL read again.

#### Scenario: A database that can't be read
- **WHEN** the user taps "Channels" and the screen's read fails
- **THEN** the Channels screen says "Your channels can't be shown", the app stays open, the search button opens the "Choosing a search" sheet, and tapping "Inbox" shows the inbox

### Requirement: The Channels screen keeps its state
A configuration change SHALL keep the Channels screen's scroll position. After the system ends the app's process in the background, the Channels screen SHALL come back with what the phone keeps, and its scroll position. It SHALL keep no copy of the channels outside the screen beyond what "What Dewfall keeps stays on the phone" covers.

#### Scenario: A theme change
- **WHEN** the user scrolled down the Channels screen and the theme changes
- **THEN** it shows the same channels at the same scroll position

#### Scenario: Process death
- **WHEN** the system ends the app's process in the background while the Channels screen shows, and the user comes back
- **THEN** it shows the same channels at the same scroll position, and the state Android saved holds no channel name, and no channel ID or search text beyond the IDs of open channel pages, the text of open Search YouTube screens, with the start text that Search subtitles gave one, and the text of open Search subtitles screens, in either destination
