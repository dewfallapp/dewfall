# Spec Delta

## ADDED Requirements

### Requirement: A download keeps its thumbnail
Once a download's files are complete, and before it counts as finished, the app SHALL save one size of the video's thumbnail with the download, from the thumbnail links saved with it: the smallest size at least as wide as a video row's thumbnail box at twice the default font size on this phone, or the widest when none is. A thumbnail that can't be saved SHALL NOT stop the download from finishing. The thumbnail SHALL be kept and deleted with the download's files.

#### Scenario: A download finishes
- **WHEN** a video with a thumbnail link on i.ytimg.com finishes downloading while the phone has a connection, and the request for its thumbnail answers with a 200 image of at most 1 MiB
- **THEN** its thumbnail is on the phone, in the same private place as its files

#### Scenario: The thumbnail can't be saved
- **WHEN** a download's files are complete, and the thumbnail's request fails or its answer isn't a 200 image of at most 1 MiB
- **THEN** the download finishes anyway, and its rows load the thumbnail from its links, as before

#### Scenario: A video with no thumbnail
- **WHEN** a video with no thumbnail links finishes downloading
- **THEN** no request is made for a thumbnail, and the download finishes

#### Scenario: Removing the download
- **WHEN** the user removes or cancels a download that kept its thumbnail
- **THEN** the thumbnail is deleted from the phone with the download's other files

### Requirement: A saved thumbnail doesn't count as the video
A download's saved thumbnail SHALL NOT count toward the size that the download's row shows, and SHALL NOT keep a finished download from playing from its files. The space downloads take SHALL count it, by its file's size on the phone.

#### Scenario: Playing it offline
- **WHEN** a finished download kept its thumbnail, and the user plays the video without a connection
- **THEN** it plays from its files on the phone, as a download without a thumbnail does

#### Scenario: The size of a download
- **WHEN** a finished download keeps 940,000,000 bytes of video and audio files and its thumbnail
- **THEN** its row says "940 MB", and the space on the Downloads screen counts the 940,000,000 bytes and the thumbnail's bytes

## MODIFIED Requirements

### Requirement: Downloads stay private
A download SHALL send requests only to YouTube, through the YouTube layer: its stream links call, and requests for the files' bytes, which SHALL follow the same rules as playback's: only HTTPS to googlevideo.com and its subdomains, with every redirect's host checked. The one other request SHALL be for the download's thumbnail, only to i.ytimg.com, YouTube's image host for thumbnails, which SHALL follow the rules of the list-images spec's "Images load only from YouTube's image hosts". The files SHALL live in the app's own storage, where no other app can read them and backups and phone transfers leave them out, under names that hold no video ID. The app SHALL never log a video's ID, title, link or file name for a download. WorkManager writes its own log lines, which the app can't turn off, so the work the app gives it SHALL carry no video ID, title, link or file name.

#### Scenario: Logs while downloading
- **WHEN** the user downloads a video, pauses it, goes on, and it finishes
- **THEN** the app's log lines, WorkManager's included, hold no ID, title, link or file name

#### Scenario: Where the files are
- **WHEN** a video is downloaded
- **THEN** its files are inside the app's own storage, and their folder's name is not the video's ID

#### Scenario: A thumbnail link to another host
- **WHEN** a download's saved thumbnail link points to a host other than i.ytimg.com, YouTube's image host for thumbnails, or uses plain HTTP
- **THEN** the download sends no request for it, keeps no thumbnail, and finishes

### Requirement: The Downloads screen keeps downloads private
The Downloads screen SHALL never log a video's ID, title or file name, or a channel's name, and SHALL send nothing to any server, apart from the requests of a download that the user started or resumed, which go only to YouTube, as "Downloads stay private" says, and the thumbnails, as the list-images spec says.

#### Scenario: Opening the Downloads screen offline
- **WHEN** the phone has no connection and the user opens the Downloads screen
- **THEN** it lists the downloads as the phone keeps them, with the thumbnails that finished downloads kept and those that are in the app's cache, and no request goes to YouTube

### Requirement: A finished download's row
A row in "On this phone" SHALL show the video's thumbnail with its length, its title, its channel name, the size of its video and audio files, such as "940 MB" or "1.2 GB", and a "Remove download" button. Sizes SHALL count 1,000 bytes to a kilobyte, as Android's storage settings do, with one decimal under 10 of a unit.

#### Scenario: A finished download
- **WHEN** a finished download's files take 940,000,000 bytes
- **THEN** its row says "940 MB", with a "Remove download" button

### Requirement: The space counts every byte downloads keep
The space on the storage card SHALL count every byte that downloads keep: the video and audio files' bytes as the download job last recorded them, finished downloads' files and the partial files that waiting, downloading, paused and failed downloads keep, plus the saved thumbnails of finished downloads, by their files' sizes on the phone. It SHALL change by itself while the screen shows, as downloads grow or go. With nothing downloaded it SHALL say zero. When the phone can't read the space, the card SHALL show its heading with no amount.

#### Scenario: Finished and partial downloads
- **WHEN** one video is downloaded with 2.5 GB of files, and another is paused with 1.1 GB of its files on the phone
- **THEN** the card says "3.6 GB"

#### Scenario: While a download runs
- **WHEN** the Downloads screen is open and a download runs
- **THEN** the space on the card grows as the download's files grow, without leaving the screen

#### Scenario: A download stops between two records of its bytes
- **WHEN** a download stops between two of the download job's records of its bytes, such as when the app ends, the download pauses or the connection drops
- **THEN** the card counts that download's last recorded bytes, which can be up to about a second of downloading less than its files hold, until the download runs again

#### Scenario: A failed download that keeps nothing
- **WHEN** a download fails because the video became private, and its partial files are deleted
- **THEN** the space on the card no longer counts them

#### Scenario: Nothing downloaded
- **WHEN** the user opens the Downloads screen before downloading any video
- **THEN** the card says "Offline storage" and a space of zero

#### Scenario: The space can't be read
- **WHEN** the phone can't read the space downloads take
- **THEN** the card shows "Offline storage" with no amount, and the rest of the Downloads screen stays as it is

#### Scenario: A saved thumbnail
- **WHEN** a finished download keeps 940,000,000 bytes of video and audio files and a thumbnail of 30,000 bytes
- **THEN** the card counts 940,030,000 bytes for it
