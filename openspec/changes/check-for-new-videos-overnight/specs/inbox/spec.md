# Spec Delta

## MODIFIED Requirements

### Requirement: The inbox has a button that checks for new videos
While the user subscribes to at least one channel and the inbox could be read, its top bar SHALL show a button after the search button, which a screen reader SHALL hear as "Check for new videos". A tap SHALL start a check for new videos, as the subscriptions spec's "A check for new videos saves every subscribed channel's uploads" says. Besides the check that the app runs by itself, as the background-sync spec says, nothing else SHALL start one: not opening the app, and not pulling the list.

#### Scenario: Checking from the inbox
- **WHEN** the user subscribes to a channel whose uploads were never saved, and taps "Check for new videos"
- **THEN** the inbox shows that channel's new videos once the check has saved them, without the user doing anything else

#### Scenario: No channels yet
- **WHEN** the user subscribes to no channel
- **THEN** the top bar has no "Check for new videos" button

#### Scenario: An inbox that can't be read
- **WHEN** the inbox says "Your inbox can't be shown"
- **THEN** the top bar has no "Check for new videos" button, and the search button still works

#### Scenario: Opening the app sends nothing
- **WHEN** the user opens the app and doesn't tap "Check for new videos"
- **THEN** no request leaves the phone because of the opening

### Requirement: The inbox shows a running check
While a check runs, whether the user or the app started it, the line under "Dewfall" SHALL read "Checking for new videos", the button's glyph SHALL turn slowly, and the button SHALL NOT start another check. When the phone's animations are off, the glyph SHALL stay still and the words SHALL still change. The inbox SHALL show a check that is still running whenever it shows again, such as after the user opened a video.

#### Scenario: A tap while checking
- **WHEN** a check runs and the user taps the button again
- **THEN** no second check starts, and the line still reads "Checking for new videos"

#### Scenario: Coming back during a check
- **WHEN** the user starts a check, opens a video while it runs, and goes back to the inbox
- **THEN** the inbox reads "Checking for new videos" until the check ends, then "Inbox"

#### Scenario: Animations off
- **WHEN** the phone's animations are off and a check runs
- **THEN** the glyph doesn't turn, and the line reads "Checking for new videos"

#### Scenario: The app's own check
- **WHEN** the inbox shows while the phone charges on Wi-Fi, and the app starts its own check
- **THEN** the line reads "Checking for new videos" until the check ends, then "Inbox"

### Requirement: The inbox says when a check can't reach YouTube
When the last check stopped because YouTube couldn't be reached, and the user asked for that check, the inbox SHALL show a banner above its cards with the wifi_off glyph and "Couldn't check for new videos. YouTube can't be reached. Check your connection." When it stopped because YouTube isn't loading, and the user asked for it, the banner SHALL show the error glyph and "Couldn't check for new videos because YouTube isn't loading." Both SHALL offer "Try again", which starts a check. The banner SHALL go when the next check starts. A check that only the app asked for SHALL show no banner.

#### Scenario: No connection
- **WHEN** the phone has no connection and the user taps "Check for new videos"
- **THEN** the inbox still shows the videos it had, with the banner "Couldn't check for new videos. YouTube can't be reached. Check your connection." and "Try again"

#### Scenario: YouTube isn't loading
- **WHEN** YouTube refuses the check's requests
- **THEN** the inbox shows the banner "Couldn't check for new videos because YouTube isn't loading." and "Try again"

#### Scenario: Trying again
- **WHEN** the banner shows and the user taps "Try again"
- **THEN** the banner goes, and the line reads "Checking for new videos"

#### Scenario: All caught up
- **WHEN** the inbox says "You're all caught up" and a check can't reach YouTube
- **THEN** the banner shows above "You're all caught up"

#### Scenario: The app's own check fails
- **WHEN** the app's own check stops because the Wi-Fi's internet is down, and the user didn't tap "Check for new videos" during it
- **THEN** the line reads "Inbox" again, with no banner, and the inbox shows what it showed before

#### Scenario: The user tapped during the app's check
- **WHEN** the app's own check runs, the user taps "Check for new videos", and the check can't reach YouTube
- **THEN** the banner shows, as for a check the user started
