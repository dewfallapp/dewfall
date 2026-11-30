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
