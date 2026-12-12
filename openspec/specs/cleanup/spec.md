# cleanup Specification

## Purpose
Keeps downloads from filling the phone by deleting watched videos, and unwatched ones after two weeks when the user turns that on, by the rules of ADR 0005 and the cleanup settings, while never deleting a video the user marked "keep" or the video the player holds. It holds the Keep mark, the deletion rules, when each runs, and what cleanup never deletes.

## Requirements

### Requirement: Dewfall remembers which videos are kept
Keeping a video SHALL save its ID and the time it was kept in the app's own database, for any video ID, whether or not the video is downloaded, its details are saved or its channel is subscribed. Keeping a kept video again SHALL keep the first time. Clearing the mark SHALL remove it. A video that was never kept, or whose mark was cleared, SHALL count as not kept.

#### Scenario: Keeping a video
- **WHEN** the user keeps a video
- **THEN** the video is kept, with the time it was kept

#### Scenario: Keeping it again
- **WHEN** a video was kept on Monday and is kept again on Wednesday
- **THEN** it stays kept since Monday

#### Scenario: Clearing the mark
- **WHEN** the user clears the mark of a kept video
- **THEN** the video is no longer kept

#### Scenario: Keeping again after clearing
- **WHEN** a video was kept on Monday, its mark was cleared on Tuesday, and it is kept again on Wednesday
- **THEN** it is kept since Wednesday

#### Scenario: A video that isn't downloaded
- **WHEN** the user keeps a video from Search YouTube that has no download and whose channel isn't subscribed
- **THEN** the video is kept

#### Scenario: After the app closes
- **WHEN** a video was kept and the app's process ends and starts again
- **THEN** the video is still kept

### Requirement: The Keep mark stays apart from what else happens to the video
The Keep mark SHALL change only when the user keeps a video or clears its mark. Downloading the video, removing or cancelling its download, unsubscribing from its channel, saving its position, and marking it watched or unwatched SHALL leave the mark as it was. Keeping a video or clearing its mark SHALL leave its download, its saved position and its watched mark as they were.

#### Scenario: Removing a kept video's download
- **WHEN** the user removes the download of a kept video
- **THEN** the video stays kept, and downloading it again shows it as kept

#### Scenario: Marking a kept video watched
- **WHEN** a kept video is marked watched, by hand or by playback
- **THEN** it stays kept

#### Scenario: Keeping an unplayed video
- **WHEN** the user keeps a video that was never played or marked
- **THEN** it still has no saved position and isn't marked watched

#### Scenario: Unsubscribing
- **WHEN** the user unsubscribes from the channel of a kept video
- **THEN** the video stays kept

### Requirement: The Keep mark stays private
The app SHALL never log a kept video's ID or the time it was kept, and SHALL send the mark nowhere but to a file the user picks, when an export the user starts writes one. The mark SHALL stay in the app's own database on the phone, which no backup or phone transfer copies. The state Android saves for the video screen and the Downloads screen SHALL hold no video ID that the mark added.

#### Scenario: Keeping a video offline
- **WHEN** the phone has no connection and the user keeps a video
- **THEN** the video is kept, and no request goes anywhere because of it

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
While "Delete watched videos" is "The next night", an overnight run that starts at or after 18:00 and before 06:00, phone-local time at the run, SHALL delete the finished download of a video marked watched at least 3 hours before the run's reference time. A run at any other hour SHALL delete it only when marked at least 24 hours before its reference time. The time SHALL count from the first mark, or from a new mark after an unmark.

#### Scenario: Watched in the afternoon
- **WHEN** the user finishes a downloaded video at 15:00, and plugs the phone in on Wi-Fi at 23:00, when the overnight work runs
- **THEN** that run deletes the download

#### Scenario: Watched just before plugging in
- **WHEN** the user finishes a downloaded video at 21:00, and plugs the phone in on Wi-Fi at 23:00 that night and the next
- **THEN** the first night's run keeps the download, and the next night's run deletes it

#### Scenario: Marked watched by hand
- **WHEN** the user marks a downloaded video watched on the video screen at 09:00, and the overnight work runs at 01:00
- **THEN** that run deletes the download

#### Scenario: Charging in the day
- **WHEN** the user finishes a downloaded video at 08:00, charges the phone on Wi-Fi at 12:00, when the overnight work runs, and plugs it in again at 23:00, so the work's next run starts after midnight
- **THEN** the 12:00 run keeps the download, and the run after midnight deletes it

#### Scenario: A phone that only charges in the day
- **WHEN** the user finishes a downloaded video at 10:00 on Monday, and the phone charges on Wi-Fi only at 12:00 on Monday and at 12:00 on Tuesday
- **THEN** Monday's run keeps the download, and Tuesday's run deletes it

#### Scenario: A run at 18:00
- **WHEN** the user finishes a downloaded video at 14:00, and the night's first run of the overnight work starts at 18:00
- **THEN** that run counts as a night run and deletes the download

#### Scenario: A run at 06:00
- **WHEN** the user finishes a downloaded video at 01:00, and the overnight work runs at 06:00
- **THEN** that run counts as a day run and keeps the download, because it was marked less than 24 hours before

#### Scenario: A run at 05:59
- **WHEN** the user finishes a downloaded video at 01:00, and the night's first run of the overnight work starts at 05:59
- **THEN** that run counts as a night run and deletes the download

#### Scenario: Marked unwatched again
- **WHEN** a video was marked watched on Monday, marked unwatched on Tuesday, and the overnight work runs on Wednesday
- **THEN** the download stays

### Requirement: A night's later runs count from its first run
The overnight work can run several times in one night, such as after Android stops it or when it tries again. A night run's reference time SHALL be the start of the first night run of the same night, from 18:00 to 06:00 phone-local time, except as "A night's start that can't be kept" says. A run at any other hour SHALL have its own start as its reference time. The 3-hour, 24-hour, 7-day and 14-day times of overnight cleanup SHALL count back from the run's reference time.

#### Scenario: Downloads that run past midnight
- **WHEN** the user finishes a downloaded video at 21:00, plugs the phone in on Wi-Fi at 23:00, when the overnight work runs, and the work runs again at 00:30 and 02:00 that night
- **THEN** every run that night keeps the download, and the next night's run deletes it

#### Scenario: The night's first run is stopped early
- **WHEN** the user finishes a downloaded video at 21:00, plugs the phone in on Wi-Fi at 23:00, when the overnight work runs and is stopped a minute later, before cleanup, and the work runs again at 01:00
- **THEN** the 01:00 run counts from 23:00 and keeps the download

#### Scenario: The next night
- **WHEN** the overnight work first ran at 23:00 on Monday, and runs next at 23:00 on Tuesday
- **THEN** Tuesday's run counts from 23:00 on Tuesday

#### Scenario: A daytime run that was stopped
- **WHEN** the phone charges on Wi-Fi at 12:00, the overnight work runs and is stopped when the phone is unplugged at 12:30, the user finishes a downloaded video at 15:00, and plugs the phone in on Wi-Fi at 23:00, when the work runs again
- **THEN** the 23:00 run counts as a night run from 23:00, and deletes the download

### Requirement: Watched videos can be deleted after a week
While "Delete watched videos" is "After a week", the app's overnight work SHALL delete the finished download of a watched video in its first run whose reference time is at least 7 days after the video was marked watched.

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
While "Delete watched videos" is "Right away", the app SHALL delete the finished download of a watched video as soon as the player doesn't hold the video, whether or not the overnight work runs and whether or not the phone charges. The player holds a video from when it opens until another video opens, the mini player is closed, Android stops the player of a paused video, or playback ends with the app. Choosing "Right away" SHALL delete every such download at once.

#### Scenario: Watching to the end
- **WHEN** "Delete watched videos" is "Right away" and a downloaded video plays past 90 percent
- **THEN** the download stays while the video plays, is paused, or shows in the mini player

#### Scenario: Closing the mini player
- **WHEN** "Delete watched videos" is "Right away", a downloaded video played past 90 percent shows in the mini player, and the user closes the mini player
- **THEN** the download is deleted

#### Scenario: Paused in the mini player, and Android stops the player
- **WHEN** "Delete watched videos" is "Right away", the user paused a downloaded video past 90 percent in the mini player and went to the home screen, and Android stopped the player
- **THEN** the download is deleted, and opening the video again streams it from where it was paused, or can't play it offline

#### Scenario: Paused on the video screen, and Android stops the player
- **WHEN** "Delete watched videos" is "Right away", the user paused a downloaded video past 90 percent on its video screen and went to the home screen, and Android stopped the player before the user came back
- **THEN** the download is deleted, and pressing play on the video screen streams it from where it paused, or can't play it offline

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
- **THEN** the download is deleted, and no request leaves the phone because of the cleanup. Marking the video watched may save its subtitles, as the transcript-search spec's "Dewfall saves a video's subtitles when it is marked watched" says

### Requirement: A watched video downloaded again stays
The watched rules SHALL apply only to a download whose video was marked watched after the download was asked for. A download the user asked for after the video was already marked watched SHALL NOT be deleted by the watched rules, under any choice of "Delete watched videos". It SHALL stay until the user removes it, or until "Clear unwatched videos after two weeks" clears it.

#### Scenario: Downloaded again for a trip
- **WHEN** a video was marked watched last month, the user downloads it again today, and "Delete watched videos" is "The next night"
- **THEN** tonight's run and every later run keep the download while the two-week switch is off

#### Scenario: Under Right away
- **WHEN** "Delete watched videos" is "Right away", and the user downloads a watched video again and closes the mini player after its download finished
- **THEN** the download stays

#### Scenario: Cleared after two weeks
- **WHEN** the two-week switch is on, and a watched video downloaded again finished 15 days ago and wasn't played since
- **THEN** the next overnight run deletes it

#### Scenario: Watched while its download runs
- **WHEN** the user taps Download on a video, then plays it by streaming past 90 percent while the download still runs, and "Delete watched videos" is "The next night"
- **THEN** the download counts as watched, and the overnight work deletes it by the rule of "The next night"

#### Scenario: Watched while its download runs, under Right away
- **WHEN** "Delete watched videos" is "Right away", and the user taps Download on a video, then plays it by streaming past 90 percent while the download still runs, and closes the mini player
- **THEN** the download is deleted as soon as it finishes

### Requirement: Unwatched videos can be cleared after two weeks
While "Clear unwatched videos after two weeks" is on, the app's overnight work SHALL delete the finished download of a video that isn't marked watched, or was marked watched before the download was asked for, when the download finished at least 14 days before the run's reference time and the video wasn't played, its position saved, or marked watched or unwatched in those 14 days. While it is off, cleanup SHALL NOT delete a download of an unwatched video.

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
- **WHEN** "Delete watched videos" is "The next night" or "Right away", a watched video's download was kept past its night, and the user clears its Keep mark
- **THEN** the next overnight run deletes it, or at once under "Right away" once the player doesn't hold it

### Requirement: Cleanup never deletes the video in the player
Cleanup SHALL NOT delete the download of the video that the player holds, under any rule, so playback never loses its file. Once Android stops the player of a paused video, the player holds it no longer.

#### Scenario: Watching while the phone charges at night
- **WHEN** the user rewatches a video marked watched two days ago while the phone charges on Wi-Fi, and the overnight work runs
- **THEN** the download stays while the player holds the video, and a later run deletes it

### Requirement: A night's start that can't be kept
A night run that can't read or save the start of the night's first night run SHALL delete no download. After a failed read, the night's later runs SHALL count from 18:00 that night, which never deletes more than counting from the night's first run, unless 18:00 can't be saved either. When the night's first run can't save its start, or can't read it and can't save 18:00, the night's next run MAY count from its own start.

#### Scenario: The night's start can't be read
- **WHEN** the user finishes a downloaded video at 21:00, the overnight work runs at 23:00 and again at 00:30, the 00:30 run can't read when the 23:00 run started, and the work runs again at 02:00
- **THEN** the 00:30 run deletes no download, and the 02:00 run counts from 18:00 and keeps the download

#### Scenario: The night's start can't be saved
- **WHEN** the user finishes a downloaded video at 21:00, the overnight work runs at 23:00 and can't save when it started, and the work runs again at 00:30
- **THEN** the 23:00 run deletes no download, and the 00:30 run counts from 00:30 and deletes the download, which the 23:00 run would have kept

#### Scenario: The night's start can't be read or saved
- **WHEN** the user finishes a downloaded video at 21:00, the overnight work runs at 23:00, can't read when the night started and can't save 18:00, and the work runs again at 00:30
- **THEN** the 23:00 run deletes no download, and the 00:30 run counts from 00:30 and deletes the download, which the 23:00 run would have kept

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
Cleanup SHALL send nothing anywhere. The app's log SHALL hold no video ID, title, time or setting of cleanup. It MAY say how many downloads a run deleted, and that a step of cleanup failed.

#### Scenario: Cleanup offline
- **WHEN** cleanup deletes downloads while the phone has no connection
- **THEN** no request leaves the phone, and the log names no video, time or setting
