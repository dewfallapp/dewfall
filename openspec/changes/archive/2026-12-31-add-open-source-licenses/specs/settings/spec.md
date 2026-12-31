# settings Specification Delta

## ADDED Requirements

### Requirement: The Settings screen shows the About card
Under the "Help" card, the Settings screen SHALL show a section titled "About" with one card of one row: "Open-source licenses", with "The fonts, icons and code that Dewfall uses." under it. A screen reader SHALL read the title and the text as one item that can be activated. Tapping it SHALL open the open-source-licenses spec's list, and going back SHALL return to the Settings screen at the same place.

#### Scenario: Opening the licenses
- **WHEN** the user scrolls to "About" and taps "Open-source licenses"
- **THEN** the list of licenses opens, and going back shows the "About" card again
