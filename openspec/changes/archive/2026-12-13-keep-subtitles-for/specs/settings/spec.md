## ADDED Requirements

### Requirement: The Settings screen shows the Subtitles card
Under the "Cleanup" card, the Settings screen SHALL show a section titled "Subtitles" with one card of one row: "Keep subtitles for", with "Saved subtitles make watched videos searchable." under it and the chosen time at its end, such as "Forever". A screen reader SHALL read the title, the text and the time as one item that can be activated. Until the setting is read, the row SHALL show its title and text with no time, and tapping it SHALL do nothing.

#### Scenario: The default
- **WHEN** the user opens Settings without having chosen, and scrolls past "Cleanup"
- **THEN** the screen shows "Subtitles" and its card, with "Keep subtitles for", "Saved subtitles make watched videos searchable." and "Forever"

#### Scenario: Before the first read
- **WHEN** Settings opens and the phone hasn't answered yet
- **THEN** the row shows no time, and tapping it opens nothing

#### Scenario: Largest font
- **WHEN** the phone uses its largest font and the user scrolls to "Subtitles"
- **THEN** the row shows its whole words and its time, and the screen scrolls to show them

### Requirement: The user chooses how long subtitles are kept
Tapping "Keep subtitles for" SHALL open a dialog titled "Keep subtitles for" with "3 months", "6 months", "1 year" and "Forever", in that order, the chosen one marked, and a "Cancel" button, with each number in the phone's own number format. Choosing one SHALL save it on the phone and close the dialog, and the row SHALL then show it. "Cancel", the back gesture or a tap outside the dialog SHALL close it and change nothing. The choice SHALL be "Forever" until the user chooses another.

#### Scenario: Choosing 6 months
- **WHEN** the choice is "Forever", and the user taps "Keep subtitles for" and then "6 months"
- **THEN** the dialog closes, the row says "6 months", and the overnight work follows it from its next run

#### Scenario: Cancelling
- **WHEN** the user opens the dialog and taps "Cancel"
- **THEN** the dialog closes and the choice stays as it was

#### Scenario: After the app restarts
- **WHEN** the user chose "1 year", and the app's process ends and the user opens Settings again
- **THEN** the row says "1 year"

#### Scenario: A shorter choice deletes nothing at once
- **WHEN** the user changes the choice from "Forever" to "3 months" and then back to "Forever" before the overnight work runs
- **THEN** no saved subtitles are deleted

#### Scenario: Rotation with the dialog open
- **WHEN** the dialog is open and the user rotates a tablet
- **THEN** the dialog stays open with the same choice marked

## MODIFIED Requirements

### Requirement: A setting that can't be read or saved changes nothing
When the phone can't read the settings, the Settings screen SHALL show the defaults: the limit 10 GB, "The next night" marked, the switch off and "Forever" for subtitles, and SHALL NOT crash. When a chosen limit or a chosen time for subtitles can't be saved, the dialog SHALL close and the row SHALL keep what the phone holds. When a cleanup choice or the switch can't be saved, the card SHALL keep showing what the phone holds.

#### Scenario: A damaged settings file
- **WHEN** the settings file on the phone can't be read
- **THEN** the row says "10 GB", "The next night" is marked, the switch is off, "Keep subtitles for" says "Forever", and the app keeps working

#### Scenario: A cleanup choice that can't be saved
- **WHEN** "The next night" is marked, and the user taps "Never" while the settings can't be saved
- **THEN** "The next night" stays marked

#### Scenario: A time for subtitles that can't be saved
- **WHEN** "Keep subtitles for" says "Forever", and the user chooses "3 months" while the settings can't be saved
- **THEN** the dialog closes, and the row still says "Forever"

### Requirement: The Settings screen shows the Your data card
Under the "Subtitles" card, the Settings screen SHALL show a section titled "Your data" with one card of two rows: "Export data" with "Save Dewfall's data to a file." under it, then "Import data" with "Restore from an exported file." under it. A screen reader SHALL read each row's title and text as one item that can be activated. Tapping a row SHALL start what the data-export spec says.

#### Scenario: Opening Settings
- **WHEN** the user opens Settings and scrolls past "Subtitles"
- **THEN** the screen shows "Your data" and its card with "Export data" and "Import data"

#### Scenario: Largest font
- **WHEN** the phone uses its largest font and the user scrolls to "Your data"
- **THEN** both rows show their whole words, and the screen scrolls to show them

### Requirement: Settings stay on the phone
The settings SHALL stay on the phone, in the app's own storage, which Android's backup and device transfer leave out, as all of Dewfall's data. They SHALL leave it only in an export file the user picks, as the data-export spec says. Opening Settings or changing a setting SHALL send nothing anywhere, and the app's log SHALL hold no limit value, no cleanup choice, no time for subtitles and no other user data.

#### Scenario: Changing the limit offline
- **WHEN** the phone has no connection and the user chooses a new limit
- **THEN** the limit is saved, and no request leaves the phone

#### Scenario: Changing a cleanup setting offline
- **WHEN** the phone has no connection and the user chooses "After a week"
- **THEN** the choice is saved, and no request leaves the phone

#### Scenario: Changing the time for subtitles offline
- **WHEN** the phone has no connection and the user chooses "6 months" for subtitles
- **THEN** the choice is saved, no request leaves the phone, and the log doesn't name the choice
