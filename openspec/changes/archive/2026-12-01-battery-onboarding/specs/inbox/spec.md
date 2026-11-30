# Spec Delta

## MODIFIED Requirements

### Requirement: The app opens on the inbox
The app SHALL open on the inbox once onboarding has ended, as the onboarding spec says. Its top bar SHALL show "Dewfall", "Inbox" under it, or "Checking for new videos" while a check runs, and a search button, which a screen reader SHALL hear as "Search YouTube". The inbox SHALL have no back arrow, because no screen sits under it, and the back gesture on it SHALL leave the app as Android does.

#### Scenario: Opening the app
- **WHEN** the user opens the app after onboarding has ended
- **THEN** the inbox shows "Dewfall", "Inbox", or "Checking for new videos" while the app's own check runs, and the search button

#### Scenario: Opening the app before onboarding has ended
- **WHEN** the user opens the app while onboarding hasn't ended
- **THEN** onboarding shows instead of the inbox

#### Scenario: Opening Search YouTube
- **WHEN** the user taps the search button
- **THEN** Search YouTube opens over the inbox

### Requirement: A navigation bar switches between the inbox, the channels and the downloads
The app SHALL show a navigation bar at the bottom with three destinations, "Inbox", "Channels" and "Downloads", in that order, each with its icon and label, and no count badges. The destination that shows SHALL be marked as selected, by a filled icon and an indicator behind it, and a screen reader SHALL hear it as selected. Tapping another destination SHALL show it.

#### Scenario: Opening Channels
- **WHEN** the inbox shows and the user taps "Channels" in the navigation bar
- **THEN** the Channels screen shows, and "Channels" is selected

#### Scenario: Opening Downloads
- **WHEN** the Channels screen shows and the user taps "Downloads" in the navigation bar
- **THEN** the Downloads screen shows, and "Downloads" is selected

#### Scenario: Opening the app
- **WHEN** the user opens the app after onboarding has ended
- **THEN** the inbox shows, and "Inbox" is selected
