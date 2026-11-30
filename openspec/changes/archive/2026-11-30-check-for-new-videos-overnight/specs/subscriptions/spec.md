# Spec Delta

## MODIFIED Requirements

### Requirement: A check for new videos saves every subscribed channel's uploads
A check SHALL ask YouTube for the latest uploads of each channel the user subscribed to when it started, one channel after another, and save each answer as "Saving a channel's uploads keeps every video" and "Saving a channel's uploads refreshes its details" say. A run of the check that the app starts by itself MAY start after the channel where its last one stopped, as the background-sync spec's "The app's check goes on where it stopped" says. It SHALL run apart from any screen, so leaving the inbox doesn't stop it, and only one SHALL run at a time, except that when a check that the app started is cancelled, its request and save in flight MAY finish while a check the user just asked for starts.

#### Scenario: Two channels
- **WHEN** the user subscribes to two channels and a check runs
- **THEN** both channels' latest uploads are saved, and the inbox shows their new videos as the inbox spec says

#### Scenario: Leaving the inbox
- **WHEN** a check runs and the user opens Search YouTube
- **THEN** the check goes on and saves every channel's uploads

#### Scenario: Asked twice
- **WHEN** a check runs and another is asked for
- **THEN** no second check starts, and each channel is asked for once

#### Scenario: A tap right after the app's check was cancelled
- **WHEN** the app's check is cancelled because the phone was unplugged, and the user taps "Check for new videos" at once
- **THEN** a new check starts and asks for every channel, and the cancelled check sends no request after the one it had in flight

#### Scenario: What the log keeps
- **WHEN** a check runs
- **THEN** the app's log lines name the check, its outcome and its counts of channels, and hold no channel ID, name, video ID or title

### Requirement: A check stops when YouTube can't be reached
When YouTube can't be reached, or refuses to answer, a check SHALL stop at once and send no more requests. The uploads it saved before SHALL stay saved, and when the user asked for the check, the inbox SHALL say why, as its spec says.

#### Scenario: The connection drops
- **WHEN** a check has saved 3 of 10 channels, the connection drops, and the request for the fourth fails
- **THEN** the check stops, the 3 channels' uploads stay saved, and no request is sent for the other 6

#### Scenario: YouTube refuses
- **WHEN** YouTube refuses a check's request, such as by asking for proof that the user isn't a bot
- **THEN** the check stops and sends no more requests

### Requirement: What Dewfall keeps stays on the phone
The subscriptions, the saved videos, the watch state and the ID and name of the channel where the app's own check stopped SHALL stay in the app's own storage. The app SHALL NOT log them, SHALL send them nowhere but YouTube, in the requests the YouTube layer makes, and SHALL NOT let Android copy them off the phone, neither in a backup to Google Drive nor in a transfer to a new Android phone or an iPhone.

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
- **THEN** nothing about it is written to the app's log, and no request leaves the phone
