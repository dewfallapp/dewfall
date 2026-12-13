## ADDED Requirements

### Requirement: The import saves the file's time for subtitles
An import of a file that holds "Keep subtitles for" SHALL save the file's choice on the phone, with the other settings and before the data. Dewfall SHALL also read version 1 files, which hold no such choice, and their import SHALL leave the phone's choice as it is. The import SHALL delete no subtitles itself: the next overnight run follows the saved choice.

#### Scenario: A file with 6 months
- **WHEN** the phone keeps subtitles "Forever", and the user imports a file whose choice is "6 months"
- **THEN** Settings says "6 months", and the next overnight run deletes subtitles older than 180 days

#### Scenario: A version 1 file
- **WHEN** the phone keeps subtitles for "1 year", and the user imports a version 1 file
- **THEN** the import brings the file's data and other settings, and Settings still says "1 year"

## MODIFIED Requirements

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
