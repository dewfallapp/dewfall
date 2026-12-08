## MODIFIED Requirements

### Requirement: The user can download a video
The app SHALL let the user download a video that isn't a live stream and isn't waiting to start, from the video screen and from the inbox. A download SHALL keep one video format and one audio format of the video in the app's own storage, or one format that has both, chosen as the player chooses the formats on an unmetered network, but with a shorter side of at most 720 pixels, and only formats the phone can decode. A download SHALL start right away on any connection, mobile data included, whether or not the phone charges, because the user asked for it. A video whose formats the phone can't decode SHALL fail with "Download failed". Asking again for a video that is downloading or downloaded, or whose download the user asked for and that waits, SHALL change nothing. Asking for a video whose download the app queued by itself and that waits SHALL make it the user's download, as the background-sync spec's "A download of the app's that the user touches becomes the user's" says.

#### Scenario: Downloading from the video screen
- **WHEN** the user taps "Download" on a video's screen, and the phone stays connected
- **THEN** the video downloads, and the screen says "Downloaded" once every file it keeps is on the phone

#### Scenario: Asking twice
- **WHEN** the user taps "Download" for a video in the inbox, then opens the video and taps the chip while it downloads
- **THEN** one download runs, and the tap on the chip pauses it

#### Scenario: Asking for one of the app's waiting downloads
- **WHEN** a download that the app queued by itself waits, and the user taps "Download now" on its row
- **THEN** one download of the video runs, as the user's, with the bytes it had

#### Scenario: Quality
- **WHEN** a video has video formats with a shorter side of 360, 720 and 1080 pixels, and the phone decodes all of them
- **THEN** the download keeps the 720 pixel one
