## ADDED Requirements

### Requirement: A run that loses its place in Android's schedule ends and runs again
When a new process goes on with a run of the app's overnight work while Android's job scheduler holds no job for it, the run SHALL end by itself within about a minute of its start, as a run that Android stops ends, keeping what its check saved and its download's bytes. The app SHALL then run the work again about 15 minutes later, only while the phone charges on an unmetered network.

#### Scenario: Two ends of the process in one night
- **WHEN** the app's process ends during one of its downloads at 40 percent, a new process goes on with it without a job, and a minute later that process ends too
- **THEN** the download goes on from about 40 percent about 15 minutes after the new process started, while the phone charges on an unmetered network, without the app being opened

#### Scenario: Unplugged after a new process's start
- **WHEN** a new process goes on with the app's download without a job, and the user unplugs the phone 5 minutes later
- **THEN** no more of it downloads while the phone is unplugged, and it goes on from its bytes the next time the phone charges on an unmetered network

### Requirement: A run that ends for its lost place is no try, once per process
A run that ends because it lost its place in Android's schedule SHALL neither count as a try nor start the count of tries again. Each start of the app's process SHALL end at most one run this way. A process that ends again in the seconds before the run ends MAY leave the app's downloads until the app's process next starts, and they SHALL then go on from their bytes the next time the phone charges on an unmetered network.

#### Scenario: During a try
- **WHEN** the run of the app's second try of the night goes on in a new process without a job
- **THEN** the run ends by itself, the work runs again about 15 minutes later, and a run that then asks for a try waits for the third try's wait, 1 hour

## REMOVED Requirements

### Requirement: A second end of the process can hold the app's downloads until #288
**Reason**: #288 fixes WorkManager's race: a run that goes on without a job ends by itself, and the app runs the work again about 15 minutes later, so a second end of the process no longer holds the app's downloads until the next start.
**Migration**: See "A run that loses its place in Android's schedule ends and runs again", and "A run that ends for its lost place is no try, once per process", which keeps only the seconds before the run ends.
