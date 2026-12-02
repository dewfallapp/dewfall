# settings Specification

## Purpose
The Settings screen, the navigation bar's fourth destination: what it shows and how the user changes a setting there. Every setting stays on the phone.

## Requirements

### Requirement: The Settings screen shows the overnight downloads card
The Settings screen SHALL show a top app bar with "Dewfall" and, under it, "Settings", with no search button and no back arrow. Under the bar it SHALL show a section titled "Overnight downloads" with one card. The card SHALL hold three rows: first "Downloads wait for Wi-Fi and charging" with "Every night, Dewfall waits until your phone is charging on Wi-Fi. It never uses mobile data that counts against your plan.", then "Storage limit", then "Battery setting".

#### Scenario: Opening Settings
- **WHEN** the user taps "Settings" in the navigation bar
- **THEN** the screen shows "Dewfall" and "Settings" at the top, then "Overnight downloads" and its card with the three rows

### Requirement: The Wi-Fi row only explains
The row "Downloads wait for Wi-Fi and charging" SHALL show the battery charging glyph at its start, which a screen reader SHALL NOT read. It SHALL NOT be a control: tapping it SHALL do nothing, and a screen reader SHALL read its title and text as one item with no action.

#### Scenario: Tapping the row
- **WHEN** the user taps "Downloads wait for Wi-Fi and charging"
- **THEN** nothing happens

### Requirement: The storage limit row shows the limit
The row "Storage limit" SHALL say "Downloads pause when it is full." under its title and the chosen limit at its end, such as "10 GB", with the number in the phone's own number format. A screen reader SHALL read the title, the text and the limit as one item that can be activated. Until the setting is read, the row SHALL show its title and text with no limit.

#### Scenario: The default limit
- **WHEN** the user opens Settings without having chosen a limit
- **THEN** the row says "Storage limit", "Downloads pause when it is full." and "10 GB"

### Requirement: The user chooses the storage limit
Tapping the "Storage limit" row SHALL open a dialog titled "Storage limit" with the choices "5 GB", "10 GB", "20 GB" and "50 GB", in that order, the chosen one marked, and a "Cancel" button. Choosing one SHALL save it on the phone and close the dialog, and the row SHALL then show it. "Cancel", the back gesture or a tap outside the dialog SHALL close it and change nothing. The limit SHALL be 10 GB until the user chooses one.

#### Scenario: Choosing 20 GB
- **WHEN** the limit is 10 GB, and the user taps "Storage limit" and then "20 GB"
- **THEN** the dialog closes, the row says "20 GB", and the Downloads screen's card shows "/ 20 GB"

#### Scenario: Cancelling
- **WHEN** the user opens the dialog and taps "Cancel"
- **THEN** the dialog closes and the limit stays as it was

#### Scenario: After the app restarts
- **WHEN** the user chose "5 GB", and the app's process ends and the user opens Settings again
- **THEN** the row says "5 GB"

### Requirement: A setting that can't be read or saved changes nothing
When the phone can't read the settings, the Settings screen SHALL show the default limit, 10 GB, and SHALL NOT crash. When a chosen limit can't be saved, the dialog SHALL close and the row SHALL keep the limit the phone holds.

#### Scenario: A damaged settings file
- **WHEN** the settings file on the phone can't be read
- **THEN** the row says "10 GB" and the app keeps working

### Requirement: The Settings screen fits any window
On a phone the Settings screen SHALL stay in portrait. In any wider window it SHALL keep its content in one centered column of readable width, and its background SHALL fill the window and draw under the system bars. No text or control SHALL sit under the system bars, the display cutout, the mini player or the navigation bar, and the content SHALL scroll when it doesn't fit, such as at the largest font.

#### Scenario: Largest font
- **WHEN** the phone's font is at its largest size and the user opens Settings
- **THEN** every word of every row shows, and the content scrolls above the mini player and the navigation bar

#### Scenario: A tablet in landscape
- **WHEN** the user opens Settings on a tablet in landscape
- **THEN** the card sits in one centered column of readable width

### Requirement: The Settings screen keeps its state
The Settings screen SHALL keep its scroll position across configuration changes and process death. An open dialog SHALL stay open across a configuration change.

#### Scenario: Rotation with the dialog open
- **WHEN** the dialog is open and the user rotates a tablet
- **THEN** the dialog stays open with the same choice marked

### Requirement: Settings stay on the phone
The settings SHALL stay on the phone, in the app's own storage, which Android's backup and device transfer leave out, as all of Dewfall's data. Opening Settings or changing a setting SHALL send nothing anywhere, and the app's log SHALL hold no limit value and no other user data.

#### Scenario: Changing the limit offline
- **WHEN** the phone has no connection and the user chooses a new limit
- **THEN** the limit is saved, and no request leaves the phone

### Requirement: The battery setting row opens the battery step
The row "Battery setting" SHALL say "Lets Dewfall run at night." under its title and show the chevron glyph at its end, which a screen reader SHALL NOT read. A screen reader SHALL read the title and the text as one item that can be activated. Tapping the row SHALL open the battery step, as the onboarding spec's "The battery step opens again from Settings" says.

#### Scenario: Opening the battery step
- **WHEN** the user taps "Battery setting" in Settings
- **THEN** the battery step shows, with a back arrow, and no navigation bar
