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
Saved subtitles and the video details kept with them SHALL stay in the app's own database on the phone, which no backup to Google Drive or transfer to a new phone copies. The app SHALL NOT log their text, the video's ID or details, the track's language or its link, and SHALL send none of them anywhere. Its requests for subtitles SHALL go to YouTube only, through the YouTube layer.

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
A search SHALL read only the phone's database. It SHALL send no request and SHALL work without a connection. The app SHALL NOT log a query, its words or its results, and SHALL send none of them anywhere.

#### Scenario: Offline
- **WHEN** the phone has no connection and the user searches for a word in a watched video's saved subtitles
- **THEN** the search finds its lines, and no request leaves the phone

#### Scenario: Logs after a search
- **WHEN** the user searches for "starlight"
- **THEN** no log line holds the query, its words, a line's text, a video's ID or its details
