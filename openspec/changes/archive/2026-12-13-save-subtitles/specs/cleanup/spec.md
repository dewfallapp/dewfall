# Spec Delta

## MODIFIED Requirements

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
