## ADDED Requirements

### Requirement: The search button offers both searches
The search button of the inbox, the Channels screen and the Downloads screen SHALL open the "Choosing a search" sheet, titled "Search". It SHALL offer "Search YouTube", with "Videos to stream and channels to follow. Needs the internet.", and "Search subtitles", with "Moments in videos you have watched, from their saved subtitles. Works offline." Choosing one SHALL close the sheet and open that search over the screen the sheet opened on.

#### Scenario: Opening the sheet
- **WHEN** the user taps the inbox's search button
- **THEN** the sheet shows "Search", then "Search YouTube" and "Search subtitles", each with its line

#### Scenario: Choosing Search subtitles
- **WHEN** the sheet shows over the Downloads screen and the user taps "Search subtitles"
- **THEN** the sheet closes and Search subtitles opens, and going back from it shows the Downloads screen

#### Scenario: Choosing Search YouTube
- **WHEN** the sheet shows over the Channels screen and the user taps "Search YouTube"
- **THEN** the sheet closes and Search YouTube opens with an empty field

### Requirement: The sheet closes without a choice
The back gesture, a tap outside the sheet and a drag down SHALL close the sheet and open nothing. A screen reader SHALL hear each choice as its title and its line, as one item. The sheet SHALL stay open, with nothing chosen, across a configuration change.

#### Scenario: Going back
- **WHEN** the sheet shows over the inbox and the user makes the back gesture
- **THEN** the sheet closes, the inbox shows, and no search opens

#### Scenario: Rotating with the sheet open
- **WHEN** the sheet shows on a tablet and the user turns it
- **THEN** the sheet still shows, with nothing chosen

### Requirement: Search subtitles shows how many videos it covers
Search subtitles SHALL show a back arrow, the title "Search subtitles", and under it the number of watched videos whose subtitles are saved, such as "24 watched videos with saved subtitles", "1 watched video with saved subtitles", or "No watched videos with saved subtitles yet". The number SHALL follow watch marks, saves and deletes while the screen shows. When the number can't be read, the line SHALL NOT show, and the rest of the screen SHALL work as before.

#### Scenario: Some videos
- **WHEN** 24 videos are marked watched and have saved subtitles, and 3 more are watched without saved subtitles
- **THEN** the line says "24 watched videos with saved subtitles"

#### Scenario: Marked watched while the screen shows
- **WHEN** the screen shows 24, and a video with saved subtitles that plays in the mini player passes 90 percent
- **THEN** the line says "25 watched videos with saved subtitles"

#### Scenario: A number that can't be read
- **WHEN** the read of which watched videos have saved subtitles fails, and the user searches for "light"
- **THEN** no line shows under the title, and the search runs and shows its results

### Requirement: Search subtitles explains itself before a search
Before a search, Search subtitles SHALL show a field with "Search saved subtitles", the subtitles glyph, "Find a moment you remember", "Searches the words spoken in videos you've watched, using subtitles saved on this phone. Works offline." and "Choose how long subtitles are kept in Settings." The field SHALL take focus and the keyboard SHALL open the first time the screen opens, and not again by itself.

#### Scenario: Opening the screen
- **WHEN** the user opens Search subtitles from the sheet
- **THEN** the screen shows "Find a moment you remember" and its two lines, the field has focus, and the keyboard is open

### Requirement: A search runs as the user types
Search subtitles SHALL search for the field's text, trimmed of spaces at both ends, 300 milliseconds after the user stops typing, and at once when the user presses the keyboard's search key or Enter, which SHALL also hide the keyboard. Results SHALL always be those of a text the field held, and once a search of the field's latest text ends, those of that text. The field SHALL never hold a line break.

#### Scenario: Typing a word
- **WHEN** the user types "light" and stops
- **THEN** the results for "light" show without pressing the search key

#### Scenario: Typing on
- **WHEN** the user types "lig", stops, then types "ht" before the results for "lig" show
- **THEN** the screen shows the results for "light" and never those for "lig"

#### Scenario: The search key
- **WHEN** the user types "light" and presses the keyboard's search key
- **THEN** the results for "light" show at once and the keyboard closes

### Requirement: A query without a letter or digit shows the screen as before a search
When the field is empty, or its text holds no letter or digit, Search subtitles SHALL show the screen as before a search, never "No moments found". The field SHALL show a clear button, heard as "Clear search", while it holds text, and clearing SHALL empty it and show the screen as before a search.

#### Scenario: Punctuation only
- **WHEN** the user types "?!"
- **THEN** the screen shows "Find a moment you remember"

#### Scenario: Clearing
- **WHEN** results show and the user taps the clear button
- **THEN** the field is empty and the screen shows "Find a moment you remember"

### Requirement: Results say how many moments matched
Above the results, Search subtitles SHALL say how many lines matched in how many videos, such as "6 moments in 3 videos", "1 moment in 1 video" or "3 moments in 1 video", counting the lines and videos it shows.

#### Scenario: Three videos
- **WHEN** a search finds 3 lines in one video, 1 in another and 2 in a third
- **THEN** the screen says "6 moments in 3 videos"

### Requirement: Results say when more moments matched
When the search says that more lines matched than it returns, Search subtitles SHALL say so under the count line: "More moments matched than show here. Add a word to narrow the search." Otherwise it SHALL NOT show that line.

#### Scenario: Too many moments
- **WHEN** a search for "the" matches 800 lines in watched videos
- **THEN** the screen says "500 moments in" the number of videos shown, then "More moments matched than show here. Add a word to narrow the search."

#### Scenario: Few moments
- **WHEN** a search matches 6 lines
- **THEN** the screen doesn't say that more moments matched

### Requirement: Each video's card shows the video
Results SHALL show one card per video, in the search's order. A card SHALL start with the video's thumbnail and length, its title, its channel, when it was marked watched, "Kept" when the user keeps it, and whether it is downloaded: the downloaded glyph, heard as "Downloaded", for a finished download, and "Not downloaded" otherwise. Saved details that are missing SHALL be left out, and a missing title SHALL show "Untitled video".

#### Scenario: A downloaded and kept video
- **WHEN** a search matches a video that is downloaded and kept
- **THEN** its card shows its title, its channel, "Kept", when it was watched and the downloaded glyph

#### Scenario: A streamed video
- **WHEN** a search matches a video that was streamed and never downloaded
- **THEN** its card says "Not downloaded"

### Requirement: When a video was watched reads by the calendar
A card SHALL say when its video was marked watched by calendar days in the phone's time zone: "Watched today", "Watched yesterday", "Watched 4 days ago" up to 13 days, then "Watched 2 weeks ago", "Watched 3 months ago" and "Watched 2 years ago", as Search YouTube's rows count days, weeks, months and years.

#### Scenario: Four days ago
- **WHEN** a video was marked watched four calendar days ago
- **THEN** its card says "Watched 4 days ago"

### Requirement: Each moment shows its time and its line
Under its video, each matching line SHALL show its start time, such as "03:12", or "1:02:03" from an hour on, and its whole text, with the words that matched highlighted. A screen reader SHALL hear a moment as its time in words, then its text, such as "3 minutes 12 seconds. For most of history, the only reading light worth trusting came from the sky."

#### Scenario: A highlighted word
- **WHEN** a search for "light" matches "Pale plaster walls threw the light back down onto the desks." at 18:24
- **THEN** the moment shows "18:24" and the line, with "light" highlighted

#### Scenario: A word that matched by its start
- **WHEN** a search for "light" matches "The lighthouse threw its light far"
- **THEN** both "lighthouse" and "light" are highlighted

### Requirement: No moments found says so
When a search finds no line, Search subtitles SHALL show the subtitles glyph, "No moments found", then "None of your 24 watched videos mention “lighthouse”. This search only covers videos you've watched." with the number of watched videos with saved subtitles and the trimmed query, and a "Search YouTube instead" button. With none, it SHALL say "None of your watched videos have saved subtitles yet. This search only covers videos you've watched."

#### Scenario: A word no video holds
- **WHEN** 24 watched videos have saved subtitles and none holds "lighthouse"
- **THEN** the screen shows "No moments found", "None of your 24 watched videos mention “lighthouse”. This search only covers videos you've watched." and "Search YouTube instead"

#### Scenario: One video
- **WHEN** 1 watched video has saved subtitles and it doesn't hold "lighthouse"
- **THEN** the screen says "Your watched video doesn't mention “lighthouse”. This search only covers videos you've watched."

#### Scenario: Searching YouTube instead
- **WHEN** the screen shows "No moments found" for "lighthouse" and the user taps "Search YouTube instead"
- **THEN** Search YouTube opens with "lighthouse" in its field, and nothing is sent to YouTube until the user sends the search

### Requirement: No moments found without a number
When the number of watched videos with saved subtitles can't be read, "No moments found" SHALL leave the number out, and SHALL still offer "Search YouTube instead".

#### Scenario: A number that can't be read
- **WHEN** the read of which watched videos have saved subtitles fails, and a search for "lighthouse" finds nothing
- **THEN** the screen says "None of your watched videos mention “lighthouse”. This search only covers videos you've watched." and "Search YouTube instead"

### Requirement: Search subtitles says when it can't search
When a search fails because the phone's database can't be read, Search subtitles SHALL show the error glyph, "Your subtitles can't be searched" and "Dewfall couldn't read what it keeps on this phone. Restarting the app may help.", and SHALL NOT crash. The next change of the field's text SHALL search again.

#### Scenario: A database that can't be read
- **WHEN** the user types "light" and the search fails
- **THEN** the screen says "Your subtitles can't be searched", the app stays open, and typing on searches again

### Requirement: Tapping a video's part of a card opens it
Tapping the video's part of a card SHALL open that video's video screen, as a row in any other list does, with Search subtitles underneath, so going back shows its query and results as they were. A moment SHALL do nothing when tapped, and its time SHALL show no play glyph, until opening at a moment is added. Tapping twice while a screen opens SHALL NOT open it twice.

#### Scenario: Opening a video
- **WHEN** results show and the user taps a card's title
- **THEN** the video's video screen opens, and going back shows the same query and results

#### Scenario: Tapping a moment
- **WHEN** results show and the user taps a moment
- **THEN** nothing opens

### Requirement: Search subtitles' back arrow returns to where it opened from
The back arrow, heard as "Back", and the back gesture SHALL return to the screen under the sheet that opened Search subtitles: the inbox, the Channels screen or the Downloads screen. Tapping the back arrow twice SHALL return to that screen and go no further.

#### Scenario: Going back to the inbox
- **WHEN** the user opened Search subtitles from the inbox and taps the back arrow
- **THEN** the inbox shows, and opening Search subtitles again shows an empty field

### Requirement: Results follow which videos the search covers
While Search subtitles shows results, it SHALL search again when a video joins or leaves the search, so a video marked watched or unwatched, or whose subtitles are saved or deleted, shows up or leaves.

#### Scenario: Marked unwatched on the video screen
- **WHEN** results show a video, the user opens it, taps "Watched" to mark it unwatched, and goes back
- **THEN** the results no longer show that video

### Requirement: Search subtitles keeps its state
A configuration change SHALL keep the field's text and the results, and SHALL NOT search again. After the system ends the app's process in the background, the screen SHALL come back with the field's text and search again, because the search reads only the phone.

#### Scenario: A theme change with results
- **WHEN** results for "light" show and the theme changes
- **THEN** the field holds "light" and the same results show

#### Scenario: Coming back after process death
- **WHEN** the system ended the app's process while results for "light" showed, and the user returns
- **THEN** the field holds "light" and the results for "light" show

### Requirement: Search subtitles fits any window and reads at any size
On a phone the screen SHALL stay in portrait. In a wider window it SHALL keep its content in one centered column of readable width. It SHALL draw edge to edge, with no text or control under the system bars or a display cutout, and its text SHALL grow with the font size without being cut off.

#### Scenario: The largest font
- **WHEN** results show and the font size is at its largest
- **THEN** every title, line and time shows whole, and the list scrolls

#### Scenario: A tablet in landscape
- **WHEN** results show on a tablet in landscape
- **THEN** the cards sit in one centered column no wider than the readable width

### Requirement: Search subtitles keeps the query on the phone
Search subtitles SHALL send no request apart from the thumbnails of its cards, as the list-images spec says, and none that holds the query or a line's text. The app SHALL NOT log the query, its words, a line's text, or a video's ID or details. The only copies kept outside the screen SHALL be the field's text and the ID of a video opened from it, in the state Android saves before ending the process, and the starting text it gives Search YouTube.

#### Scenario: Searching offline
- **WHEN** the phone has no connection and the user searches for "light"
- **THEN** the results show, finished downloads' cards with their saved thumbnails and the others with the plain box, and no request leaves the phone

#### Scenario: Thumbnails online
- **WHEN** the phone has a connection and the user searches for "light"
- **THEN** the only requests that leave the phone are for the thumbnails of cards whose images aren't saved or cached, and none holds "light" or a line's text

#### Scenario: Logs after a search
- **WHEN** the user searches for "starlight" and opens a result
- **THEN** no log line holds the query, a line's text, a video's ID or its details

### Requirement: Video rows mark searchable subtitles
A video row in the inbox, on a channel page, on the Downloads screen and in Search YouTube's results SHALL start its meta line with a "CC" badge, which a screen reader SHALL hear as "Searchable subtitles", while the phone keeps that video's saved subtitles, whether or not it is marked watched. The badge means the subtitles are saved; Search subtitles covers them once the video is marked watched. The badge SHALL come and go at once when they are saved or deleted.

#### Scenario: A downloaded video with subtitles
- **WHEN** an overnight download saved a video's subtitles and the video shows in the inbox
- **THEN** its row shows "CC" before its time

#### Scenario: Marked before it is watched
- **WHEN** a downloaded video's row shows "CC", the video isn't marked watched, and the user searches for a word in its subtitles
- **THEN** Search subtitles doesn't find it, and finds it once the video is marked watched

#### Scenario: A video without subtitles
- **WHEN** YouTube had no subtitles for a downloaded video
- **THEN** its row shows no "CC"

#### Scenario: Subtitles deleted
- **WHEN** "Keep subtitles for" deletes a video's saved subtitles while its row shows on the Downloads screen
- **THEN** the row's "CC" goes away

## MODIFIED Requirements

### Requirement: Saved subtitles stay private
Saved subtitles and the video details kept with them SHALL stay in the app's own database on the phone, which no backup to Google Drive or transfer to a new phone copies. The app SHALL NOT log their text, the video's ID or details, the track's language or its link, and SHALL send none of them anywhere, apart from the image requests to YouTube's image hosts, from the thumbnail links saved with them, that the list-images spec allows for Search subtitles' cards. Its requests for subtitles SHALL go to YouTube only, through the YouTube layer.

#### Scenario: Logs after a save
- **WHEN** Dewfall saves a video's subtitles and another save fails
- **THEN** the app's log lines name only the outcome and counts, never a line's text, an ID, a title, a language or a link

### Requirement: Searching saved subtitles stays on the phone
A search SHALL read only the phone's database, SHALL send no request itself and SHALL work without a connection. The app SHALL NOT log a query, its words or its results. The app SHALL send no query, word or line's text anywhere, and nothing else of a result, apart from the image requests to YouTube's image hosts, from the thumbnail links saved with the results, that the list-images spec allows for Search subtitles' cards.

#### Scenario: Offline
- **WHEN** the phone has no connection and the user searches for a word in a watched video's saved subtitles
- **THEN** the search finds its lines, and no request leaves the phone

#### Scenario: Logs after a search
- **WHEN** the user searches for "starlight"
- **THEN** no log line holds the query, its words, a line's text, a video's ID or its details
