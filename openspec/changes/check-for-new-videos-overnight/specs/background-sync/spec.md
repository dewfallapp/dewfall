# Spec Delta

## Purpose

The work Dewfall runs by itself in the background, without the user asking and without a screen open, so new videos are waiting in the morning: when it runs, what stops it, and how it shares its work with what the user starts.

## ADDED Requirements

### Requirement: The app checks for new videos by itself while charging on an unmetered network
The app SHALL run the check for new videos that the subscriptions spec describes by itself, at most once every 12 hours, and only while the phone charges and is on an unmetered network, such as home Wi-Fi. Android SHALL pick the moment within those limits. The app SHALL NOT need to be open, and the schedule SHALL survive a restart of the phone and an update of the app.

#### Scenario: Overnight on Wi-Fi
- **WHEN** the user subscribes to channels, plugs the phone in at night on home Wi-Fi and leaves the app closed
- **THEN** a check runs during the night, and in the morning the inbox shows the channels' new videos

#### Scenario: Not charging
- **WHEN** the phone is on Wi-Fi but not charging
- **THEN** the app starts no check by itself

#### Scenario: Mobile data or a metered network
- **WHEN** the phone charges while on mobile data, or on a Wi-Fi network that is marked metered
- **THEN** the app starts no check by itself

#### Scenario: Twice in a night
- **WHEN** a check that the app started ran at 23:00 and the phone stays plugged in on Wi-Fi until 07:00
- **THEN** the app starts no other check by itself before 11:00

#### Scenario: After a restart
- **WHEN** the phone restarts and is then plugged in on Wi-Fi, and the app isn't opened
- **THEN** the app's checks go on as before the restart

### Requirement: Opening the app doesn't start the app's own check
The first check that the app runs by itself SHALL come no sooner than an hour after the app's first start since it was installed, or updated to a version with this behavior. Later starts of the app SHALL NOT move the schedule.

#### Scenario: A new install while charging
- **WHEN** the user installs the app, opens it while the phone charges on Wi-Fi, and doesn't tap "Check for new videos"
- **THEN** no request leaves the phone in the first hour

#### Scenario: Opening the app often
- **WHEN** the user opens and leaves the app several times a day
- **THEN** each opening changes nothing about when the app's own check runs

### Requirement: The app's check stops when its conditions end
When the phone is unplugged or leaves the unmetered network while a check that the app started runs, the check SHALL stop and send no more requests. What it saved SHALL stay saved. The app SHALL run its check again once the conditions hold again, without waiting another 12 hours. When the user asked for a check while the app's check ran, the check SHALL go on as the user's.

#### Scenario: Unplugged during a check
- **WHEN** the app's check has saved 3 of 10 channels and the user unplugs the phone
- **THEN** no request is sent for the other 7, the 3 channels' new videos stay in the inbox, and the inbox's line reads "Inbox"

#### Scenario: Plugged in again
- **WHEN** the app's check stopped because the phone was unplugged, and the phone is plugged in again on Wi-Fi an hour later
- **THEN** the app runs its check again

#### Scenario: The user asked during the app's check
- **WHEN** the app's check runs, the user taps "Check for new videos", and then unplugs the phone
- **THEN** the check goes on until every channel is checked, as a tapped check does

### Requirement: The app's check and the user's check are one
Only one check SHALL run at a time, whoever started it. When the app's check is due while the user's check runs, the app SHALL NOT start a second check, and SHALL count the user's check as its own. When the user taps "Check for new videos" while the app's check runs, no second check SHALL start, and each channel SHALL be asked for once.

#### Scenario: Due during the user's check
- **WHEN** the user's check runs and the app's check comes due
- **THEN** no second check starts, and the app's next check comes 12 hours or more later

#### Scenario: Tapped during the app's check
- **WHEN** the app's check runs and the user taps "Check for new videos"
- **THEN** no second check starts, and the inbox reads "Checking for new videos" until the check ends

### Requirement: A failed check of the app's waits for the next time
When a check that the app started stops because YouTube can't be reached or isn't loading, or because the phone failed, the app SHALL NOT start another one before its next time, 12 hours or more later.

#### Scenario: No connection overnight
- **WHEN** the phone charges on a Wi-Fi network whose internet is down, and the app's check runs
- **THEN** the check stops at its first channel, and the app starts no other check by itself for 12 hours

### Requirement: The app's check works quietly
A check that the app started SHALL show no notification and make no sound. It SHALL send requests only to YouTube, through the same path as the user's check. The app's log lines for it SHALL be constant text with its outcome and counts, and SHALL hold no channel ID, name, video ID or title.

#### Scenario: What the log keeps
- **WHEN** the app's check runs and ends
- **THEN** the log says that the background check started and how it ended, with the check's counts, and names no channel or video

#### Scenario: No notification
- **WHEN** the app's check runs at night
- **THEN** no notification shows for it
