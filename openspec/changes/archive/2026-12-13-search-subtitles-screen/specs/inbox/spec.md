## MODIFIED Requirements

### Requirement: The app opens on the inbox
The app SHALL open on the inbox once onboarding has ended, as the onboarding spec says. Its top bar SHALL show "Dewfall", "Inbox" under it, or "Checking for new videos" while a check runs, and a search button, which a screen reader SHALL hear as "Search". The inbox SHALL have no back arrow, because no screen sits under it, and the back gesture on it SHALL leave the app as Android does.

#### Scenario: Opening the app
- **WHEN** the user opens the app after onboarding has ended
- **THEN** the inbox shows "Dewfall", "Inbox", or "Checking for new videos" while the app's own check runs, and the search button

#### Scenario: Opening the app before onboarding has ended
- **WHEN** the user opens the app while onboarding hasn't ended
- **THEN** onboarding shows instead of the inbox

#### Scenario: Choosing a search
- **WHEN** the user taps the search button
- **THEN** the "Choosing a search" sheet opens over the inbox, as the transcript-search spec's "The search button offers both searches" says

#### Scenario: Opening Search YouTube
- **WHEN** the user taps the search button, then "Search YouTube" in the sheet
- **THEN** Search YouTube opens over the inbox

### Requirement: The navigation bar shows only where it leads
The navigation bar SHALL show on the inbox, the Channels screen, the Downloads screen, the Settings screen and a channel page. It SHALL hide on Search YouTube, Search subtitles, the video screen and the battery step opened from Settings. While a channel page shows, the destination it was opened from SHALL be selected.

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

### Requirement: The inbox says when it can't be read
When the app can't read what it keeps on the phone for the inbox, the inbox SHALL show the error glyph, "Your inbox can't be shown" and "Dewfall couldn't read what it keeps on this phone. Restarting the app may help.", and SHALL NOT crash. Its search button SHALL still work. When the inbox shows again after its reads stopped, it SHALL read again.

#### Scenario: A database that can't be read
- **WHEN** the user opens the app and the inbox's read fails
- **THEN** the inbox says "Your inbox can't be shown", the app stays open, and the search button opens the "Choosing a search" sheet

### Requirement: The inbox keeps its state
A configuration change, such as a theme change, a fold or a resized window, SHALL keep the inbox's scroll position. After the system ends the app's process in the background, the inbox SHALL come back with what the phone keeps, and its scroll position. The inbox SHALL keep no copy of the videos or channels outside the screen beyond what the subscriptions spec's "What Dewfall keeps stays on the phone" covers.

#### Scenario: A theme change
- **WHEN** the user scrolled down the inbox and the theme changes
- **THEN** the inbox shows the same videos at the same scroll position

#### Scenario: Process death
- **WHEN** the system ends the app's process in the background while the inbox shows, and the user comes back
- **THEN** the inbox shows the same videos, and the state Android saved holds no video title or channel name, and no video ID, channel ID or search text beyond those of open video screens, open channel pages, open Search YouTube screens, with the start text that Search subtitles gave one, and open Search subtitles screens, in any destination, as the player, subscriptions, youtube-search and transcript-search specs allow

#### Scenario: Process death on a page opened from the inbox
- **WHEN** the system ends the app's process while a video screen or channel page opened from the inbox shows
- **THEN** the state Android saved holds that page's own video or channel ID, as the player spec and the subscriptions spec allow, nothing from the inbox, and from the Channels and Downloads destinations only the IDs of their open channel pages, the text of their open Search YouTube screens, with the start text that Search subtitles gave one, and the text of their open Search subtitles screens. Those destinations hold no video screen then, because the navigation bar hides on the video screen, so a video screen is only ever the last screen of the destination that shows
