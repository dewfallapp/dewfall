## ADDED Requirements

### Requirement: The Settings screen shows the Your data card
Under the "Cleanup" card, the Settings screen SHALL show a section titled "Your data" with one card of two rows: "Export data" with "Save Dewfall's data to a file." under it, then "Import data" with "Restore from an exported file." under it. A screen reader SHALL read each row's title and text as one item that can be activated. Tapping a row SHALL start what the data-export spec says.

#### Scenario: Opening Settings
- **WHEN** the user opens Settings and scrolls past "Cleanup"
- **THEN** the screen shows "Your data" and its card with "Export data" and "Import data"

#### Scenario: Largest font
- **WHEN** the phone uses its largest font and the user scrolls to "Your data"
- **THEN** both rows show their whole words, and the screen scrolls to show them

### Requirement: The Settings screen tells how an export or import ended
The Settings screen SHALL show the data-export spec's messages, such as "Data exported." and "Couldn't read this file. Pick a file that Dewfall exported.", as a short message at the bottom of its content, above the navigation bar and the mini player, which goes away by itself. A screen reader SHALL announce it.

#### Scenario: After an export
- **WHEN** the export file is written
- **THEN** "Data exported." shows at the bottom of Settings for a few seconds, and a screen reader reads it

## MODIFIED Requirements

### Requirement: Settings stay on the phone
The settings SHALL stay on the phone, in the app's own storage, which Android's backup and device transfer leave out, as all of Dewfall's data. They SHALL leave it only in an export file the user picks, as the data-export spec says. Opening Settings or changing a setting SHALL send nothing anywhere, and the app's log SHALL hold no limit value, no cleanup choice and no other user data.

#### Scenario: Changing the limit offline
- **WHEN** the phone has no connection and the user chooses a new limit
- **THEN** the limit is saved, and no request leaves the phone

#### Scenario: Changing a cleanup setting offline
- **WHEN** the phone has no connection and the user chooses "After a week"
- **THEN** the choice is saved, and no request leaves the phone
