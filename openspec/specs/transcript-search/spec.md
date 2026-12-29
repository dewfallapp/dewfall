# transcript-search Specification

## Purpose
Searching saved subtitles: Dewfall keeps the subtitles of the videos the user watches or downloads on the phone, so the user can search for what was said and find the moment, with or without a connection. ADR 0004 names this area.

## Requirements

### Requirement: Dewfall saves a video's subtitles when it is marked watched
When a video is marked watched, by playback near its end or by the user's "Mark as watched", as the player spec's "A video counts as watched near its end" and "The video screen marks a video watched or unwatched" define it, Dewfall SHALL save the video's subtitles, unless they are already saved. It SHALL do so whether the video streams or plays from its download. Restoring watch states from an export file SHALL NOT count as marking them.

#### Scenario: A streamed video plays past 90 percent
- **WHEN** a 60-minute video that streams plays past 54 minutes, and its subtitles aren't saved
- **THEN** Dewfall saves its subtitles

#### Scenario: The user marks a video watched
- **WHEN** the user taps "Mark as watched" on a video whose subtitles aren't saved
- **THEN** Dewfall saves its subtitles

#### Scenario: Subtitles already saved
- **WHEN** a video whose subtitles are saved is marked watched again
- **THEN** Dewfall sends no request for its subtitles

#### Scenario: An import marks videos watched
- **WHEN** the user imports an export file that marks 300 videos watched
- **THEN** Dewfall sends no request for their subtitles

### Requirement: Dewfall saves a video's subtitles when its download finishes
When a download finishes, the user's or the app's own, Dewfall SHALL save the video's subtitles before the run goes on to its next download, unless they are already saved. A save that fails or is stopped SHALL NOT change the download, which stays finished.

#### Scenario: A tapped download finishes
- **WHEN** a download the user tapped finishes, and the video's subtitles aren't saved
- **THEN** Dewfall saves its subtitles, and the download shows as finished

#### Scenario: An overnight download finishes
- **WHEN** one of the app's own downloads finishes during the overnight work
- **THEN** Dewfall saves the video's subtitles before the next download starts

#### Scenario: The save fails after a download
- **WHEN** a download finishes and YouTube can't be reached for its subtitles
- **THEN** the download stays finished, and the save waits for a try again

### Requirement: Dewfall saves one track, picked in a fixed order
Of the tracks the YouTube layer lists, which are never machine translations, Dewfall SHALL save one: the first that fits in this order. First, a written track in the spoken language, which is the language of the first auto-generated track. Then a written track in one of the phone's languages, in the order the phone lists them. Then the first auto-generated track. Then the first written track in YouTube's order.

#### Scenario: A written track in the spoken language
- **WHEN** a video lists a written English track, a written German track and an auto-generated English track, and the phone is set to German
- **THEN** Dewfall saves the written English track

#### Scenario: A written track in the phone's language only
- **WHEN** a video lists a written English track and an auto-generated Japanese track, and the phone is set to English (United Kingdom)
- **THEN** Dewfall saves the written English track

#### Scenario: Only an auto-generated track
- **WHEN** a video lists only an auto-generated French track, and the phone is set to English
- **THEN** Dewfall saves the auto-generated French track

#### Scenario: Written tracks in other languages, and no auto-generated track
- **WHEN** a video lists a written Spanish track, then a written Italian track, and no auto-generated track, and the phone is set to English
- **THEN** Dewfall saves the written Spanish track

#### Scenario: A video with AI-dubbed audio
- **WHEN** a video has an auto-generated English track from its own speech, and YouTube also has auto-generated tracks in 20 other languages made from its dubbed audio
- **THEN** Dewfall saves the auto-generated English track, unless a written track fits first

### Requirement: Track languages match by their main part
When Dewfall compares a track's language with the spoken language or a phone language, two languages SHALL match when their main language parts match, so en-US matches en and en-GB. Among tracks that fit equally, the first in YouTube's order SHALL win.

#### Scenario: A regional phone language
- **WHEN** a video lists a written en-US track and a written en track, and no auto-generated track, and the phone is set to English (United Kingdom)
- **THEN** Dewfall saves the written en-US track, the first in YouTube's order

### Requirement: Saved subtitles keep every line with its times
For the track it saves, Dewfall SHALL keep every line, with its start and end times from the start of the video and its text, as the YouTube layer gives them, overlapping lines and sound labels such as [Music] included. It SHALL also keep the track's language, whether it was auto-generated, and when it was saved. Saving a video's subtitles SHALL keep all of its lines or none of them.

#### Scenario: Lines with their times
- **WHEN** Dewfall saves a track whose line "Hold the straightedge against the light" starts at 7 minutes 48 seconds and ends at 7 minutes 52.5 seconds
- **THEN** that line is kept with those two times

#### Scenario: The app ends during a save
- **WHEN** the app's process ends while Dewfall writes a video's lines
- **THEN** the phone keeps either all of the video's lines or none of them

### Requirement: Saved subtitles keep the video's details
With a video's saved subtitles, Dewfall SHALL keep the video's title, channel ID and name, length and thumbnail links, from the video's download or saved inbox entry, or, when the phone has neither, from YouTube's details of the video.

#### Scenario: A video streamed from a search
- **WHEN** the user watches a video found with Search YouTube, from a channel they don't subscribe to, without downloading it
- **THEN** its saved subtitles keep the video's title, channel, length and thumbnail links

### Requirement: A video without subtitles is checked again when it is marked watched
When YouTube lists no track for a video, or the saved track has no line, Dewfall SHALL record that the video has no subtitles and SHALL NOT try again by itself. When YouTube says the video is private, removed or never existed, age-restricted, not available in the country, only for members or paid, or that its channel closed, Dewfall SHALL record it as unavailable and SHALL NOT try again by itself. Either video SHALL be tried again when it is marked watched again or its download finishes again.

#### Scenario: No subtitles at download, then watched
- **WHEN** an overnight download finds no track for a video, and the user marks it watched two days later
- **THEN** Dewfall asks YouTube for its tracks again

#### Scenario: A private video
- **WHEN** Dewfall tries to save the subtitles of a video that YouTube now says is private
- **THEN** it records the video as unavailable, and the overnight work doesn't try it again

### Requirement: A save that fails tries again in the overnight work
When a save fails for any other reason, such as no connection, YouTube's bot check, an answer the YouTube layer can't read, or a problem on the phone, Dewfall SHALL keep the save waiting. A save SHALL be recorded as waiting before its first try, so a save cut off by the app's end waits too. Each overnight run, after its downloads, SHALL try the waiting saves again, the one tried longest ago first, until each has had 6 tries in all, counting the first.

#### Scenario: Watched on a train without signal
- **WHEN** the user marks a downloaded video watched while the phone is offline, and its subtitles aren't saved
- **THEN** the save waits, and the next overnight run saves them

#### Scenario: Tries run out
- **WHEN** a waiting save has failed 6 times in all
- **THEN** the overnight work doesn't try it again

#### Scenario: The app ends before the first try
- **WHEN** the app's process ends right after a video is marked watched, before its subtitles are fetched
- **THEN** the next overnight run saves them

### Requirement: A new watch mark or download starts a waiting save's count again
A waiting save of a video that is marked watched again, or whose download finishes again, SHALL be tried at once, and its count of tries SHALL start again. Tries of the same video that were already running or waiting when the count started again MAY still count against the new count, once each.

#### Scenario: Watched again after tries ran out
- **WHEN** a save failed 6 times, and the user marks the video watched again while online
- **THEN** Dewfall tries it at once, and if that fails it has 5 more overnight tries

#### Scenario: A try was already running
- **WHEN** a try of a waiting save is running, the user marks the video watched again, and both that try and the new one fail
- **THEN** the save has at least 4 more overnight tries

### Requirement: The overnight tries stop at a failure that isn't about the video
An overnight run SHALL stop trying waiting saves at the first failure that isn't about the video itself: no connection, YouTube's bot check, or an answer the YouTube layer can't read. A failure about the video, such as a private video, SHALL NOT stop it.

#### Scenario: YouTube blocks the overnight tries
- **WHEN** the overnight run tries 4 waiting saves and YouTube's bot check answers the first
- **THEN** the run tries none of the other 3, and they wait for the next run

#### Scenario: One video became private
- **WHEN** the overnight run tries 3 waiting saves and the first video is now private
- **THEN** it records that video as unavailable and tries the other 2

### Requirement: Saving on watch may use mobile data
The save on watch SHALL run right away, on whatever connection the phone has, mobile data included, charging or not, because it follows the user's own watching. The save after a download the user tapped SHALL run on that download's connection. The save after one of the app's own downloads, and every try again, SHALL run only in the overnight work, on its conditions: while the phone charges on an unmetered network.

#### Scenario: Watched on mobile data
- **WHEN** a streamed video is marked watched while the phone uses mobile data
- **THEN** Dewfall fetches its subtitles on mobile data

#### Scenario: A waiting save while on mobile data
- **WHEN** a save waits, and the phone uses mobile data and isn't charging
- **THEN** Dewfall doesn't try it again until the overnight work runs

### Requirement: Deleting a download keeps its subtitles
Deleting a download, by cleanup or by the user, and unsubscribing from a channel SHALL keep the saved subtitles of its videos.

#### Scenario: Cleanup deletes a watched video
- **WHEN** cleanup deletes the download of a watched video the next night
- **THEN** its saved subtitles stay on the phone

#### Scenario: The user removes a download
- **WHEN** the user removes a finished download on the Downloads screen
- **THEN** its saved subtitles stay on the phone

### Requirement: Saved subtitles stay out of the export file
An export SHALL NOT write saved subtitles or the details saved with them to the file, and an import SHALL NOT fetch subtitles for the videos it marks watched.

#### Scenario: Exporting with saved subtitles
- **WHEN** the user exports their data while 40 videos have saved subtitles
- **THEN** the file holds no subtitle text, no subtitle's video details and no record of which videos have saved subtitles

### Requirement: Saved subtitles stay private
Saved subtitles and the video details kept with them SHALL stay in the app's own database on the phone, which no backup to Google Drive or transfer to a new phone copies. The app SHALL NOT log their text, the video's ID or details, the track's language or its link, and SHALL send none of them anywhere, apart from the image requests to YouTube's image hosts, from the thumbnail links saved with them, that the list-images spec allows for Search subtitles' cards. Its requests for subtitles SHALL go to YouTube only, through the YouTube layer.

#### Scenario: Logs after a save
- **WHEN** Dewfall saves a video's subtitles and another save fails
- **THEN** the app's log lines name only the outcome and counts, never a line's text, an ID, a title, a language or a link

### Requirement: Saved subtitles are kept for the chosen time
When "Keep subtitles for" is "3 months", "6 months" or "1 year", each overnight run SHALL delete the saved subtitles of every video saved more than 90, 180 or 365 days before the run started: all of the video's lines and the details kept with them, in one step, so a search no longer finds them. Under "Forever" it SHALL delete none. A video's age SHALL count from when its subtitles were saved.

#### Scenario: Older than 3 months
- **WHEN** "3 months" is chosen, and the overnight run starts 100 days after a video's subtitles were saved
- **THEN** the run deletes the video's lines and details, and a search no longer finds its words

#### Scenario: Not yet older
- **WHEN** "3 months" is chosen, and the overnight run starts 80 days after a video's subtitles were saved
- **THEN** the video's subtitles stay

#### Scenario: Forever
- **WHEN** "Forever" is chosen, and a video's subtitles were saved 3 years ago
- **THEN** the overnight run deletes nothing

#### Scenario: Watched again before its time ran out
- **WHEN** "3 months" is chosen, a video's subtitles were saved 100 days ago, and the user watched it again last week
- **THEN** the overnight run deletes its subtitles, because their age counts from their save

#### Scenario: A download still on the phone
- **WHEN** "6 months" is chosen, and a kept video's download is on the phone, and its subtitles were saved 200 days ago
- **THEN** the overnight run deletes its subtitles, and the download stays

### Requirement: Records of videos without subtitles follow the chosen time
A record that a video has no subtitles, or is unavailable, SHALL be deleted in the same run as saved subtitles are, once its last try ended before the same cutoff. A save that waits for a try SHALL stay, however old. A waiting save whose 6 tries ran out SHALL be deleted once its last try ended before the cutoff.

#### Scenario: An old video without subtitles
- **WHEN** "3 months" is chosen, and Dewfall found 100 days ago that a video has no subtitles
- **THEN** the overnight run deletes that record

#### Scenario: A save that still waits
- **WHEN** "3 months" is chosen, and a save that has had 2 tries waits, its last try 100 days ago
- **THEN** the overnight run keeps it, for the next run that tries waiting saves

#### Scenario: A save whose tries ran out
- **WHEN** "3 months" is chosen, and a save failed 6 times, the last time 100 days ago
- **THEN** the overnight run deletes it

### Requirement: A video whose subtitles were deleted is saved again when watched
A video whose saved subtitles or record were deleted for their age SHALL count as a video whose subtitles aren't saved. Marking it watched, or a finished download of it, SHALL save its subtitles again, with a new time of saving. Nothing else SHALL fetch them again.

#### Scenario: Watched again after the deletion
- **WHEN** a video's subtitles were deleted for their age, and the user plays it past 90 percent
- **THEN** Dewfall saves its subtitles again, and their age counts from this save

#### Scenario: No fetch by itself
- **WHEN** the overnight run deletes 30 videos' subtitles
- **THEN** Dewfall sends no request for any of them

### Requirement: Old subtitles are deleted only when the choice can be read
The overnight run SHALL delete no subtitles while the settings can't be read, or while the stored choice is none of the four, and SHALL follow the choice in a later run once it can be read. A damaged settings file that the phone replaces with the defaults SHALL count as "Forever".

#### Scenario: The settings can't be read
- **WHEN** "3 months" is chosen, and the phone can't read the settings while the overnight work runs
- **THEN** that run deletes no subtitles, and a later run deletes what is older than 3 months once the settings can be read

### Requirement: Deleting old subtitles stays on the phone
Deleting old subtitles SHALL send nothing anywhere. The app's log SHALL hold no video ID, title, time or choice of the deletion. It MAY say how many videos' subtitles a run deleted, and that the deletion failed.

#### Scenario: Deleting offline
- **WHEN** the overnight run deletes old subtitles while the phone has no connection
- **THEN** no request leaves the phone, and the log names no video, time or choice

### Requirement: A search covers the saved subtitles of watched videos
A search of saved subtitles SHALL look only at the lines of videos whose subtitles are saved and that are marked watched now. A video SHALL join the search when it is marked watched and leave it when it is marked unwatched, while its subtitles stay saved.

#### Scenario: Downloaded but not watched
- **WHEN** an overnight download saved a video's subtitles, the user hasn't watched it, and the user searches for a word in one of its lines
- **THEN** the search doesn't find that line

#### Scenario: Marked watched later
- **WHEN** the user marks that video watched and searches for the same word
- **THEN** the search finds the line

#### Scenario: Marked unwatched
- **WHEN** the user marks a watched video unwatched and searches for a word in one of its lines
- **THEN** the search doesn't find that line, and the video's subtitles stay saved

### Requirement: A search finds the lines that hold every word of the query
A search SHALL find each saved line that holds every word of the query, in any order. The words SHALL match within one line, never across two lines. Case SHALL NOT matter for the capital and small letters that Unicode 6.1 paired, and neither SHALL a single accent on a Latin letter.

#### Scenario: Two words in any order
- **WHEN** a saved line reads "Hold the straightedge against the light" and the user searches for "light straightedge"
- **THEN** the search finds that line

#### Scenario: One word is missing
- **WHEN** a saved line reads "Hold the straightedge against the light" and the user searches for "light lamp"
- **THEN** the search doesn't find that line

#### Scenario: Words on two lines
- **WHEN** one saved line ends with "reading" and the next starts with "light", and the user searches for "reading light"
- **THEN** the search finds neither line

#### Scenario: Case and accents
- **WHEN** a saved line reads "The Café opened at dawn" and the user searches for "cafe"
- **THEN** the search finds that line

### Requirement: Each word of a query matches the start of a word
The last part of each word of a query, as "A query is plain words" splits it, SHALL match any word of a line that starts with it when it has two or more letters or digits. A last part of one letter or digit, and every part before the last, SHALL match only that whole word.

#### Scenario: A longer word in the line
- **WHEN** saved lines read "the light came from above", "two lights" and "the lighthouse keeper", and the user searches for "light"
- **THEN** the search finds all three lines

#### Scenario: The start of a word only
- **WHEN** a saved line reads "a bright morning" and the user searches for "right"
- **THEN** the search doesn't find that line

#### Scenario: One letter
- **WHEN** saved lines read "plan a route" and "avoid the river", and the user searches for "a"
- **THEN** the search finds "plan a route" only

### Requirement: A query is plain words
A query SHALL hold plain words only. Quotes, minus signs, stars, brackets, other punctuation and words such as AND, OR, NOT and NEAR SHALL have no special meaning. White space SHALL separate words. Inside a word, letters, digits, marks and private-use characters SHALL make up its parts, and any other character SHALL separate two parts. Accents and vowel signs are marks. A line SHALL hold a word's parts in a row. Only the first 20 words of a query SHALL count.

#### Scenario: Words that look like operators
- **WHEN** a saved line reads "now or never" and the user searches for "now OR never"
- **THEN** the search finds that line, and the search doesn't fail

#### Scenario: Quotes and a minus sign
- **WHEN** a saved line reads "the lamp and the light" and the user searches for "\"lamp\" -light"
- **THEN** the search finds that line, as a search for "lamp light" does

#### Scenario: An apostrophe inside a word
- **WHEN** saved lines read "don't touch the glass" and "don touched a t-square", and the user searches for "don't"
- **THEN** the search finds "don't touch the glass" only

#### Scenario: A long query
- **WHEN** the user searches for 25 words, and a saved line holds the first 20 of them but not the last 5
- **THEN** the search finds that line

### Requirement: A query without a letter or digit finds nothing
A query that holds no letter or digit, such as an empty query, spaces or punctuation only, SHALL find no line.

#### Scenario: Punctuation only
- **WHEN** the user searches for "?! --"
- **THEN** the search finds no line, and doesn't fail

### Requirement: A line that holds only a sound label is never a result
A saved line whose whole text is one sound label in square brackets, such as "[Music]" or "[Applause]", SHALL NOT be a result. A label inside a longer line SHALL be searched like any other word.

#### Scenario: A label alone
- **WHEN** a saved line reads "[Music]" and the user searches for "music"
- **THEN** the search doesn't find that line

#### Scenario: A label inside a line
- **WHEN** a saved line reads "[Music] Welcome back to the workshop" and the user searches for "music"
- **THEN** the search finds that line

### Requirement: Results come by video, newest watched first
A search's results SHALL be grouped by video. The videos marked watched most recently SHALL come first, and each video's matching lines SHALL come in the order of their start.

#### Scenario: Two videos
- **WHEN** the user searches for "light", which a video watched last week matches at 41:05 and 03:12 and a video watched today matches at 07:48
- **THEN** the results show today's video with its line at 07:48 first, then last week's video with its lines at 03:12 and 41:05

#### Scenario: Saved long ago, watched today
- **WHEN** a video downloaded two weeks ago, with its subtitles saved then, is watched today, another video was saved and watched yesterday, and both match a search
- **THEN** the video watched today comes first

### Requirement: A search returns at most 500 lines
A search SHALL return at most 500 matching lines in all, and SHALL say whether more lines matched. When more matched, the 500 lines SHALL be those of the videos whose subtitles were saved most recently, and of the video that the cap cuts, its latest moments.

#### Scenario: Too many lines
- **WHEN** 800 saved lines of watched videos match a search
- **THEN** the search returns 500 lines and says that more lines matched

#### Scenario: Which lines the cap keeps
- **WHEN** 800 lines match, 300 of a video saved today and 500 of a video saved last month
- **THEN** the search returns the 300 lines of today's video and the latest 200 of last month's by their start, and says that more lines matched

### Requirement: A result holds the video, the line and where the words matched
For each video, a result SHALL hold the video's ID, the details saved with its subtitles and when it was marked watched. For each matching line it SHALL hold the line's ID among the saved lines, its start and end times, its whole text, and where in the text each matched word is, from the word's first character to its last.

#### Scenario: Where the words matched
- **WHEN** the user searches for "light" and a saved line reads "The lighthouse threw its light far"
- **THEN** the result holds that line with the places of "lighthouse" and "light"

### Requirement: The search follows saves and deletes at once
A search SHALL find a video's lines as soon as they are saved, and SHALL stop finding lines as soon as they are replaced or deleted, whatever deletes them, the video's whole saved subtitles included.

#### Scenario: Subtitles deleted
- **WHEN** a watched video's saved subtitles are deleted, and the user searches for a word that only its lines held
- **THEN** the search finds no line

#### Scenario: Lines replaced
- **WHEN** a video's saved lines are replaced by new ones, and the user searches for a word that only the old lines held
- **THEN** the search finds no line of that video

### Requirement: Searching saved subtitles stays on the phone
A search SHALL read only the phone's database, SHALL send no request itself and SHALL work without a connection. The app SHALL NOT log a query, its words or its results. The app SHALL send no query, word or line's text anywhere, and nothing else of a result, apart from the image requests to YouTube's image hosts, from the thumbnail links saved with the results, that the list-images spec allows for Search subtitles' cards.

#### Scenario: Offline
- **WHEN** the phone has no connection and the user searches for a word in a watched video's saved subtitles
- **THEN** the search finds its lines, and no request leaves the phone

#### Scenario: Logs after a search
- **WHEN** the user searches for "starlight"
- **THEN** no log line holds the query, its words, a line's text, a video's ID or its details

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
Under its video, each matching line SHALL show its start time, such as "03:12", or "1:02:03" from an hour on, after a play glyph in the same chip, and its whole text, with the words that matched highlighted. A screen reader SHALL hear a moment as one button: its time in words, then its text, such as "3 minutes 12 seconds. For most of history, the only reading light worth trusting came from the sky.", with the action "Play from here". The glyph SHALL add nothing to what it hears.

#### Scenario: A highlighted word
- **WHEN** a search for "light" matches "Pale plaster walls threw the light back down onto the desks." at 18:24
- **THEN** the moment shows the play glyph and "18:24", and the line, with "light" highlighted

#### Scenario: A word that matched by its start
- **WHEN** a search for "light" matches "The lighthouse threw its light far"
- **THEN** both "lighthouse" and "light" are highlighted

#### Scenario: A screen reader
- **WHEN** a screen reader reads the moment at 3:12
- **THEN** it hears "3 minutes 12 seconds", then the line, that it is a button, and the action "Play from here", and nothing for the glyph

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
Tapping the video's part of a card SHALL open that video's video screen, as a row in any other list does, with Search subtitles underneath, so going back shows its query and results as they were. Tapping twice while a screen opens SHALL NOT open it twice.

#### Scenario: Opening a video
- **WHEN** results show and the user taps a card's title
- **THEN** the video's video screen opens, the video starts from its saved position, as from any other list, and going back shows the same query and results

#### Scenario: Tapping a moment
- **WHEN** results show and the user taps a moment
- **THEN** the video opens at that moment, as "Tapping a moment opens the video at its time" says, not from its saved position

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
Search subtitles SHALL send no request apart from the thumbnails of its cards, as the list-images spec says, and none that holds the query or a line's text. The app SHALL NOT log the query, its words, a line's text, a moment's time, or a video's ID or details. The only copies kept outside the screen SHALL be the field's text, the ID of a video opened from it with the time of the moment it opened at, and what "The saved subtitles screen keeps its text on the phone" lists, in the state Android saves before ending the process, and the starting text it gives Search YouTube.

#### Scenario: Searching offline
- **WHEN** the phone has no connection and the user searches for "light"
- **THEN** the results show, finished downloads' cards with their saved thumbnails and the others with the plain box, and no request leaves the phone

#### Scenario: Thumbnails online
- **WHEN** the phone has a connection and the user searches for "light"
- **THEN** the only requests that leave the phone are for the thumbnails of cards whose images aren't saved or cached, and none holds "light" or a line's text

#### Scenario: Logs after a search
- **WHEN** the user searches for "starlight" and opens a result
- **THEN** no log line holds the query, a line's text, a moment's time, a video's ID or its details

#### Scenario: Opening a moment
- **WHEN** the phone has confirmed internet access, and the user opens the moment at 12:30 of a video that isn't downloaded
- **THEN** the video screen's requests are those of opening any video that streams, and none holds the query or a line's text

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

### Requirement: Tapping a moment opens the video at its time
Tapping a moment SHALL open its video's video screen, unless "Offline, a moment opens the saved subtitles around it" says otherwise, with Search subtitles underneath, and start the video exactly at the line's start time, as the player spec's "Opening a video at a moment" says: from its downloaded files when its download is done and they match it, and by streaming otherwise. Going back SHALL show the same query and results. Tapping twice while the screen opens SHALL open one screen.

#### Scenario: A downloaded video
- **WHEN** results show the line at 18:24 of a video whose download is done and whose files match it, and the user taps that moment
- **THEN** the video screen opens, and the video plays from its files from 18:24

#### Scenario: A video that isn't downloaded
- **WHEN** the phone has confirmed internet access, results show the line at 12:30 of a video that isn't downloaded, and the user taps that moment
- **THEN** the video screen opens, and the video streams from 12:30

#### Scenario: Going back
- **WHEN** the user opened a moment from results for "light" and goes back
- **THEN** Search subtitles shows "light" and the same results

#### Scenario: Two taps
- **WHEN** the phone has confirmed internet access, and the user taps a moment twice quickly, or taps a moment and then another
- **THEN** one video screen opens, for the first tap's moment

### Requirement: Offline, a moment opens the saved subtitles around it
When the user taps a moment, the phone has no confirmed internet access, and the video can't play from its downloaded files, Search subtitles SHALL open the saved subtitles screen for that moment, with Search subtitles underneath, instead of the video screen. The phone has confirmed internet access while Android reports that its current network reached the internet. The app SHALL ask Android at the tap and SHALL send no request to find out. Downloaded files count as the player spec's "A downloaded video plays from the phone" counts them; files that can't be checked SHALL count as not there. Whether the mini player holds the video SHALL NOT matter, and its playback SHALL go on as it was. Tapping twice while a screen opens SHALL open one screen, for the first tap's moment.

#### Scenario: Offline, not downloaded
- **WHEN** the phone has no network, and the user taps the line at 12:30 of a video that isn't downloaded
- **THEN** the saved subtitles around 12:30 show, no video screen opens, and no request leaves the phone

#### Scenario: Offline, downloaded
- **WHEN** the phone has no network, and the user taps a moment of a video whose download is done and whose files match it
- **THEN** the video screen opens and plays from its files from the moment

#### Scenario: Offline, with files that are gone
- **WHEN** the phone has no network, and the user taps a moment of a video whose download is done but one of whose files is missing
- **THEN** the saved subtitles around the moment show

#### Scenario: Wi-Fi without internet
- **WHEN** the phone is on a Wi-Fi network that Android says has no internet access, and the user taps a moment of a video that isn't downloaded
- **THEN** the saved subtitles around the moment show, with "Play from" and the moment's time

#### Scenario: The same video in the mini player
- **WHEN** the mini player holds a streamed video, the phone loses its network, and the user taps a moment of that video
- **THEN** the saved subtitles around the moment show, and the mini player's playback isn't moved or stopped

#### Scenario: Two taps offline
- **WHEN** the phone has no network, and the user taps a moment and then another before a screen opens
- **THEN** one saved subtitles screen opens, for the first tap's moment

### Requirement: A moment that YouTube can't play says why
When Android reports internet access and YouTube still can't be reached, a tapped moment of a video that can't play from its files SHALL open the video screen as for any other video that streams, which says once that YouTube can't be reached, with "Try again". "Try again" SHALL start from the moment.

#### Scenario: YouTube can't be reached
- **WHEN** Android reports internet access, YouTube can't be reached, and the user taps the line at 12:30 of a video that isn't downloaded
- **THEN** the video screen opens and says once that YouTube can't be reached, with "Try again"

#### Scenario: Trying again
- **WHEN** that screen shows, YouTube can be reached again, and the user taps "Try again"
- **THEN** the details load, and the video streams from 12:30

### Requirement: The saved subtitles screen shows the lines around the match
The screen SHALL show a back arrow heard as "Back", the title "Saved subtitles", the video's title, its channel, a "Watched" badge with when the video was marked watched, counted as Search subtitles' cards count it, such as "Orbit Hour, watched 4 days ago", and then the matching line with up to 3 saved lines before it and up to 3 after it, in the order of their start. Lines that start together SHALL keep the order they were saved in. Each line SHALL show its start time, written as in Search subtitles, and its whole text, a line that holds only a sound label included. The matching line SHALL stand out by its background, and the words that matched SHALL be highlighted as in Search subtitles. Saved details that are missing SHALL be left out, and a missing title SHALL show "Untitled video". A video no longer marked watched SHALL show no badge and no watched time. The lines SHALL NOT respond to taps.

#### Scenario: In the middle of a video
- **WHEN** a search for "light" opened the line at 12:30, and the video has many saved lines before and after it
- **THEN** the screen shows the 3 lines before it, the line at 12:30 with "light" highlighted, and the 3 lines after it

#### Scenario: Near the start
- **WHEN** the matching line is the video's second saved line
- **THEN** the screen shows the one line before it, the line, and the 3 after it, and nothing in the place of the missing lines

#### Scenario: The last line
- **WHEN** the matching line is the video's last saved line
- **THEN** the screen shows the 3 lines before it and the line

#### Scenario: Two lines that start together
- **WHEN** two saved lines start at 12:30 and the user opened the second
- **THEN** the first shows just before it, and the second stands out

#### Scenario: A sound label
- **WHEN** the line before the match reads "[Music]"
- **THEN** the screen shows it as one of the lines

### Requirement: The saved subtitles screen says why it shows and offers to play
While the phone has no network, the screen SHALL show "Offline" under its title, and a card with the wifi_off glyph and "You're offline and this video isn't on your phone, so here is what was said around 12:30.", with the moment's time. While the phone has a network, whether or not Android has confirmed its internet access, the card SHALL say "This video isn't on your phone, so here is what was said around 12:30.", with a "Play from 12:30" button, and "Offline" and the glyph SHALL NOT show. The screen SHALL follow the network while it shows, and SHALL never open the video by itself. The button SHALL open the video screen at the moment, as "Tapping a moment opens the video at its time" says, with the saved subtitles underneath. Tapping it twice SHALL open one screen.

#### Scenario: No network
- **WHEN** the saved subtitles around 12:30 show and the phone has no network
- **THEN** the screen says "Offline", the card says "You're offline and this video isn't on your phone, so here is what was said around 12:30.", and there is no "Play from 12:30"

#### Scenario: The network comes back
- **WHEN** that screen shows and the phone joins a network
- **THEN** the lines stay, "Offline" goes, the card says "This video isn't on your phone, so here is what was said around 12:30." and offers "Play from 12:30", and no video opens

#### Scenario: Playing from the moment
- **WHEN** the phone is online again and the user taps "Play from 12:30"
- **THEN** the video screen opens and the video streams from 12:30, and going back shows the saved subtitles

#### Scenario: The network goes away again
- **WHEN** the card offers "Play from 12:30" and the phone loses its network
- **THEN** the button goes, and the card says "You're offline" again

#### Scenario: A network that Android can't confirm
- **WHEN** the phone is on a network whose internet access Android couldn't confirm, though YouTube can be reached, and the user taps a moment and then "Play from 12:30"
- **THEN** the video streams from 12:30

### Requirement: Saved subtitles that are gone say so
When the matching line is no longer saved, whether it was deleted or replaced, before the screen opens or while it shows, the lines, the video's details and the card SHALL go at once, and the screen SHALL say "These subtitles are no longer on your phone" and "“Keep subtitles for” in Settings decides how long Dewfall keeps them." When the phone's database can't be read, it SHALL show the error glyph, "These subtitles can't be shown" and "Dewfall couldn't read what it keeps on this phone. Restarting the app may help.", and SHALL NOT crash. When the screen shows again after a read that failed, it SHALL read again. In both cases "Play from 12:30" SHALL still show while the phone has a network.

#### Scenario: Deleted while the screen shows
- **WHEN** the saved subtitles around 12:30 show and "Keep subtitles for" deletes that video's subtitles
- **THEN** the lines go, and the screen says "These subtitles are no longer on your phone"

#### Scenario: Replaced lines
- **WHEN** the video's saved lines were deleted and saved again, and the user comes back to a screen opened before that
- **THEN** the screen says "These subtitles are no longer on your phone" and never shows another line as the match

#### Scenario: The download goes
- **WHEN** the saved subtitles show and the video's unfinished download is removed
- **THEN** the lines stay, because deleting a download keeps its subtitles

#### Scenario: A database that can't be read
- **WHEN** the read of the lines fails
- **THEN** the screen says "These subtitles can't be shown", and the app stays open

### Requirement: The saved subtitles screen goes back to the results and keeps its state
The back arrow and the back gesture SHALL return to Search subtitles with the same query and results. Tapping the back arrow twice SHALL go no further. A configuration change SHALL keep the lines and the scroll position. After the system ends the app's process in the background, the screen SHALL come back with the same moment, reading its lines from the phone again, with the words that matched highlighted, and SHALL show what the network is then. It SHALL stay on this screen even when the phone is online by then.

#### Scenario: Going back
- **WHEN** the user opened the saved subtitles from the results for "light" and goes back
- **THEN** Search subtitles shows "light" and the same results

#### Scenario: Coming back after process death
- **WHEN** the system ended the app's process while the saved subtitles around 12:30 showed, and the user returns with the phone online
- **THEN** the same lines show, with the same words highlighted, and the card offers "Play from 12:30"

### Requirement: The saved subtitles screen reads at any size and in any language
On a phone the screen SHALL stay in portrait. In a wider window it SHALL keep its content in one centered column of readable width. It SHALL draw edge to edge, with no text or control under the system bars, a display cutout or the mini player. Its text SHALL grow with the font size without being cut off, and the screen SHALL scroll. A title or line in a language written right to left SHALL read right to left and start at the right side of its own space, with its time where every line has it. A screen reader SHALL hear the video's title as a heading, and each line as one item: its time in words, then its text, with "Matching line" first for the match. It SHALL announce the card when its words change, and hear the button as "Play from 12 minutes 30 seconds".

#### Scenario: The largest font
- **WHEN** the font size is at its largest
- **THEN** the card, the title and every line show whole, and the screen scrolls to the last line

#### Scenario: An Arabic line
- **WHEN** the saved line is in Arabic and ends with a full stop
- **THEN** the line starts at the right side of its space and its full stop is at its left end

#### Scenario: A screen reader
- **WHEN** a screen reader reads the match at 12:30 and the line after it at 12:47
- **THEN** it hears "Matching line. 12 minutes 30 seconds" and the match's text, then "12 minutes 47 seconds" and that line's text, and neither is a button

### Requirement: The saved subtitles screen keeps its text on the phone
Showing the saved subtitles SHALL send no request. The app SHALL NOT log a line, the video's ID or details, the moment's time, or whether a tap found the phone offline. The only copies kept outside the screen SHALL be the video's ID, the matching line's ID, the moment's time, and the places in the line where the words matched, as numbers, in the state Android saves before ending the process. That state SHALL hold no line's text and no title or channel name, and no part of the query beyond Search subtitles' own field.

#### Scenario: What is saved
- **WHEN** the system ends the app's process while the saved subtitles show
- **THEN** the state Android saved holds, for that screen, the video's ID, the line's ID, the time and the places as numbers, and no subtitle text

#### Scenario: Logs
- **WHEN** the user opens a moment offline, and the read of its lines fails
- **THEN** no log line holds a line's text, the video's ID or details, the time or the query
