# Spec Delta

## MODIFIED Requirements

### Requirement: Downloads stay private
A download SHALL send requests only to YouTube, through the YouTube layer: its stream links call, and requests for the files' bytes, which SHALL follow the same rules as playback's: only HTTPS to googlevideo.com and its subdomains, with every redirect's host checked. The other requests SHALL be for the download's thumbnail, only to i.ytimg.com, YouTube's image host for thumbnails, which SHALL follow the rules of the list-images spec's "Images load only from YouTube's image hosts", and, once the download finishes, those that save the video's subtitles, as the transcript-search spec's "Dewfall saves a video's subtitles when its download finishes" says: the video's page and its subtitle track's file, from YouTube through the YouTube layer. The files SHALL live in the app's own storage, where no other app can read them and backups and phone transfers leave them out, under names that hold no video ID. The app SHALL never log a video's ID, title, link or file name for a download. WorkManager writes its own log lines, which the app can't turn off, so the work the app gives it SHALL carry no video ID, title, link or file name.

#### Scenario: Logs while downloading
- **WHEN** the user downloads a video, pauses it, goes on, and it finishes
- **THEN** the app's log lines, WorkManager's included, hold no ID, title, link or file name

#### Scenario: Where the files are
- **WHEN** a video is downloaded
- **THEN** its files are inside the app's own storage, and their folder's name is not the video's ID

#### Scenario: A thumbnail link to another host
- **WHEN** a download's saved thumbnail link points to a host other than i.ytimg.com, YouTube's image host for thumbnails, or uses plain HTTP
- **THEN** the download sends no request for it, keeps no thumbnail, and finishes
