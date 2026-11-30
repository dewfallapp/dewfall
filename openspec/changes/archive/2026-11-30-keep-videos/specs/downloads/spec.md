# Spec Delta

## ADDED Requirements

### Requirement: The Downloads screen shows which videos are kept
Every row of a kept video on the Downloads screen, in "Downloading" and in "On this phone", SHALL show the design system's "Kept" badge, the `keep` glyph and the word "Kept", at the start of its meta line, before the channel name. A screen reader SHALL read "Kept" with the row's text, and the glyph SHALL add nothing. The badge SHALL follow the mark as the database holds it.

#### Scenario: A kept download
- **WHEN** a finished download's video is kept
- **THEN** its row shows "Kept" with the `keep` glyph, then the channel name and the size of its files

#### Scenario: A download that isn't kept
- **WHEN** a download's video isn't kept
- **THEN** its row shows no badge

#### Scenario: Kept from the video screen
- **WHEN** the user opens a download's video from the Downloads screen, taps "Keep", and goes back
- **THEN** the row shows "Kept"

#### Scenario: Cleared from the video screen
- **WHEN** the user opens a kept download's video from the Downloads screen, taps "Kept", and goes back
- **THEN** the row shows no badge

#### Scenario: Large font
- **WHEN** the font size is at its largest
- **THEN** the badge's word shows in full, and the meta line wraps

### Requirement: The Downloads screen only shows the mark
The Downloads screen SHALL have no control that keeps a video or clears its mark: a row opens the video screen, where the Keep chip is. When the marks can't be read, the rows SHALL show no badge, and the screen SHALL work as before.

#### Scenario: The marks can't be read
- **WHEN** the Downloads screen shows and the app can't read which videos are kept
- **THEN** the rows show no badge, and the list, its buttons and the storage card work as before

### Requirement: The inbox, the channel page and Search YouTube show no Kept badge
The inbox, the channel page and Search YouTube SHALL show no Kept badge, as their frames show none.

#### Scenario: The inbox
- **WHEN** a video in the inbox is kept
- **THEN** its inbox row looks as it did before it was kept
