## ADDED Requirements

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

## MODIFIED Requirements

### Requirement: Saved subtitles stay out of the export file
An export SHALL NOT write saved subtitles or the details saved with them to the file, and an import SHALL NOT fetch subtitles for the videos it marks watched.

#### Scenario: Exporting with saved subtitles
- **WHEN** the user exports their data while 40 videos have saved subtitles
- **THEN** the file holds no subtitle text, no subtitle's video details and no record of which videos have saved subtitles
