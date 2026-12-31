# settings Specification

## Purpose
The Settings screen, the navigation bar's fourth destination: what it shows and how the user changes a setting there. Every setting stays on the phone, unless the user exports it to a file they pick, as the data-export spec says.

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

### Requirement: The Settings screen fits any window
On a phone the Settings screen SHALL stay in portrait. In any wider window it SHALL keep its content in one centered column of readable width, and its background SHALL fill the window and draw under the system bars. No text or control SHALL sit under the system bars, the display cutout, the mini player or the navigation bar, and the content SHALL scroll when it doesn't fit, such as at the largest font.

#### Scenario: Largest font
- **WHEN** the phone's font is at its largest size and the user opens Settings
- **THEN** every word of every row shows, and the content scrolls above the mini player and the navigation bar

#### Scenario: A tablet in landscape
- **WHEN** the user opens Settings on a tablet in landscape
- **THEN** the cards sit in one centered column of readable width

### Requirement: The Settings screen keeps its state
The Settings screen SHALL keep its scroll position across configuration changes and process death. An open dialog SHALL stay open across a configuration change.

#### Scenario: Rotation with the dialog open
- **WHEN** the dialog is open and the user rotates a tablet
- **THEN** the dialog stays open with the same choice marked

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

### Requirement: The battery setting row opens the battery step
The row "Battery setting" SHALL say "Lets Dewfall run at night." under its title and show the chevron glyph at its end, which a screen reader SHALL NOT read. A screen reader SHALL read the title and the text as one item that can be activated. Tapping the row SHALL open the battery step, as the onboarding spec's "The battery step opens again from Settings" says.

#### Scenario: Opening the battery step
- **WHEN** the user taps "Battery setting" in Settings
- **THEN** the battery step shows, with a back arrow, and no navigation bar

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

### Requirement: The Settings screen shows the Your data card
Under the "Subtitles" card, the Settings screen SHALL show a section titled "Your data" with one card of two rows: "Export data" with "Save Dewfall's data to a file." under it, then "Import data" with "Restore from an exported file." under it. A screen reader SHALL read each row's title and text as one item that can be activated. Tapping a row SHALL start what the data-export spec says.

#### Scenario: Opening Settings
- **WHEN** the user opens Settings and scrolls past "Subtitles"
- **THEN** the screen shows "Your data" and its card with "Export data" and "Import data"

#### Scenario: Largest font
- **WHEN** the phone uses its largest font and the user scrolls to "Your data"
- **THEN** both rows show their whole words, and the screen scrolls to show them

### Requirement: The Settings screen tells how an export or import ended
The Settings screen SHALL show the data-export spec's messages, such as "Data exported." and "Couldn't read this file. Pick a file that Dewfall exported.", as a short message at the bottom of its content, above the navigation bar and the mini player, which goes away by itself. A screen reader SHALL announce it.

#### Scenario: After an export
- **WHEN** the export file is written
- **THEN** "Data exported." shows at the bottom of Settings for a few seconds, and a screen reader reads it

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

### Requirement: The Settings screen shows the Help card
Under the "Your data" card, the Settings screen SHALL show a section titled "Help" with one card of one row: "Copy debug info", with "Copies technical details to paste into a bug report." under it. A screen reader SHALL read the title and the text as one item that can be activated. Tapping it SHALL open the debug-info spec's dialog.

#### Scenario: Opening the debug info
- **WHEN** the user scrolls to "Help" and taps "Copy debug info"
- **THEN** the dialog opens with the debug info, and nothing is copied yet

#### Scenario: Largest font
- **WHEN** the phone uses its largest font and the user scrolls to "Help"
- **THEN** the row shows its whole words above the mini player and the navigation bar

### Requirement: The Settings screen shows the About card
Under the "Help" card, the Settings screen SHALL show a section titled "About" with one card of one row: "Open-source licenses", with "The fonts, icons and code that Dewfall uses." under it. A screen reader SHALL read the title and the text as one item that can be activated. Tapping it SHALL open the open-source-licenses spec's list, and going back SHALL return to the Settings screen at the same place.

#### Scenario: Opening the licenses
- **WHEN** the user scrolls to "About" and taps "Open-source licenses"
- **THEN** the list of licenses opens, and going back shows the "About" card again
