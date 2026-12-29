## MODIFIED Requirements

### Requirement: Subscribing from a channel row takes effect at once
Tapping "Subscribe" in a channel row SHALL subscribe the user to that channel at once, with no question, keeping its ID, name and avatar links on the phone, and no description, because the excerpt isn't the whole description. The button SHALL then say "Subscribed", and a screen reader SHALL hear "Subscribed to" and the channel's name, once. Subscribing SHALL send nothing to YouTube, and SHALL save none of the channel's videos. When the phone can't save the subscription, such as when its storage is full, the button SHALL keep saying "Subscribe", and the app SHALL NOT crash.

#### Scenario: Subscribing
- **WHEN** the user taps "Subscribe" in the row of "Kettle and Crumb"
- **THEN** the button says "Subscribed", a screen reader says "Subscribed to Kettle and Crumb", and the channel is kept on the phone as subscribed, with its name, avatar links and no description

#### Scenario: The channel's page afterwards
- **WHEN** the user subscribed from a channel row, then opens that channel's page while YouTube can't be reached
- **THEN** the page shows the channel's name, no description, and "Subscribed"

#### Scenario: The inbox afterwards
- **WHEN** the user subscribed from a channel row, and has not opened the channel's page since
- **THEN** none of the channel's videos are saved on the phone, so the inbox shows none of them yet

#### Scenario: A subscription that can't be saved
- **WHEN** the user taps "Subscribe" in a channel row and the phone can't save the subscription
- **THEN** the button still says "Subscribe", and the results stay

### Requirement: Unsubscribing from a channel row asks first
Tapping "Subscribed" in a channel row SHALL open the channel page's Unsubscribe dialog, with the same words. "Unsubscribe" SHALL forget the subscription, the button SHALL say "Subscribe", and a screen reader SHALL hear "Subscribe to" and the channel's name. "Cancel", the back gesture and a tap outside the dialog SHALL close it and change nothing. The dialog SHALL stay open across a configuration change. When the phone can't remove the subscription, the dialog SHALL close, the button SHALL keep saying "Subscribed", and the app SHALL NOT crash.

#### Scenario: Unsubscribing
- **WHEN** the user taps "Subscribed" in the row of "Kettle and Crumb", then "Unsubscribe" in the dialog
- **THEN** the dialog asked "Unsubscribe from Kettle and Crumb?" and "Its new videos stop showing in your inbox.", the button now says "Subscribe", and the subscription is no longer kept on the phone

#### Scenario: Changing their mind
- **WHEN** the user taps "Subscribed", then "Cancel"
- **THEN** the dialog closes, and the button still says "Subscribed"

#### Scenario: A configuration change with the dialog open
- **WHEN** the dialog is open and the theme changes
- **THEN** the dialog is still open, for the same channel

#### Scenario: An unsubscribe that can't be saved
- **WHEN** the user confirms "Unsubscribe" in the dialog and the phone can't remove the subscription
- **THEN** the dialog closes, the button still says "Subscribed", and the results stay
