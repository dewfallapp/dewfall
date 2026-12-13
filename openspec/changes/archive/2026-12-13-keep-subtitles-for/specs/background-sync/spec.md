## ADDED Requirements

### Requirement: The overnight work deletes old subtitles after its cleanup
Each run of the overnight work SHALL, right after its cleanup of downloads and before its downloads, delete the subtitles that "Keep subtitles for" makes old, as the transcript-search spec's "Saved subtitles are kept for the chosen time" says. That step SHALL NOT count as one of the overnight work's tries, and a step that fails SHALL NOT stop the run's downloads or change when the work tries again. A stop while it runs SHALL leave every video's subtitles whole.

#### Scenario: A night with old subtitles
- **WHEN** "3 months" is chosen, the overnight run's check and cleanup end, and 12 videos' subtitles are older than 90 days
- **THEN** the run deletes those 12 videos' subtitles, then runs its downloads

#### Scenario: The step fails
- **WHEN** the step that deletes old subtitles fails on the phone
- **THEN** the run's downloads still run, the run ends as they decide, and the work's next try is the same as without the step

#### Scenario: The phone leaves its charger during the step
- **WHEN** WorkManager stops the overnight work while it deletes old subtitles
- **THEN** each video keeps either all of its saved subtitles or none of them, and a later run deletes what is still old

#### Scenario: A run whose check failed
- **WHEN** the overnight run's check can't reach YouTube, and some subtitles are old
- **THEN** the run still deletes them, because the step sends nothing
