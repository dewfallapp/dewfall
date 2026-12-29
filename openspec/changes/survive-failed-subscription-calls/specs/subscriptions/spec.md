## MODIFIED Requirements

### Requirement: The page says whether the user is subscribed
Under the channel, the page SHALL show a card that says in words whether the user is subscribed, with a glyph as a second signal and never color alone, and the one action that changes it. The card SHALL show only once the page knows both the channel and whether the user is subscribed to it. When the app can't read whether the user is subscribed, also after it read it before, the page SHALL show no card, an open Unsubscribe dialog SHALL close, the rest of the page SHALL work as before, and the app SHALL NOT crash. The next time the user opens a channel page, the app SHALL read it again.

#### Scenario: A channel the user follows
- **WHEN** the user opens the page of a channel they subscribed to
- **THEN** the card shows a check glyph, "Subscribed", "New videos download overnight while your phone charges.", and a text button "Unsubscribe"

#### Scenario: A channel the user doesn't follow
- **WHEN** the user opens the page of a channel they didn't subscribe to
- **THEN** the card shows an add glyph, "Not subscribed", "Subscribe and this channel's new videos download overnight with the rest.", and a filled button "Subscribe" with the add glyph

#### Scenario: Before the page knows
- **WHEN** the page is still loading the channel, or hasn't yet read whether the user is subscribed
- **THEN** it shows no card

#### Scenario: The subscription can't be read
- **WHEN** the app can't read whether the user is subscribed, and the channel loads
- **THEN** the page shows the channel and its uploads with no card, and tapping an upload opens it

#### Scenario: The subscription can't be read any more
- **WHEN** the Unsubscribe dialog is open, and reading the subscription fails
- **THEN** the dialog closes, nothing is unsubscribed, the card goes, and the channel and its uploads stay

#### Scenario: Opening a channel page again
- **WHEN** the subscription couldn't be read, the user goes back and opens the channel's page again, and the read works
- **THEN** the page shows the card once the channel loads

### Requirement: Subscribe takes effect at once
Tapping "Subscribe" SHALL subscribe the user to the channel at once, with no question, and keep the channel's ID, name, description and avatar links on the phone. The card SHALL then show the subscribed state, and screen readers SHALL hear "Subscribed to" and the channel's name, once: a configuration change SHALL NOT make them hear it again. When the phone can't save the subscription, such as when its storage is full, the card SHALL keep saying "Not subscribed", with "Subscribe", and the app SHALL NOT crash.

#### Scenario: Subscribing
- **WHEN** the user taps "Subscribe" on the page of "Kettle and Crumb"
- **THEN** the card says "Subscribed", and a screen reader says "Subscribed to Kettle and Crumb"

#### Scenario: A subscription that can't be saved
- **WHEN** the user taps "Subscribe" and the phone can't save the subscription
- **THEN** the card still says "Not subscribed" and offers "Subscribe", and the page stays as it was

### Requirement: Unsubscribe asks first
Tapping "Unsubscribe" SHALL ask in a dialog: "Unsubscribe from" and the channel's name, then "Its new videos stop showing in your inbox.", with "Cancel" and "Unsubscribe". "Unsubscribe" SHALL forget the subscription, show the card's not subscribed state, and screen readers SHALL hear "Not subscribed to" and the channel's name. "Cancel", the back gesture and a tap outside the dialog SHALL close it and change nothing. The dialog SHALL stay open across a configuration change. When the phone can't remove the subscription, the dialog SHALL close, the card SHALL keep saying "Subscribed", and the app SHALL NOT crash.

#### Scenario: Unsubscribing
- **WHEN** the user taps "Unsubscribe", then "Unsubscribe" in the dialog
- **THEN** the card says "Not subscribed", a screen reader says "Not subscribed to Kettle and Crumb", and the subscription is no longer kept on the phone

#### Scenario: Changing their mind
- **WHEN** the user taps "Unsubscribe", then "Cancel"
- **THEN** the dialog closes, and the card still says "Subscribed"

#### Scenario: A configuration change with the dialog open
- **WHEN** the dialog is open and the theme changes
- **THEN** the dialog is still open

#### Scenario: An unsubscribe that can't be saved
- **WHEN** the user taps "Unsubscribe", then "Unsubscribe" in the dialog, and the phone can't remove the subscription
- **THEN** the dialog closes, the card still says "Subscribed" and offers "Unsubscribe", and the page stays as it was

### Requirement: A followed channel's page works offline
The page SHALL read whether the user is subscribed from the subscriptions kept on the phone, so its card is right after the app starts again. Subscribing and unsubscribing SHALL work without internet, once the page shows the channel. When the user follows a channel and YouTube can't answer, the page SHALL show the channel as the phone keeps it, the card, and the failure in place of the uploads. When the app can't read the subscription either, and the page has shown no channel yet, the page SHALL show only the failure.

#### Scenario: Opening the page again
- **WHEN** the user subscribed to a channel, closed the app, and opens that channel's page again
- **THEN** the card says "Subscribed"

#### Scenario: A followed channel offline
- **WHEN** the user subscribed to a channel and opens its page with no connection
- **THEN** the page shows the channel's name and the card with "Unsubscribe", and says that YouTube can't be reached in place of the uploads

#### Scenario: Unsubscribing and subscribing again offline
- **WHEN** the page of a followed channel shows with no connection, and the user unsubscribes, then taps "Subscribe"
- **THEN** the channel's name and the card stay on the page throughout, and the card says "Subscribed" again

#### Scenario: A channel not followed, offline
- **WHEN** the user opens the page of a channel they didn't subscribe to, with no connection
- **THEN** the page says that YouTube can't be reached, offers "Try again", and shows no card

#### Scenario: A followed channel offline that can't be read
- **WHEN** the user subscribed to a channel, and opens its page with no connection while the app can't read the subscription
- **THEN** the page says that YouTube can't be reached and offers "Try again", with no channel name and no card, and the app stays open

### Requirement: A failed import changes nothing
The import SHALL subscribe to nothing, and the screen SHALL say why and offer to choose another file, when the file holds no subscriptions table with at least one channel, when it can't be opened or read, such as a damaged .zip file, when it is a .csv file larger than 8 MiB, far more than any list of subscriptions, or when it is a .zip file larger than 256 MiB. In a .zip file, a .csv file larger than 8 MiB SHALL be passed over as not the subscriptions table. When the phone can't save the file's channels, such as when its storage is full, the import SHALL subscribe to none of them, the screen SHALL say so and offer to choose the file again, and the app SHALL NOT crash.

#### Scenario: A file with no channels
- **WHEN** the user picks a .zip file from Takeout that holds no subscriptions, or a file that isn't from Takeout
- **THEN** no channel is subscribed, and the screen says the file holds no channels and suggests the .zip file from Takeout or the subscriptions file in it

#### Scenario: A damaged file
- **WHEN** the user picks a .zip file that ends before its first file does
- **THEN** no channel is subscribed, and the screen says Dewfall couldn't read the file

#### Scenario: A file that is too large
- **WHEN** the user picks a .csv file larger than 8 MiB
- **THEN** no channel is subscribed, and the screen says the file is too large and to export only the subscriptions from Takeout

#### Scenario: A zip file that is too large
- **WHEN** the user picks a .zip file larger than 256 MiB, such as a Takeout export with videos
- **THEN** no channel is subscribed, and the screen says the file is too large and to export only the subscriptions from Takeout

#### Scenario: A zip file with a name that isn't UTF-8
- **WHEN** the user picks a .zip file in which a file's name isn't valid UTF-8
- **THEN** no channel is subscribed, and the screen says Dewfall couldn't read the file

#### Scenario: Choosing another file
- **WHEN** an import failed and the user chooses another file that holds channels
- **THEN** that file's channels are subscribed and reported

#### Scenario: Channels that can't be saved
- **WHEN** the user picks a file with 40 channels, and the phone can't save them
- **THEN** none of the 40 is subscribed, the channels that were subscribed before stay, and the screen says "Dewfall couldn't save your channels, so none were added. Your phone's storage may be full. Choose the file to try again." with a "Choose Takeout file" button

#### Scenario: Choosing the file again
- **WHEN** the channels couldn't be saved, the user picks the same file again, and the phone can save them
- **THEN** its channels are subscribed and reported
