# Spec Delta

## MODIFIED Requirements

### Requirement: What Dewfall keeps stays on the phone
The subscriptions, the saved videos, the watch state and the ID and name of the channel where the app's own check stopped SHALL stay in the app's own storage. The app SHALL NOT log them, SHALL send them nowhere but YouTube, in the requests the YouTube layer makes, in the image requests to YouTube's image hosts that the list-images spec allows, and in a check's requests for the subscribed channels' pictures that "A check keeps each subscribed channel's picture" allows, all of whose links come from the YouTube layer, and in an export file the user picks, as the data-export spec says for the subscriptions and the watch state, and SHALL NOT let Android copy them off the phone, neither in a backup to Google Drive nor in a transfer to a new Android phone or an iPhone.

#### Scenario: Backup to Google Drive
- **WHEN** the phone backs up its apps to Google Drive
- **THEN** none of Dewfall's files, its database included, is part of the backup

#### Scenario: Moving to a new phone
- **WHEN** the user moves to a new Android phone with a cable or over Wi-Fi, and the old phone offers to copy apps and their data
- **THEN** none of Dewfall's files, its database included, is copied

#### Scenario: Moving to an iPhone
- **WHEN** the user moves from an Android phone to an iPhone, and Android offers to copy apps' data
- **THEN** none of Dewfall's files is copied, because Dewfall doesn't opt in to that transfer

#### Scenario: Saving and reading
- **WHEN** a subscription, a video or a watch state is saved or read
- **THEN** nothing about it is written to the app's log, and no request leaves the phone because of the save or the read, except that marking a video watched may save its subtitles, through the YouTube layer, as the transcript-search spec's "Dewfall saves a video's subtitles when it is marked watched" says

#### Scenario: Exporting
- **WHEN** the user exports their data to a file
- **THEN** the file holds every subscription and the watch state, but none of the saved videos, and nothing says where the app's own check stopped
