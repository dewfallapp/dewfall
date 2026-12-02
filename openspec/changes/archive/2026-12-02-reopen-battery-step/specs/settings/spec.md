# Spec Delta

## MODIFIED Requirements

### Requirement: The Settings screen shows the overnight downloads card
The Settings screen SHALL show a top app bar with "Dewfall" and, under it, "Settings", with no search button and no back arrow. Under the bar it SHALL show a section titled "Overnight downloads" with one card. The card SHALL hold three rows: first "Downloads wait for Wi-Fi and charging" with "Every night, Dewfall waits until your phone is charging on Wi-Fi. It never uses mobile data that counts against your plan.", then "Storage limit", then "Battery setting".

#### Scenario: Opening Settings
- **WHEN** the user taps "Settings" in the navigation bar
- **THEN** the screen shows "Dewfall" and "Settings" at the top, then "Overnight downloads" and its card with the three rows

### Requirement: The Settings screen fits any window
On a phone the Settings screen SHALL stay in portrait. In any wider window it SHALL keep its content in one centered column of readable width, and its background SHALL fill the window and draw under the system bars. No text or control SHALL sit under the system bars, the display cutout, the mini player or the navigation bar, and the content SHALL scroll when it doesn't fit, such as at the largest font.

#### Scenario: Largest font
- **WHEN** the phone's font is at its largest size and the user opens Settings
- **THEN** every word of every row shows, and the content scrolls above the mini player and the navigation bar

#### Scenario: A tablet in landscape
- **WHEN** the user opens Settings on a tablet in landscape
- **THEN** the card sits in one centered column of readable width

## ADDED Requirements

### Requirement: The battery setting row opens the battery step
The row "Battery setting" SHALL say "Lets Dewfall run at night." under its title and show the chevron glyph at its end, which a screen reader SHALL NOT read. A screen reader SHALL read the title and the text as one item that can be activated. Tapping the row SHALL open the battery step, as the onboarding spec's "The battery step opens again from Settings" says.

#### Scenario: Opening the battery step
- **WHEN** the user taps "Battery setting" in Settings
- **THEN** the battery step shows, with a back arrow, and no navigation bar
