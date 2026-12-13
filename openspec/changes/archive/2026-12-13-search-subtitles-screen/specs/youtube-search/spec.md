## MODIFIED Requirements

### Requirement: The keyboard opens once
The search field SHALL take focus and the on-screen keyboard SHALL open the first time the screen opens. Each time the user opens Search YouTube from the "Choosing a search" sheet, from a "No channels yet" state or from Search subtitles counts as a first time, because it opens a new screen. It SHALL NOT open again by itself after a configuration change or when the user comes back to the screen. Sending a search with the on-screen keyboard's search key SHALL hide that keyboard, so the results show.

#### Scenario: First open
- **WHEN** the screen opens with no saved state, such as when the user opens it from the sheet over the inbox, the Channels screen or the Downloads screen
- **THEN** the field has focus and the on-screen keyboard is open

#### Scenario: First open with a starting text
- **WHEN** the user taps "Search YouTube instead" on Search subtitles after searching for "lighthouse"
- **THEN** the field holds "lighthouse" with the cursor after it, the field has focus and the on-screen keyboard is open

#### Scenario: After a search
- **WHEN** the user sends a search with the on-screen keyboard's search key
- **THEN** the on-screen keyboard closes, and opening it again takes a tap on the field

#### Scenario: A configuration change
- **WHEN** the screen shows results, the keyboard is closed, and the theme changes
- **THEN** the keyboard stays closed

### Requirement: Search YouTube opens from the inbox, the Channels screen and the Downloads screen
Search YouTube SHALL open from "Search YouTube" in the "Choosing a search" sheet, which the search button of the inbox, of the Channels screen and of the Downloads screen opens, and from the "Search YouTube" button of the inbox's and the Channels screen's "No channels yet" states. It SHALL show its title, the line "Videos to stream and channels to follow", and an empty search field. It SHALL also open from Search subtitles' "Search YouTube instead", with that search's query in its field and nothing sent until the user sends it. Tapping a second time while the screen opens SHALL NOT open it twice.

#### Scenario: Opening Search YouTube
- **WHEN** the user taps the inbox's search button, then "Search YouTube" in the sheet
- **THEN** Search YouTube shows its title, the line "Videos to stream and channels to follow", an empty search field and a back arrow

#### Scenario: Opening Search YouTube from the Channels screen
- **WHEN** the user taps the Channels screen's search button, then "Search YouTube" in the sheet
- **THEN** Search YouTube shows an empty search field and a back arrow, and no navigation bar

#### Scenario: Opening Search YouTube from the Downloads screen
- **WHEN** the user taps the Downloads screen's search button, then "Search YouTube" in the sheet
- **THEN** Search YouTube shows an empty search field and a back arrow, and no navigation bar

#### Scenario: Opening Search YouTube from Search subtitles
- **WHEN** Search subtitles found no moment for "lighthouse" and the user taps "Search YouTube instead"
- **THEN** Search YouTube shows "lighthouse" in its field and the message from before the first search, and no request goes to YouTube until the user sends the search

### Requirement: Search YouTube's back arrow returns to the screen it opened from
Search YouTube's top bar SHALL have a back arrow, which a screen reader SHALL hear as "Back". The back arrow and the back gesture SHALL return to the screen Search YouTube opened from, the inbox, the Channels screen, the Downloads screen or Search subtitles. Tapping the back arrow twice SHALL return to that screen and go no further.

#### Scenario: Going back
- **WHEN** the user opened Search YouTube from the inbox, it shows results, and the user taps the back arrow
- **THEN** the inbox shows, and opening Search YouTube again shows an empty field

#### Scenario: Going back to the Channels screen
- **WHEN** the user opened Search YouTube from the Channels screen and makes the back gesture
- **THEN** the Channels screen shows, with "Channels" selected

#### Scenario: Going back to the Downloads screen
- **WHEN** the user opened Search YouTube from the Downloads screen and makes the back gesture
- **THEN** the Downloads screen shows, with "Downloads" selected

#### Scenario: Going back to Search subtitles
- **WHEN** the user opened Search YouTube with "Search YouTube instead" and makes the back gesture
- **THEN** Search subtitles shows its query and "No moments found" as before

#### Scenario: A double tap on the back arrow
- **WHEN** the user opened Search YouTube from the inbox and taps its back arrow twice quickly
- **THEN** the inbox shows, and the app stays open

### Requirement: Search text stays private
The app SHALL never log the search text, or the titles, channel names, descriptions and IDs of results, and SHALL send them nowhere but YouTube. It SHALL keep no search history. The only copies kept outside the screen SHALL be the text of each open Search YouTube's field, at most one per destination, the starting text that Search subtitles gave it, and the ID of a video or a channel opened from the results, in the state Android saves before ending the process. The player spec's "Video details stay private" covers the opened video.

#### Scenario: Logs after a search
- **WHEN** the user searches and results show
- **THEN** the app's log lines name the search and its outcome category and count, and hold no search text, title, channel name, description or ID

#### Scenario: Opening a result
- **WHEN** the user opens a result and the system later ends the app's process in the background
- **THEN** the state Android saved holds the field's text and that video's ID, and no title, channel name or other result

#### Scenario: Opening a channel
- **WHEN** the user opens a channel from the results and the system later ends the app's process in the background
- **THEN** the state Android saved holds the field's text and that channel's ID, and no channel name, description or other result

#### Scenario: Subscribing from a channel row
- **WHEN** the user subscribes from a channel row
- **THEN** no request leaves the phone, nothing about the channel is written to the app's log, and the channel is kept only as the subscriptions spec's "What Dewfall keeps stays on the phone" says
