# Spec Delta

## ADDED Requirements

### Requirement: The overnight work tries waiting subtitle saves after its downloads
Each run of the overnight work SHALL, after the app's own downloads, try the waiting subtitle saves again, as the transcript-search spec's "A save that fails tries again in the overnight work" says. That step SHALL NOT count as one of the overnight work's tries, and a step that fails SHALL NOT change how the run ends or when the work tries again. A stop while it runs SHALL stop it, as it stops the downloads.

#### Scenario: A night with waiting saves
- **WHEN** the overnight run's check, cleanup and downloads end, and two subtitle saves wait
- **THEN** the run tries the two saves, then ends as the downloads decided

#### Scenario: The step fails
- **WHEN** the step that tries waiting saves fails on the phone
- **THEN** the run ends as its downloads decided, and the work's next try is the same as without the step

#### Scenario: The phone leaves its charger during the step
- **WHEN** WorkManager stops the overnight work while it tries a waiting save
- **THEN** the try stops, the save keeps waiting, and the work runs again once its conditions hold

### Requirement: The overnight subtitle step skips a run that YouTube blocked or that has no job
The step that tries waiting subtitle saves SHALL NOT run, so it sends nothing, in a run whose downloads ended because YouTube blocked or broke one, which ends the night, or in a run that ends by itself because Android's job scheduler holds no job for it. Its waiting saves SHALL then wait for a later run.

#### Scenario: YouTube blocked a download
- **WHEN** the overnight run's downloads end because YouTube blocked a download, and a subtitle save waits
- **THEN** the run sends no request for the save, which waits for a later run

#### Scenario: The run has no job behind it
- **WHEN** an overnight run ends by itself because Android's job scheduler holds no job for it, and a subtitle save waits
- **THEN** the run tries no save, and the save waits for the work's next run
