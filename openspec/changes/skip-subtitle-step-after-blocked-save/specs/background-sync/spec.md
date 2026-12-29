## MODIFIED Requirements

### Requirement: The overnight subtitle step skips a run that YouTube blocked or that has no job
The step that tries waiting subtitle saves SHALL NOT run, so it sends nothing, in a run whose downloads ended because YouTube blocked or broke one, which ends the night, or in a run that ends by itself because Android's job scheduler holds no job for it. Once any subtitle save has failed during a run for one of the reasons that stop the step at a try, which are no connection, YouTube's bot check, or an answer the YouTube layer can't read, that run SHALL start no try of a waiting save, however its downloads ended. Such a save MAY be one after a download or one after a watch mark, and it counts when it fails between the run's start and the step's end, whatever the phone's clock says. A save that failed before the run started, or in an earlier process of the app, SHALL NOT count. The waiting saves that a run doesn't try SHALL wait for a later run, and their count of tries SHALL NOT change.

#### Scenario: YouTube blocked a download
- **WHEN** the overnight run's downloads end because YouTube blocked a download, and a subtitle save waits
- **THEN** the run sends no request for the save, which waits for a later run

#### Scenario: YouTube blocked a download's subtitle save
- **WHEN** the overnight run's last download finishes, YouTube's bot check answers that download's own subtitle save, and another video's save waits with 2 tries
- **THEN** the run sends no request for the waiting save, which still has 2 tries, and the next overnight run tries it

#### Scenario: A watch mark's save fails during the run
- **WHEN** the user marks a video watched while the overnight run downloads, that video's save fails because of YouTube's bot check, and the run's downloads end well
- **THEN** the run tries no waiting save

#### Scenario: A download's subtitle save finds a private video
- **WHEN** a download's own subtitle save finds during the run that the video is now private, no other save fails, and another video's save waits
- **THEN** the run tries the waiting save after its downloads

#### Scenario: The app's process ended after the failed save
- **WHEN** a download's subtitle save fails because of YouTube's bot check, the app's process ends, and the overnight work runs again in a new process
- **THEN** the new run tries the waiting saves after its downloads, unless a save fails that way during it too

#### Scenario: The run has no job behind it
- **WHEN** an overnight run ends by itself because Android's job scheduler holds no job for it, and a subtitle save waits
- **THEN** the run tries no save, and the save waits for the work's next run
