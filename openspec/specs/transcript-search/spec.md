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
