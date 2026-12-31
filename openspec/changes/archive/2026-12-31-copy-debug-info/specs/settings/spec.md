# settings Specification Delta

## ADDED Requirements

### Requirement: The Settings screen shows the Help card
Under the "Your data" card, the Settings screen SHALL show a section titled "Help" with one card of one row: "Copy debug info", with "Copies technical details to paste into a bug report." under it. A screen reader SHALL read the title and the text as one item that can be activated. Tapping it SHALL open the debug-info spec's dialog.

#### Scenario: Opening the debug info
- **WHEN** the user scrolls to "Help" and taps "Copy debug info"
- **THEN** the dialog opens with the debug info, and nothing is copied yet

#### Scenario: Largest font
- **WHEN** the phone uses its largest font and the user scrolls to "Help"
- **THEN** the row shows its whole words above the mini player and the navigation bar
