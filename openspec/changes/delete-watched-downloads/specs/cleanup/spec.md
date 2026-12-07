# Spec Delta

## ADDED Requirements

### Requirement: Cleanup deletes only finished downloads
Cleanup SHALL delete only downloads whose every file is on the phone, whether the user or the app started them. Deleting one SHALL remove its files, its saved thumbnail and its entry, as removing it on the Downloads screen does, and SHALL leave the video's watch state and its Keep mark as they were. The app SHALL never download a video that cleanup deleted again by itself.

#### Scenario: A watched download is deleted
- **WHEN** cleanup deletes the download of a watched video
- **THEN** the Downloads screen no longer lists it, its files are gone, the space on the Downloads screen's card drops by its size, and opening the video streams it with its saved position

#### Scenario: An unfinished download of a watched video
- **WHEN** a video is marked watched while its download waits, is paused or has failed
- **THEN** cleanup leaves that download as it is

#### Scenario: The next overnight check
- **WHEN** cleanup deleted the download of an unwatched video and the app's next overnight check runs
- **THEN** the app doesn't queue the video again

### Requirement: Watched videos are deleted the next night by default
While "Delete watched videos" is "The next night", the app's overnight work SHALL delete the finished download of a video in its first run that starts at least 12 hours after the video was marked watched. The time SHALL count from when the video was first marked watched; marking it unwatched and watched again SHALL count from the new mark.

#### Scenario: Watched in the afternoon
- **WHEN** the user finishes a downloaded video at 14:00, and the overnight work runs at 02:00
- **THEN** that run deletes the download

#### Scenario: Watched late in the evening
- **WHEN** the user finishes a downloaded video at 23:00, and the overnight work runs at 02:00 and again at 14:00 the next day
- **THEN** the 02:00 run keeps the download, and the 14:00 run deletes it

#### Scenario: Marked watched by hand
- **WHEN** the user marks a downloaded video watched on the video screen at 09:00, and the overnight work runs at 01:00
- **THEN** that run deletes the download

#### Scenario: Marked unwatched again
- **WHEN** a video was marked watched on Monday, marked unwatched on Tuesday, and the overnight work runs on Wednesday
- **THEN** the download stays

### Requirement: Watched videos can be deleted after a week
While "Delete watched videos" is "After a week", the app's overnight work SHALL delete the finished download of a video in its first run that starts at least 7 days after the video was marked watched.

#### Scenario: Six days after
- **WHEN** a video was marked watched 6 days ago and the overnight work runs
- **THEN** the download stays

#### Scenario: Seven days after
- **WHEN** a video was marked watched 7 days and 1 hour ago and the overnight work runs
- **THEN** that run deletes the download

### Requirement: Watched videos can be kept for good
While "Delete watched videos" is "Never", cleanup SHALL NOT delete a download because its video is watched.

#### Scenario: A month after
- **WHEN** "Delete watched videos" is "Never" and a video was marked watched a month ago
- **THEN** every overnight run keeps its download

### Requirement: Watched videos can be deleted right away
While "Delete watched videos" is "Right away", the app SHALL delete the finished download of a watched video as soon as the player doesn't hold the video, whether or not the overnight work runs and whether or not the phone charges. The player holds a video from when it opens until another video opens, the mini player is closed, or playback ends with the app. Choosing "Right away" SHALL delete every such download at once.

#### Scenario: Watching to the end
- **WHEN** "Delete watched videos" is "Right away" and a downloaded video plays past 90 percent
- **THEN** the download stays while the video plays, is paused, or shows in the mini player

#### Scenario: Closing the mini player
- **WHEN** "Delete watched videos" is "Right away", a downloaded video played past 90 percent shows in the mini player, and the user closes the mini player
- **THEN** the download is deleted

#### Scenario: Opening another video
- **WHEN** "Delete watched videos" is "Right away", a downloaded video played past 90 percent, and the user opens another video
- **THEN** the first video's download is deleted

#### Scenario: Marking watched by hand
- **WHEN** "Delete watched videos" is "Right away", the user marks a downloaded video watched on its video screen, goes back, and closes the mini player
- **THEN** the download stays until the mini player closes, and is then deleted

#### Scenario: Choosing Right away
- **WHEN** three downloaded videos are watched, one of them is in the mini player, and the user chooses "Right away"
- **THEN** the other two downloads are deleted at once, and the third once the player no longer holds it

#### Scenario: On mobile data, not charging
- **WHEN** "Delete watched videos" is "Right away", the phone is on mobile data and not charging, and a watched downloaded video leaves the player
- **THEN** the download is deleted, and no request leaves the phone

### Requirement: Unwatched videos can be cleared after two weeks
While "Clear unwatched videos after two weeks" is on, the app's overnight work SHALL delete the finished download of a video that isn't marked watched, when the download finished at least 14 days before the run and the video wasn't played, its position saved, or marked watched or unwatched in those 14 days. While it is off, cleanup SHALL NOT delete a download of an unwatched video.

#### Scenario: Never opened
- **WHEN** the switch is on, a download finished 15 days ago, and its video was never played
- **THEN** the next overnight run deletes it, and the video stays in the inbox and streams when tapped

#### Scenario: Opened last week
- **WHEN** the switch is on, a download finished 20 days ago, and its video was played for a minute 5 days ago
- **THEN** the download stays

#### Scenario: Downloaded last week
- **WHEN** the switch is on and a download of an unwatched video finished 10 days ago
- **THEN** the download stays

#### Scenario: The switch is off
- **WHEN** the switch is off and a download of an unwatched video finished 30 days ago
- **THEN** every overnight run keeps it

### Requirement: Cleanup never deletes a kept video
Cleanup SHALL NOT delete the download of a kept video, under any rule. It SHALL read whether a video is kept as it decides, so a video kept just before cleanup runs stays.

#### Scenario: A kept watched video
- **WHEN** a downloaded video is kept and marked watched, and "Delete watched videos" is "The next night"
- **THEN** every overnight run keeps its download

#### Scenario: A kept unwatched video
- **WHEN** "Clear unwatched videos after two weeks" is on, and a kept video's download finished 30 days ago and was never played
- **THEN** every overnight run keeps its download

#### Scenario: Clearing the mark
- **WHEN** a watched video's download was kept past its night, and the user clears its Keep mark
- **THEN** the next overnight run deletes it, or at once under "Right away" once the player doesn't hold it

### Requirement: Cleanup never deletes the video in the player
Cleanup SHALL NOT delete the download of the video that the player holds, under any rule, so playback never loses its file.

#### Scenario: Watching while the phone charges at night
- **WHEN** the user rewatches a video marked watched two days ago while the phone charges on Wi-Fi, and the overnight work runs
- **THEN** the download stays while the player holds the video, and a later run deletes it

### Requirement: Cleanup deletes nothing it can't check
Cleanup SHALL delete nothing while the settings, the Keep marks or the watch states can't be read, and SHALL try again in a later run. A damaged settings file that the phone replaces with the defaults SHALL count as the defaults.

#### Scenario: The settings can't be read
- **WHEN** the user chose "Never", and the phone can't read the settings while the overnight work runs
- **THEN** that run deletes no download, and the next run follows the user's choice once the settings can be read

#### Scenario: The database can't be read
- **WHEN** reading the downloads, the Keep marks or the watch states fails during cleanup
- **THEN** no download is deleted

### Requirement: Cleanup runs before the night's downloads
Every run of the app's overnight work SHALL run cleanup before it downloads, so the space that cleanup frees counts for that run's downloads under the storage limit. A cleanup that fails SHALL NOT stop the run's downloads.

#### Scenario: Room under the limit
- **WHEN** the downloads take 10 GB of a 10 GB limit, 2 GB of it watched videos whose night has come, and the overnight work runs
- **THEN** cleanup deletes the 2 GB first, and the app's own downloads then use that room

### Requirement: Cleanup stays private
Cleanup SHALL send nothing anywhere. The app's log SHALL hold no video ID, title, time or setting of cleanup, only how many downloads a run deleted.

#### Scenario: Cleanup offline
- **WHEN** cleanup deletes downloads while the phone has no connection
- **THEN** no request leaves the phone, and the log says only how many downloads went
