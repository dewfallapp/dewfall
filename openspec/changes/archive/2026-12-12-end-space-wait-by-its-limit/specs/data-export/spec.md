## MODIFIED Requirements

### Requirement: A higher limit from a file ends the wait for space
When the file's storage limit is higher than the phone's, the import SHALL end the wait for space when the file's limit is also above the highest one that the app's downloads met during the wait, or when none of them could read the limit, as a higher limit chosen in Settings does. When the write that ends a wait whose downloads met a limit they could read fails, the app SHALL try again to record the end, as the downloads spec says; a wait whose downloads met no limit they could read SHALL end by the downloads spec's other events then. A lower or equal limit, or one that isn't above the highest limit that the app's downloads met, SHALL leave the wait as it is.

#### Scenario: A higher limit ends the wait for space
- **WHEN** the app's downloads wait for space at a 10 GB limit and the user imports a file whose limit is 20 GB
- **THEN** the wait ends, "Downloads paused" and the banners go, and the waiting downloads try again

#### Scenario: A lower or equal limit leaves the wait
- **WHEN** the app's downloads wait for space at a 20 GB limit and the user imports a file whose limit is 20 GB or 10 GB
- **THEN** the wait goes on as it was

#### Scenario: A higher limit not above the one the downloads met
- **WHEN** the app's downloads wait for space after they met a 20 GB limit, the user lowered it to 5 GB, and the user imports a file whose limit is 10 GB
- **THEN** the wait goes on as it was
