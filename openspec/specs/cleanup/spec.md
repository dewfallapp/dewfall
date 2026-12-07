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
