# background-sync Specification

## Purpose
The work Dewfall runs by itself in the background, without the user asking and without a screen open, so new videos are waiting in the morning: when it runs, what stops it, and how it shares its work with what the user starts.

## Requirements

### Requirement: The app checks for new videos by itself while charging on an unmetered network
The app SHALL run the check for new videos that the subscriptions spec describes by itself, at most once every 12 hours, and only while the phone charges and is on an unmetered network, such as home Wi-Fi. Android SHALL pick the moment within those limits. The app SHALL NOT need to be open, and the schedule SHALL survive a restart of the phone and an update of the app.

#### Scenario: Overnight on Wi-Fi
- **WHEN** the user subscribes to channels, plugs the phone in at night on home Wi-Fi and leaves the app closed
- **THEN** a check runs during the night, and in the morning the inbox shows the channels' new videos

#### Scenario: Not charging
- **WHEN** the phone is on Wi-Fi but not charging
- **THEN** the app starts no check by itself

#### Scenario: A metered network
- **WHEN** the phone charges while on a metered network, such as most mobile data plans, or a Wi-Fi network that is marked metered
- **THEN** the app starts no check by itself

#### Scenario: Twice in a night
- **WHEN** a check that the app started ran at 23:00 and the phone stays plugged in on Wi-Fi until 07:00
- **THEN** the app starts no other check by itself before 11:00

#### Scenario: After a restart
- **WHEN** the phone restarts and is then plugged in on Wi-Fi, and the app isn't opened
- **THEN** the app's checks go on as before the restart

### Requirement: Opening the app doesn't start the app's own check
The first check that the app runs by itself SHALL come no sooner than an hour after the app's first start since it was installed, updated to a version with this behavior, or had its data cleared. Later starts of the app SHALL NOT make the app's check due or move when it is due. A check that is already due, such as after a force stop kept Android from running it, or after the app's process ended during it, MAY run as the app starts, while the phone charges on an unmetered network.

#### Scenario: A new install while charging
- **WHEN** the user installs the app, opens it while the phone charges on Wi-Fi, and doesn't tap "Check for new videos"
- **THEN** no request leaves the phone in the first hour because of the opening

#### Scenario: Opening the app often
- **WHEN** the user opens and leaves the app several times a day
- **THEN** each opening changes nothing about when the app's own check is due

#### Scenario: Opening the app after a force stop
- **WHEN** the user force-stopped the app two days ago, and opens it while the phone charges on Wi-Fi
- **THEN** the app's own check, which is overdue, may run at once, and the inbox reads "Checking for new videos" while it runs

### Requirement: The app's check stops when its conditions end
When the phone is unplugged or leaves the unmetered network while a check that the app started runs, the check SHALL stop and send no more requests. What it saved SHALL stay saved. The app SHALL go on with its check once the conditions hold again, without waiting another 12 hours, as "The app's check goes on where it stopped" says.

#### Scenario: Unplugged during a check
- **WHEN** the app's check has saved 3 of 10 channels and the user unplugs the phone
- **THEN** no request is sent for the other 7, the 3 channels' new videos stay in the inbox, and the inbox's line reads "Inbox"

#### Scenario: Plugged in again
- **WHEN** the app's check stopped because the phone was unplugged, and the phone is plugged in again on Wi-Fi an hour later
- **THEN** the app goes on with its check, from the channel after the last one whose answer it kept

### Requirement: The app's check goes on where it stopped
When a check that the app started stops before the last channel, because its conditions ended, Android ended its run, the app's process ended or it failed, the app's next run SHALL start with the channel after the last one whose answer it kept, in the order of the channels' names, and end with the last channel. A check that reached the last channel, whoever started it, SHALL let the app's next check start with the first.

#### Scenario: A long list of channels
- **WHEN** the user subscribes to 600 channels, and Android ends the app's run after it asked for 300 of them
- **THEN** the next run asks only for the other 300, and the app's next check after that comes 12 hours or more later

#### Scenario: Unplugged, then plugged in again
- **WHEN** the app's check stopped after the third of 10 channels because the phone was unplugged, and it is plugged in again on Wi-Fi
- **THEN** the app asks for channels 4 to 10, and not again for the first 3 until its next check

#### Scenario: A failure in the middle
- **WHEN** the app's check saved 3 of 10 channels, and stops at the fourth because YouTube can't be reached
- **THEN** the app's next check, 12 hours or more later, starts with the fourth channel

### Requirement: A check that goes on asks for each channel about once
The app's own checks SHALL ask for each channel about once per check, however many runs a check takes. Only a channel whose answer was on its way when a run stopped, or a channel whose name changed between two runs, MAY be asked for again or wait for the next check.

#### Scenario: Stopped during a request
- **WHEN** the app's run is stopped while YouTube's answer for the fourth of 10 channels is on its way
- **THEN** that answer isn't kept, and the next run starts with the fourth channel

### Requirement: The app's check and the user's check are one
Only one check SHALL run at a time, whoever started it, apart from the moment after a cancel that the subscriptions spec's "A check for new videos saves every subscribed channel's uploads" allows. When the app's check is due while the user's check runs, the app SHALL NOT start a second check, and SHALL count the user's check as its own. While the app's check runs, the inbox's "Check for new videos" button SHALL NOT start another check, as the inbox spec's "The inbox shows a running check" says.

#### Scenario: Due during the user's check
- **WHEN** the user's check runs and the app's check comes due
- **THEN** no second check starts, and the app's next check comes 12 hours or more later

#### Scenario: The button during the app's check
- **WHEN** the app's check runs while the inbox shows
- **THEN** the "Check for new videos" button can't be tapped, and the line reads "Checking for new videos" until the check ends, then "Inbox", and the button can be tapped again

### Requirement: A failed check of the app's waits for the next time
When a check that the app started stops because YouTube can't be reached or isn't loading, or because the phone failed, the app SHALL NOT start another one before its next time, 12 hours or more later.

#### Scenario: No connection overnight
- **WHEN** the phone charges on a Wi-Fi network whose internet is down, and the app's check runs
- **THEN** the check stops at its first channel, and the app starts no other check by itself for 12 hours

### Requirement: The app's check works quietly
A check that the app started SHALL show no notification and make no sound. It SHALL send requests only to YouTube, through the same path as the user's check: the YouTube layer's requests, and the requests for the subscribed channels' pictures to YouTube's image hosts that the subscriptions spec's "A check keeps each subscribed channel's picture" allows. The app's log lines for it SHALL be constant text with its outcome and counts, and SHALL hold no channel ID, name, video ID or title.

#### Scenario: What the log keeps
- **WHEN** the app's check runs and ends
- **THEN** the log says that the background check started and how it ended, with the check's counts, and names no channel or video

#### Scenario: No notification
- **WHEN** the app's check runs at night
- **THEN** no notification shows for it
