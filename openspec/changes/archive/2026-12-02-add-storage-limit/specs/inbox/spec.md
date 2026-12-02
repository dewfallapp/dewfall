# Spec Delta

## RENAMED Requirements

- FROM: `### Requirement: A navigation bar switches between the inbox, the channels and the downloads`
- TO: `### Requirement: A navigation bar switches between the app's destinations`

## MODIFIED Requirements

### Requirement: A navigation bar switches between the app's destinations
The app SHALL show a navigation bar at the bottom with four destinations, "Inbox", "Channels", "Downloads" and "Settings", in that order, each with its icon and label, and no count badges. The destination that shows SHALL be marked as selected, by a filled icon and an indicator behind it, and a screen reader SHALL hear it as selected. Tapping another destination SHALL show it.

#### Scenario: Opening Channels
- **WHEN** the inbox shows and the user taps "Channels" in the navigation bar
- **THEN** the Channels screen shows, and "Channels" is selected

#### Scenario: Opening Downloads
- **WHEN** the Channels screen shows and the user taps "Downloads" in the navigation bar
- **THEN** the Downloads screen shows, and "Downloads" is selected

#### Scenario: Opening Settings
- **WHEN** the Downloads screen shows and the user taps "Settings" in the navigation bar
- **THEN** the Settings screen shows, and "Settings" is selected

#### Scenario: Opening the app
- **WHEN** the user opens the app after onboarding has ended
- **THEN** the inbox shows, and "Inbox" is selected

### Requirement: The navigation bar shows only where it leads
The navigation bar SHALL show on the inbox, the Channels screen, the Downloads screen, the Settings screen and a channel page. It SHALL hide on Search YouTube and the video screen. While a channel page shows, the destination it was opened from SHALL be selected.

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

### Requirement: The user leaves the app through the inbox
The back gesture on the Channels screen, the Downloads screen or the Settings screen SHALL show the Inbox destination as it was, its last screen included, with "Inbox" selected. The back gesture on the inbox SHALL leave the app as Android does.

#### Scenario: Back from the Channels screen
- **WHEN** the Channels screen shows and the user makes the back gesture
- **THEN** the Inbox destination shows as it was, and when that is the inbox itself, a second back gesture leaves the app

#### Scenario: Back from the Downloads screen
- **WHEN** the user taps "Channels", then "Downloads", and makes the back gesture on the Downloads screen
- **THEN** the Inbox destination shows as it was, with "Inbox" selected

#### Scenario: Back from the Settings screen
- **WHEN** the user taps "Settings" and makes the back gesture on the Settings screen, with no dialog open
- **THEN** the Inbox destination shows as it was, with "Inbox" selected

### Requirement: Tapping the selected destination returns to its first screen
Tapping the destination that is already selected SHALL close the screens opened from it and show its first screen, the inbox, the Channels screen, the Downloads screen or the Settings screen. On its first screen, tapping it SHALL change nothing.

#### Scenario: Reselecting Channels
- **WHEN** a channel page opened from the Channels screen shows and the user taps "Channels"
- **THEN** the Channels screen shows

#### Scenario: Reselecting Downloads
- **WHEN** a channel page opened from the Downloads screen shows and the user taps "Downloads"
- **THEN** the Downloads screen shows

#### Scenario: Reselecting Settings
- **WHEN** the Settings screen shows and the user taps "Settings"
- **THEN** the Settings screen stays as it is
