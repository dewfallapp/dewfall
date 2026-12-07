## ADDED Requirements

### Requirement: The app's overnight work tries again with a growing wait
When a run of the app's overnight work ends with its check failed, or with one of the app's downloads waiting for a connection or for space under the storage limit, or stopped by a failure on the phone, the app SHALL run the work again about 15 minutes later, and after each next such end wait twice as long: 30 minutes, 1 hour, 2 hours, then 4 hours. Each try SHALL run only while the phone charges on an unmetered network that Android sees as connected to the internet.

#### Scenario: A short drop of the connection
- **WHEN** one of the app's downloads is at 40 percent at 23:00, the internet of the home Wi-Fi drops for 5 minutes while the phone stays plugged in, and the download sees the connection drop
- **THEN** the app goes on with it from about 40 percent about 15 minutes later, without checking every channel again

#### Scenario: The limit raised in the evening
- **WHEN** one of the app's downloads waits for space under the storage limit at 22:00, and the user raises the limit at 22:20
- **THEN** the app's try at about 22:15 finds no room yet, and its try at about 22:45 downloads it

#### Scenario: Unplugged before a try
- **WHEN** the app's next try is due at 23:30, and the user unplugs the phone at 23:20 and plugs it in on Wi-Fi at 07:00
- **THEN** the try doesn't run before 07:00, and runs once the phone charges on an unmetered network

#### Scenario: What the log keeps
- **WHEN** the app's overnight work sets a try
- **THEN** the log says the try's number and its wait in minutes, and names no video or channel

### Requirement: The app's tries stop after five in a row
After the fifth try in a row that ends as "The app's overnight work tries again with a growing wait" says, the app SHALL NOT try again, and SHALL wait for its next time, 12 hours or more later. A run that ends with nothing to try again, a run that a download failing for want of room or a YouTube block of a download ends, and the end of the fifth try SHALL start the count of tries again. A run that Android stops SHALL neither count as a try nor start the count again.

#### Scenario: YouTube not loading all night
- **WHEN** the phone charges on home Wi-Fi whose internet works, YouTube isn't loading from 23:00 until the morning, none of the app's downloads waits, and the app's work runs at 23:00
- **THEN** the app tries again at about 23:15, 23:45, 00:45, 02:45 and 06:45, and then doesn't run its work by itself before about 18:45

#### Scenario: No internet
- **WHEN** a try is due at 23:15, and the internet of the home Wi-Fi is down from 23:10 until 01:00 while the phone stays plugged in
- **THEN** the try doesn't run before Android sees the internet again, and runs soon after 01:00

#### Scenario: A try that works
- **WHEN** the app's second try of the night downloads every waiting video, and the app's run on the next night ends with its check stopped because YouTube isn't loading
- **THEN** the app tries again about 15 minutes after that run, not after 1 hour

#### Scenario: Android ends a try's run
- **WHEN** Android ends the run of the app's first try after 10 minutes of downloads, while the phone still charges on Wi-Fi
- **THEN** the app goes on with its downloads as soon as Android lets it, and that end is not a try

### Requirement: A download of the app's that finds no room or that YouTube blocks ends the night
When one of the app's downloads fails because the phone has no room for it, or YouTube blocks it or answers in a way the app can't read, the app SHALL stop downloading by itself until its next check is due, 12 hours or more later, with no try in between, also when the run's check failed. A download of the app's that fails, such as one whose formats the phone can't decode, SHALL say why, as the downloads spec says, and the app SHALL NOT try it again by itself.

#### Scenario: No room on the phone
- **WHEN** one of the app's downloads fails with "Not enough space on this phone" and 5 more of the app's wait
- **THEN** the app stops downloading by itself that night, with no try, and the 5 still say "Waiting to download"

#### Scenario: YouTube blocks a download at night
- **WHEN** YouTube blocks one of the app's downloads at night
- **THEN** the app downloads nothing more by itself that night, with no try, and goes on with its downloads after its next check

## RENAMED Requirements

- FROM: `### Requirement: A failed check of the app's waits for the next time`
- TO: `### Requirement: A failed check of the app's goes on at the next try`
When a check that the app started fails because YouTube can't be reached or isn't loading, or because the phone failed, early or at the last channel, it SHALL NOT count as the app's check for the next 12 hours, and the app's next try SHALL go on with it, as "The app's check goes on where it stopped" says. Only a check that reached the last channel without failing SHALL count.
## MODIFIED Requirements

### Requirement: The app checks for new videos by itself while charging on an unmetered network
The app SHALL run the check for new videos that the subscriptions spec describes by itself, at most once every 12 hours, counted from the end of its last check that reached the last channel without failing, and only while the phone charges and is on an unmetered network, such as home Wi-Fi. Android SHALL pick the moment within those limits. The app SHALL NOT need to be open, and the schedule SHALL survive a restart of the phone and an update of the app.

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
- **WHEN** a check that the app started reached the last channel without failing at 23:00 and the phone stays plugged in on Wi-Fi until 07:00
- **THEN** the app starts no other check by itself before 11:00

#### Scenario: After a restart
- **WHEN** the phone restarts and is then plugged in on Wi-Fi, and the app isn't opened
- **THEN** the app's checks go on as before the restart

### Requirement: The app's check and the user's check are one
Only one check SHALL run at a time, whoever started it, apart from the moment after a cancel that the subscriptions spec's "A check for new videos saves every subscribed channel's uploads" allows. When the app's check is due while the user's check runs, the app SHALL NOT start a second check, and SHALL count the user's check as its own. While the app's check runs, the inbox's "Check for new videos" button SHALL NOT start another check, as the inbox spec's "The inbox shows a running check" says.

#### Scenario: Due during the user's check
- **WHEN** the user's check runs and the app's check comes due, and the user's check reaches the last channel without failing
- **THEN** no second check starts, and the app's next check comes 12 hours or more later

#### Scenario: The button during the app's check
- **WHEN** the app's check runs while the inbox shows
- **THEN** the "Check for new videos" button can't be tapped, and the line reads "Checking for new videos" until the check ends, then "Inbox", and the button can be tapped again

#### Scenario: Due during the user's check that fails
- **WHEN** the user's check runs and the app's check comes due, and the user's check stops because YouTube can't be reached
- **THEN** no second check starts then, and the app's next try, about 15 minutes later, runs the app's own check, starting after the last channel that the app's own check reached, or with the first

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
- **THEN** the app's next try, about 15 minutes later, starts with the fourth channel

### Requirement: The app's downloads stop when the conditions end
When the phone is unplugged or leaves the unmetered network during one of the app's downloads, it SHALL stop and keep its bytes. When Android stopped the app's work first, the app's downloads SHALL go on the next time the phone charges on an unmetered network, with no new check, other than going on with a check that failed. When the download saw its connection drop first, they SHALL go on at the app's next try, once the phone charges on an unmetered network, as "The app's overnight work tries again with a growing wait" says, or, after the fifth try, at the app's next time, 12 hours or more later.

#### Scenario: Unplugged in the morning
- **WHEN** the app's download is at 40 percent and the user unplugs the phone
- **THEN** no more of it downloads, the video says "Waiting to download", and the next time the phone charges on Wi-Fi it goes on from about 40 percent

#### Scenario: Leaving home Wi-Fi
- **WHEN** the app's download is at 40 percent and the phone, still plugged in, leaves home Wi-Fi
- **THEN** no more of it downloads, the video says "Waiting to download", and it goes on from about 40 percent the next time the phone charges on an unmetered network, or, if the download saw the connection drop before Android stopped the app's work, at the app's next try, once the phone charges on an unmetered network

#### Scenario: Android ends a long run
- **WHEN** the app has 10 videos to download, and Android ends its background run after 3 of them
- **THEN** the next run downloads the other 7 without checking every channel again

### Requirement: A failed check of the app's goes on at the next try
When a check that the app started fails because YouTube can't be reached or isn't loading, or because the phone failed, whether it stopped early or reached the last channel, it SHALL NOT count as the app's check for the next 12 hours. The app's next try SHALL go on with it, as "The app's overnight work tries again with a growing wait" and "The app's check goes on where it stopped" say. Only a check that reached the last channel without failing SHALL count.

#### Scenario: No connection overnight
- **WHEN** the phone charges on home Wi-Fi whose internet works, YouTube can't be reached, and the app's check runs
- **THEN** the check stops at its first channel, and the app's next try, about 15 minutes later, checks again from that channel

#### Scenario: A failure at the last channel
- **WHEN** the app's check asks for both of its 2 channels, and YouTube answers both in a way the app can't read
- **THEN** the check doesn't count, and the app's next try, about 15 minutes later, asks for both channels again

## REMOVED Requirements

### Requirement: A download of the app's that can't go on waits for the next night
**Reason**: With #61, a download of the app's that waits for a connection or for space under the storage limit no longer waits for the next night: the app tries again with a growing wait.
**Migration**: "The app's overnight work tries again with a growing wait" and "The app's tries stop after five in a row" cover those waits. "A download of the app's that finds no room or that YouTube blocks ends the night" keeps the cases of no room on the phone and of YouTube's blocks, with the scenarios "No room on the phone" and "YouTube blocks a download at night".
