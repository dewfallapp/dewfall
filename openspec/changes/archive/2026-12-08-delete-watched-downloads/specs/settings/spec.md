# Spec Delta

## ADDED Requirements

### Requirement: The Settings screen shows the Cleanup card
Under the "Overnight downloads" card, the Settings screen SHALL show a section titled "Cleanup" with one card. The card SHALL show "Delete watched videos", then its four choices, then the row "Clear unwatched videos after two weeks" with "Removes downloads you haven't opened in 14 days." under it and a switch at its end.

#### Scenario: Opening Settings
- **WHEN** the user opens Settings and scrolls past "Overnight downloads"
- **THEN** the screen shows "Cleanup" and its card, with "Delete watched videos", the four choices and the switch row

### Requirement: The user chooses when watched videos are deleted
"Delete watched videos" SHALL offer "The next night", "Right away", "After a week" and "Never", in that order, as a radio group, with the chosen one marked. Tapping a choice SHALL save it on the phone and mark it. The choice SHALL be "The next night" until the user chooses another. A screen reader SHALL read the title as the group's heading, and each choice as a radio button with its words and whether it is selected.

#### Scenario: The default
- **WHEN** the user opens Settings without having chosen
- **THEN** "The next night" is marked

#### Scenario: Choosing After a week
- **WHEN** the user taps "After a week"
- **THEN** "After a week" is marked, and the overnight work follows it from its next run

#### Scenario: After the app restarts
- **WHEN** the user chose "Never", and the app's process ends and the user opens Settings again
- **THEN** "Never" is marked

### Requirement: The user turns clearing unwatched videos on or off
Tapping the row "Clear unwatched videos after two weeks", or its switch, SHALL turn the setting on or off, save it on the phone, and move the switch. The setting SHALL be off until the user turns it on. A screen reader SHALL read the title, the text and the switch's state as one item that can be toggled.

#### Scenario: Turning it on
- **WHEN** the switch is off and the user taps the row
- **THEN** the switch is on, and the overnight work clears unwatched videos from its next run

#### Scenario: The default
- **WHEN** the user opens Settings without having turned it on
- **THEN** the switch is off

### Requirement: The Cleanup card waits for the settings
Until the cleanup settings are read, the card SHALL show its words with no choice marked, the switch off, and no choice or switch that can be tapped.

#### Scenario: Before the first read
- **WHEN** Settings opens and the phone hasn't answered yet
- **THEN** no choice is marked, and tapping a choice or the switch does nothing

## MODIFIED Requirements

### Requirement: A setting that can't be read or saved changes nothing
When the phone can't read the settings, the Settings screen SHALL show the defaults: the limit 10 GB, "The next night" marked and the switch off, and SHALL NOT crash. When a chosen limit can't be saved, the dialog SHALL close and the row SHALL keep the limit the phone holds. When a cleanup choice or the switch can't be saved, the card SHALL keep showing what the phone holds.

#### Scenario: A damaged settings file
- **WHEN** the settings file on the phone can't be read
- **THEN** the row says "10 GB", "The next night" is marked, the switch is off, and the app keeps working

#### Scenario: A cleanup choice that can't be saved
- **WHEN** "The next night" is marked, and the user taps "Never" while the settings can't be saved
- **THEN** "The next night" stays marked

### Requirement: Settings stay on the phone
The settings SHALL stay on the phone, in the app's own storage, which Android's backup and device transfer leave out, as all of Dewfall's data. Opening Settings or changing a setting SHALL send nothing anywhere, and the app's log SHALL hold no limit value, no cleanup choice and no other user data.

#### Scenario: Changing the limit offline
- **WHEN** the phone has no connection and the user chooses a new limit
- **THEN** the limit is saved, and no request leaves the phone

#### Scenario: Changing a cleanup setting offline
- **WHEN** the phone has no connection and the user chooses "After a week"
- **THEN** the choice is saved, and no request leaves the phone

### Requirement: The Settings screen fits any window
On a phone the Settings screen SHALL stay in portrait. In any wider window it SHALL keep its content in one centered column of readable width, and its background SHALL fill the window and draw under the system bars. No text or control SHALL sit under the system bars, the display cutout, the mini player or the navigation bar, and the content SHALL scroll when it doesn't fit, such as at the largest font.

#### Scenario: Largest font
- **WHEN** the phone's font is at its largest size and the user opens Settings
- **THEN** every word of every row shows, and the content scrolls above the mini player and the navigation bar

#### Scenario: A tablet in landscape
- **WHEN** the user opens Settings on a tablet in landscape
- **THEN** the cards sit in one centered column of readable width
