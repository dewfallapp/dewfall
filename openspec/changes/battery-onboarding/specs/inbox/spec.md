# Spec Delta

## MODIFIED Requirements

### Requirement: The app opens on the inbox
The app SHALL open on the inbox once onboarding has ended, as the onboarding spec says. Its top bar SHALL show "Dewfall", "Inbox" under it, or "Checking for new videos" while a check runs, and a search button, which a screen reader SHALL hear as "Search YouTube". The inbox SHALL have no back arrow, because no screen comes before it, and the back gesture on it SHALL leave the app as Android does.

#### Scenario: Opening the app
- **WHEN** the user opens the app after onboarding has ended
- **THEN** the inbox shows "Dewfall", "Inbox" and the search button

#### Scenario: Opening the app before onboarding has ended
- **WHEN** the user opens the app while onboarding hasn't ended
- **THEN** onboarding shows instead of the inbox

#### Scenario: Opening Search YouTube
- **WHEN** the user taps the search button
- **THEN** Search YouTube opens over the inbox
