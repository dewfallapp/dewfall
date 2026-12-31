# Spec Delta

## MODIFIED Requirements

### Requirement: The inbox has a button that checks for new videos
While the user subscribes to at least one channel and the inbox could be read, its top bar SHALL show a button before the search button, which a screen reader SHALL hear as "Check for new videos". The search button SHALL keep its place whether or not this button shows. A tap SHALL start a check for new videos, as the subscriptions spec's "A check for new videos saves every subscribed channel's uploads" says. Besides the check that the app runs by itself, as the background-sync spec says, nothing else SHALL start one: not opening the app, and not pulling the list.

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
- **THEN** no request leaves the phone because of the opening, apart from the app's own check when it is already due, as the background-sync spec's "Opening the app doesn't start the app's own check" says, and the only other requests that may leave it are for the images that the inbox shows, as the list-images spec says, and for a download the user started that goes on, as "The inbox keeps videos private" says

#### Scenario: Tapping search as the inbox opens
- **WHEN** the user taps the search button while the inbox's read answers, or right after subscribing to a first channel
- **THEN** the "Choosing a search" sheet opens, and no check for new videos starts
