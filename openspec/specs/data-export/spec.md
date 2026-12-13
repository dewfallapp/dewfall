# data-export Specification

## Purpose
Export and import of the user's data to one file the user picks, so subscriptions, watch history, Keep marks and settings survive a lost or new phone, since Dewfall has no account.

## Requirements

### Requirement: The export writes one file the user picks
Tapping "Export data" SHALL open Android's file picker to create a file, with the suggested name "dewfall-data-" followed by the phone's local date and ".json", such as "dewfall-data-2026-12-08.json". When the user picks a place, the app SHALL write the whole export to that file, replacing what it held. When the user leaves the picker without picking, nothing SHALL happen.

#### Scenario: Exporting
- **WHEN** the user taps "Export data" on December 8, 2026, and saves the file in Downloads
- **THEN** Downloads holds "dewfall-data-2026-12-08.json" with the user's data, and the screen says "Data exported."

#### Scenario: Leaving the picker
- **WHEN** the user taps "Export data" and goes back from the picker
- **THEN** no file is written and the screen shows no message

#### Scenario: Overwriting a file
- **WHEN** the user picks an existing file that is larger than the export
- **THEN** the file holds only the new export, with nothing of its old content after it

### Requirement: The export holds the user's data
The file SHALL hold each subscription with its channel's ID, name and time of subscribing; each watch state with its position, time of marking watched, if any, and time of last change; each Keep mark with its time; the list of videos that had a download; and the storage limit, when watched videos are deleted, whether unwatched videos are cleared and how long subtitles are kept. It SHALL read the subscriptions, watch states, Keep marks and the list as they were at one moment.

#### Scenario: What the file holds
- **WHEN** the user subscribes to 3 channels, watched 2 videos, stopped a third at 4:10, keeps 1 video, chose 20 GB, "After a week" and "1 year" for subtitles, and exports
- **THEN** the file holds the 3 channels with their names and times of subscribing, the 3 videos' watch states with the position of 4:10, the kept video with its time, the 20 GB limit, "After a week", that unwatched videos aren't cleared, and "1 year"

#### Scenario: Nothing to export yet
- **WHEN** the user subscribes to no channel, watched nothing and exports
- **THEN** the file holds empty lists and the settings as Settings shows them

#### Scenario: A change while exporting
- **WHEN** the user keeps a video on another screen just as the export reads the data
- **THEN** the file holds the data either from before the keep or from after it, never a mix of the two moments

### Requirement: The export leaves out what belongs to the phone
The file SHALL NOT hold downloaded videos, their files or thumbnails, the channels' saved pictures, the saved details of videos, the download queue, whether onboarding ended, or the wait for space. A video whose download is on the phone, waits or runs SHALL NOT be in the file's list of videos that had a download, so that the phone that imports the file may download it again by itself.

#### Scenario: A downloaded video
- **WHEN** a video's download finished on the phone, and the user exports
- **THEN** the file holds no part of the video, its thumbnail or its details, and the video isn't in the file's list of videos that had a download

#### Scenario: A removed download
- **WHEN** the user removed a video's download, and exports
- **THEN** the video is in the file's list of videos that had a download

#### Scenario: A paused download
- **WHEN** a video's download is paused, and the user exports
- **THEN** the video is in the file's list of videos that had a download, and the file holds nothing of the download itself

### Requirement: The file says what it is and its version
The file SHALL be UTF-8 JSON that names itself as a Dewfall export and gives its format's version, a whole number that starts at 1 and is apart from the database's version. The app SHALL read a file of its own version and of every older version that a public release of Dewfall wrote, and SHALL refuse a file of a newer version.

#### Scenario: A file from this version
- **WHEN** the user imports a file that this version of Dewfall exported
- **THEN** the app reads it

#### Scenario: A file from a newer version
- **WHEN** the user imports a file whose version is higher than this app's, no larger than 32 MiB and nested no more than 16 deep
- **THEN** nothing on the phone changes, and the screen says "This file is from a newer version of Dewfall. Update Dewfall to import it."

### Requirement: The import reads the file before it changes anything
Tapping "Import data" SHALL open Android's file picker for a file of any type. The app SHALL read the whole file the user picks before it changes anything, and then ask "Import data?" with what the file holds: how many channels, how many videos the user watched or started, and how many kept videos. "Import" SHALL import it; "Cancel", the back gesture or a tap outside the dialog SHALL change nothing.

#### Scenario: Asking first
- **WHEN** the user picks a file with 42 channels, 310 watch states and 5 Keep marks
- **THEN** a dialog asks "Import data?" and says "This file has 42 channels, 310 videos you watched or started and 5 kept videos. Dewfall adds them to what this phone has and removes nothing. The file's settings replace this phone's.", with "Import" and "Cancel"

#### Scenario: Cancelling
- **WHEN** the dialog asks "Import data?" and the user taps "Cancel"
- **THEN** the dialog closes and nothing on the phone changes

#### Scenario: Leaving the picker
- **WHEN** the user taps "Import data" and goes back from the picker
- **THEN** nothing changes and the screen shows no message

#### Scenario: Rotating with the dialog open
- **WHEN** the dialog asks "Import data?" and the user rotates the phone
- **THEN** the dialog stays with the same counts

### Requirement: The import adds and never removes
Importing SHALL add what the file holds to the phone's data and SHALL remove nothing. A channel the phone doesn't subscribe to SHALL be subscribed with the file's name and time of subscribing; one it subscribes to SHALL stay as it is. The file's settings SHALL replace the phone's. Then the screen SHALL say "Data imported.".

#### Scenario: A new phone
- **WHEN** the phone has no data and the user imports a file with 42 channels, their watch states, Keep marks and settings
- **THEN** the phone subscribes to the 42 channels with their times of subscribing, holds the same watch states, Keep marks and settings, and the screen says "Data imported."

#### Scenario: A phone that already has data
- **WHEN** the phone subscribes to channels A and B, and the user imports a file with channels B and C
- **THEN** the phone subscribes to A, B and C, and B keeps the phone's time of subscribing

#### Scenario: Importing the same file twice
- **WHEN** the user imports a file and then imports it again
- **THEN** the second import changes nothing more

#### Scenario: Settings
- **WHEN** the phone's limit is 10 GB and the file's is 50 GB
- **THEN** after the import Settings shows 50 GB

### Requirement: A higher limit from a file ends the wait for space
When the file's storage limit is higher than the phone's, the import SHALL end the wait for space when the file's limit is also above the highest one that the app's downloads met during the wait, or when none of them could read the limit, as a higher limit chosen in Settings does. A lower or equal limit, or one that isn't above the highest limit that the app's downloads met, SHALL leave the wait as it is.

#### Scenario: A higher limit ends the wait for space
- **WHEN** the app's downloads wait for space at a 10 GB limit and the user imports a file whose limit is 20 GB
- **THEN** the wait ends, "Downloads paused" and the banners go, and the waiting downloads try again

#### Scenario: A lower or equal limit leaves the wait
- **WHEN** the app's downloads wait for space at a 20 GB limit and the user imports a file whose limit is 20 GB or 10 GB
- **THEN** the wait goes on as it was

#### Scenario: A higher limit not above the one the downloads met
- **WHEN** the app's downloads wait for space after they met a 20 GB limit, the user lowered it to 5 GB, and the user imports a file whose limit is 10 GB
- **THEN** the wait goes on as it was

### Requirement: A failed end of the wait after an import
When the write that ends a wait whose downloads met a limit they could read fails, the app SHALL try again to record the end, as the downloads spec says; a wait whose downloads met no limit they could read SHALL end by the downloads spec's other events then.

#### Scenario: The end's write fails after a limit was met
- **WHEN** the app's downloads wait for space after they met a 10 GB limit, the user imports a file whose limit is 20 GB, and the write that ends the wait fails
- **THEN** the app tries again to record the end, as the downloads spec says

#### Scenario: The end's write fails when no limit could be read
- **WHEN** the app's downloads wait for space and none of them could read the limit, the user imports a file whose limit is higher than the phone's, and the write that ends the wait fails
- **THEN** the wait ends by the downloads spec's other events

### Requirement: The import merges what both hold
For a video with a watch state on the phone and in the file, the import SHALL keep the one whose last change is later, and the phone's on a tie. For a video kept on both, it SHALL keep the earlier time of keeping. The list of videos that had a download SHALL gain the file's.

#### Scenario: The later watch state wins
- **WHEN** the phone has a video at 2:00, changed on December 1, and the file has it watched, changed on December 5
- **THEN** after the import the video is watched, with the file's time of marking

#### Scenario: The phone's later state stays
- **WHEN** the phone has a video marked unwatched on December 6, and the file has it watched, changed on December 5
- **THEN** after the import the video stays unwatched

#### Scenario: A video kept on both
- **WHEN** the phone keeps a video since December 3, and the file keeps it since November 20
- **THEN** after the import the video is kept since November 20

### Requirement: Imported data acts like data made on the phone
After an import, the app SHALL treat the imported subscriptions, watch states, Keep marks and list of videos that had a download as if the user had made them on this phone. The inbox SHALL show an imported channel's videos once a check saves them, and cleanup SHALL count imported watched marks, by their own times, and skip imported kept videos. Cleanup SHALL use the file's settings, which the import saves before the data.

#### Scenario: The inbox after an import
- **WHEN** the user imports channels on a new phone, then pulls to refresh the inbox
- **THEN** the inbox shows the channels' new videos since their times of subscribing, without the ones the file marks watched

#### Scenario: Cleanup after an import
- **WHEN** a video is downloaded on the phone, "Right away" is chosen, and the user imports a file that marks it watched after the download was asked for
- **THEN** cleanup deletes its download, as if the user had marked it watched on the phone

#### Scenario: An imported mark older than the download
- **WHEN** the file marks a video watched before this phone asked for its download
- **THEN** the download stays, as "A watched video downloaded again stays" in the cleanup spec says

#### Scenario: Cleanup follows the file's settings
- **WHEN** a video is downloaded on the phone, "Right away" is chosen, and the user imports a file whose setting is "Never" and that marks the video watched after the download was asked for
- **THEN** the download stays, because the file's "Never" is saved before the mark

#### Scenario: A video that had a download
- **WHEN** the file lists a video that had a download, and the inbox on the new phone shows it
- **THEN** the app doesn't download it by itself

### Requirement: A file that can't be read changes nothing
When the picked file can't be opened or read, is larger than 32 MiB, is of a version the app reads and has a list of more than 500,000 entries, nests arrays or objects more than 16 deep, isn't a Dewfall export, or holds anything the app can't use, such as an ID that isn't a channel's or a video's, the app SHALL change nothing and the screen SHALL say "Couldn't read this file. Pick a file that Dewfall exported."

#### Scenario: Another app's file
- **WHEN** the user picks a photo or another app's JSON file
- **THEN** nothing changes, and the screen says "Couldn't read this file. Pick a file that Dewfall exported."

#### Scenario: A damaged export
- **WHEN** the user picks an export that was cut short
- **THEN** nothing changes, and the screen says "Couldn't read this file. Pick a file that Dewfall exported."

#### Scenario: A file that is too large
- **WHEN** the user picks a file larger than 32 MiB
- **THEN** the app stops reading it, nothing changes, and the screen says "Couldn't read this file. Pick a file that Dewfall exported."

#### Scenario: A file nested too deep
- **WHEN** the user picks a file that nests arrays or objects more than 16 deep, such as one of millions of `[`
- **THEN** nothing changes, and the screen says "Couldn't read this file. Pick a file that Dewfall exported."

### Requirement: The size and depth limits come before the version
The app SHALL check a picked file's size and depth limits before it reads the file's version, so a file of a newer version larger than 32 MiB or nested more than 16 deep gets "Couldn't read this file. Pick a file that Dewfall exported." too. A file of a newer version within those limits SHALL get the newer-version message, whatever its lists hold.

#### Scenario: A newer version's file that is too large
- **WHEN** the user picks a Dewfall export of a newer version that is larger than 32 MiB
- **THEN** nothing changes, and the screen says "Couldn't read this file. Pick a file that Dewfall exported."

#### Scenario: A newer version's file nested too deep
- **WHEN** the user picks a Dewfall export of a newer version that nests arrays or objects more than 16 deep
- **THEN** nothing changes, and the screen says "Couldn't read this file. Pick a file that Dewfall exported."

#### Scenario: A newer version's file with a long list
- **WHEN** the user picks a Dewfall export of a newer version, within 32 MiB and 16 levels of nesting, with a list of more than 500,000 entries
- **THEN** nothing changes, and the screen says "This file is from a newer version of Dewfall. Update Dewfall to import it."

### Requirement: A failed write is told
When the export file can't be written, the screen SHALL say "Couldn't save the file. Try again.", and the phone's data SHALL stay as it was. When the import can't save the file's settings or data, the screen SHALL say "Couldn't import everything. Try again.". The import SHALL save the settings before the data, the database SHALL take all of the file's rows or none, and importing the same file again SHALL be safe.

#### Scenario: A full drive
- **WHEN** the user exports to a cloud drive app that fails to take the file
- **THEN** the screen says "Couldn't save the file. Try again."

#### Scenario: An export too large to read back
- **WHEN** the phone's data would make a file larger than 32 MiB
- **THEN** the export stops before it passes 32 MiB, and the screen says "Couldn't save the file. Try again."

#### Scenario: An export too large to import
- **WHEN** the phone holds more than 500,000 rows of one kind, such as videos that had a download
- **THEN** the export writes nothing, and the screen says "Couldn't save the file. Try again."

#### Scenario: The phone's storage is full
- **WHEN** the user imports and the phone can't save the rows
- **THEN** no row of the file is added, and the screen says "Couldn't import everything. Try again."

#### Scenario: Settings that can't be saved
- **WHEN** the user imports a file and the phone can't save its settings
- **THEN** nothing changes, and the screen says "Couldn't import everything. Try again."

#### Scenario: A failed save after the settings
- **WHEN** the user imports a file whose limit is 20 GB, the phone's limit is 10 GB, and the phone saves the settings but can't save the rows
- **THEN** Settings shows 20 GB, no row of the file is added, and the screen says "Couldn't import everything. Try again."

### Requirement: Export and import run one at a time
While an export or an import runs, "Export data" and "Import data" SHALL NOT start another. An export or import that started SHALL finish even when the user leaves Settings, and its message SHALL show if Settings shows again before it is shown.

#### Scenario: Tapping twice
- **WHEN** the user taps "Export data", picks a place, and taps "Import data" while the export writes
- **THEN** no picker opens until the export ends

#### Scenario: Leaving Settings
- **WHEN** the user taps "Import" in the dialog and at once goes to the inbox
- **THEN** the import finishes

### Requirement: The file stays where the user puts it
The app SHALL send the export nowhere but the file the user picks, and SHALL read only the file the user picks for an import, once, keeping no copy and no lasting permission to it. Export and import SHALL send no request to the network. The app SHALL NOT log the file's name, its link or anything it holds; it MAY log how many rows of each kind were written or read.

#### Scenario: Exporting offline
- **WHEN** the phone has no connection and the user exports to a folder on the phone
- **THEN** the file is written, and no request leaves the phone

#### Scenario: Importing offline
- **WHEN** the phone has no connection and the user imports a file from the phone
- **THEN** the data is imported, and no request leaves the phone

### Requirement: The import saves the file's time for subtitles
An import of a file that holds "Keep subtitles for" SHALL save the file's choice on the phone, with the other settings and before the data. Dewfall SHALL also read version 1 files, which hold no such choice, and their import SHALL leave the phone's choice as it is. The import SHALL delete no subtitles itself: the next overnight run follows the saved choice.

#### Scenario: A file with 6 months
- **WHEN** the phone keeps subtitles "Forever", and the user imports a file whose choice is "6 months"
- **THEN** Settings says "6 months", and the next overnight run deletes subtitles older than 180 days

#### Scenario: A version 1 file
- **WHEN** the phone keeps subtitles for "1 year", and the user imports a version 1 file
- **THEN** the import brings the file's data and other settings, and Settings still says "1 year"
