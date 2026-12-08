## MODIFIED Requirements

### Requirement: The app never queues a video that had a download
The app SHALL NOT queue a video by itself when the video had a download in Dewfall at any time before, whether the user asked for it or the app did, and however it ended: finished, cancelled, removed, paused or failed, nor when an imported export file listed it as a video that had a download. Dewfall SHALL keep the list of videos that had a download on the phone, and SHALL NOT send it anywhere but an export file the user picks, as the data-export spec says.

#### Scenario: Cancelled by the user
- **WHEN** the app queued a video, and the user cancelled its download on the Downloads screen
- **THEN** the app never queues that video again, though the inbox still shows it

#### Scenario: Removed after watching part of it
- **WHEN** the user downloaded a video by hand, then removed the download while it is still in the inbox
- **THEN** the app doesn't download it again by itself

#### Scenario: Paused
- **WHEN** the user paused a download of the app's
- **THEN** it stays paused, and the app doesn't start it again by itself

#### Scenario: Listed in an imported file
- **WHEN** the user imports a file that lists a video as one that had a download, and the inbox shows that video
- **THEN** the app doesn't queue it by itself
