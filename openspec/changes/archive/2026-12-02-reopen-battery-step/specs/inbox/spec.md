# Spec Delta

## MODIFIED Requirements

### Requirement: The navigation bar shows only where it leads
The navigation bar SHALL show on the inbox, the Channels screen, the Downloads screen, the Settings screen and a channel page. It SHALL hide on Search YouTube, the video screen and the battery step opened from Settings. While a channel page shows, the destination it was opened from SHALL be selected.

#### Scenario: A channel page from the Channels screen
- **WHEN** the user opens a channel from the Channels screen
- **THEN** the navigation bar shows under the channel page, with "Channels" selected

#### Scenario: A channel page from the Downloads screen
- **WHEN** the user opens a video from the Downloads screen, then its channel
- **THEN** the navigation bar shows under the channel page, with "Downloads" selected

#### Scenario: Search YouTube
- **WHEN** the user opens Search YouTube from the inbox
- **THEN** no navigation bar shows

#### Scenario: Settings
- **WHEN** the user taps "Settings"
- **THEN** the navigation bar shows under the Settings screen, with "Settings" selected

#### Scenario: The battery step from Settings
- **WHEN** the user taps "Battery setting" in Settings
- **THEN** no navigation bar shows
