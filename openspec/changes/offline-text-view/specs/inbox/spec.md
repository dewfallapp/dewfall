# Spec Delta

## MODIFIED Requirements

### Requirement: The inbox keeps its state
A configuration change, such as a theme change, a fold or a resized window, SHALL keep the inbox's scroll position. After the system ends the app's process in the background, the inbox SHALL come back with what the phone keeps, and its scroll position. The inbox SHALL keep no copy of the videos or channels outside the screen beyond what the subscriptions spec's "What Dewfall keeps stays on the phone" covers.

#### Scenario: A theme change
- **WHEN** the user scrolled down the inbox and the theme changes
- **THEN** the inbox shows the same videos at the same scroll position

#### Scenario: Process death
- **WHEN** the system ends the app's process in the background while the inbox shows, and the user comes back
- **THEN** the inbox shows the same videos, and the state Android saved holds no video title or channel name, and no video ID, channel ID or search text beyond those of open video screens, open channel pages, open Search YouTube screens, with the start text that Search subtitles gave one, and open Search subtitles screens, and beyond the video ID, line ID, time and places of an open saved subtitles screen, in any destination, as the player, subscriptions, youtube-search and transcript-search specs allow

#### Scenario: Process death on a page opened from the inbox
- **WHEN** the system ends the app's process while a video screen or channel page opened from the inbox shows
- **THEN** the state Android saved holds that page's own video or channel ID, as the player spec and the subscriptions spec allow, nothing from the inbox, and from the Channels and Downloads destinations only the IDs of their open channel pages, the text of their open Search YouTube screens, with the start text that Search subtitles gave one, the text of their open Search subtitles screens, and the video ID, line ID, time and places of their open saved subtitles screens. Those destinations hold no video screen then, because the navigation bar hides on the video screen, so a video screen is only ever the last screen of the destination that shows

### Requirement: The navigation bar shows only where it leads
The navigation bar SHALL show on the inbox, the Channels screen, the Downloads screen, the Settings screen and a channel page. It SHALL hide on Search YouTube, Search subtitles, the saved subtitles screen, the video screen and the battery step opened from Settings. While a channel page shows, the destination it was opened from SHALL be selected.

#### Scenario: A channel page from the Channels screen
- **WHEN** the user opens a channel from the Channels screen
- **THEN** the navigation bar shows under the channel page, with "Channels" selected

#### Scenario: A channel page from the Downloads screen
- **WHEN** the user opens a video from the Downloads screen, then its channel
- **THEN** the navigation bar shows under the channel page, with "Downloads" selected

#### Scenario: Search YouTube
- **WHEN** the user opens Search YouTube from the inbox
- **THEN** no navigation bar shows

#### Scenario: Search subtitles
- **WHEN** the user opens Search subtitles from the inbox
- **THEN** no navigation bar shows

#### Scenario: Settings
- **WHEN** the user taps "Settings"
- **THEN** the navigation bar shows under the Settings screen, with "Settings" selected

#### Scenario: The battery step from Settings
- **WHEN** the user taps "Battery setting" in Settings
- **THEN** no navigation bar shows

#### Scenario: Saved subtitles
- **WHEN** the phone is offline and the user taps a moment of a video that isn't on the phone, in Search subtitles
- **THEN** the saved subtitles show, and no navigation bar shows
