## MODIFIED Requirements

### Requirement: The Downloads screen's top bar
The Downloads screen's top bar SHALL show "Dewfall", "Downloads" under it, and a search button, which a screen reader SHALL hear as "Search" and which opens the "Choosing a search" sheet, as the transcript-search spec says. It SHALL have no back arrow and no menu button.

#### Scenario: The top bar
- **WHEN** the user opens the Downloads screen
- **THEN** the top bar says "Dewfall" and "Downloads", and has a search button and no back arrow

### Requirement: The Downloads screen shows which videos are kept
Every row of a kept video on the Downloads screen, in "Downloading" and in "On this phone", SHALL show the design system's "Kept" badge, the `keep` glyph and the word "Kept", at the start of its meta line, after the "CC" badge when the row has one, as the transcript-search spec's "Video rows mark searchable subtitles" says, and before the channel name. A screen reader SHALL read "Kept" with the row's text, and the glyph SHALL add nothing. The badge SHALL follow the mark as the database holds it.

#### Scenario: A kept download
- **WHEN** a finished download's video is kept
- **THEN** its row shows "Kept" with the `keep` glyph, then the channel name and the size of its files

#### Scenario: A kept download with saved subtitles
- **WHEN** a finished download's video is kept and its subtitles are saved
- **THEN** its row shows "CC", then "Kept", then the channel name

#### Scenario: A download that isn't kept
- **WHEN** a download's video isn't kept
- **THEN** its row shows no Kept badge

#### Scenario: Kept from the video screen
- **WHEN** the user opens a download's video from the Downloads screen, taps "Keep", and goes back
- **THEN** the row shows "Kept"

#### Scenario: Cleared from the video screen
- **WHEN** the user opens a kept download's video from the Downloads screen, taps "Kept", and goes back
- **THEN** the row shows no Kept badge

#### Scenario: Large font
- **WHEN** the font size is at its largest
- **THEN** the badge's word shows in full, and the meta line wraps

### Requirement: The Downloads screen only shows the mark
The Downloads screen SHALL have no control that keeps a video or clears its mark: a row opens the video screen, where the Keep chip is. When the marks can't be read, the rows SHALL show no Kept badge, and the screen SHALL work as before.

#### Scenario: The marks can't be read
- **WHEN** the Downloads screen shows and the app can't read which videos are kept
- **THEN** the rows show no Kept badge, and the list, its buttons and the storage card work as before
