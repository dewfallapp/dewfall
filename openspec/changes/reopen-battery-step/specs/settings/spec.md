# Spec Delta

## MODIFIED Requirements

### Requirement: The Settings screen shows the overnight downloads card
The Settings screen SHALL show a top app bar with "Dewfall" and, under it, "Settings", with no search button and no back arrow. Under the bar it SHALL show a section titled "Overnight downloads" with one card. The card SHALL hold three rows: first "Downloads wait for Wi-Fi and charging" with "Every night, Dewfall waits until your phone is charging on Wi-Fi. It never uses mobile data that counts against your plan.", then "Storage limit", then "Battery setting".

#### Scenario: Opening Settings
- **WHEN** the user taps "Settings" in the navigation bar
- **THEN** the screen shows "Dewfall" and "Settings" at the top, then "Overnight downloads" and its card with the three rows

## ADDED Requirements

### Requirement: The battery setting row opens the battery step
The row "Battery setting" SHALL say "Lets Dewfall run at night." under its title and show the chevron glyph at its end, which a screen reader SHALL NOT read. A screen reader SHALL read the title and the text as one item that can be activated. Tapping the row SHALL open the battery step, as the onboarding spec's "The battery step opens again from Settings" says.

#### Scenario: Opening the battery step
- **WHEN** the user taps "Battery setting" in Settings
- **THEN** the battery step shows, with a back arrow, and no navigation bar
