## MODIFIED Requirements

### Requirement: A channel row says whether the user is subscribed
Each channel row SHALL end with a button that says whether the user is subscribed: a tonal "Subscribe" with an add glyph, or an outlined "Subscribed" with a check glyph, so the word and glyph carry the state, never color alone. A screen reader SHALL hear "Subscribe to" or "Subscribed to" and the channel's name. The button SHALL show once the app has read the subscriptions, and follow them, whichever screen changed them. When the app can't read the subscriptions, also after it read them before, the channel rows SHALL show no button, an open Unsubscribe dialog SHALL close, the rest of the screen SHALL work as before, and the app SHALL NOT crash. The next time the user opens Search YouTube, the app SHALL read the subscriptions again.

#### Scenario: A channel the user follows
- **WHEN** the results hold a channel the user subscribed to
- **THEN** its row shows an outlined "Subscribed" button with a check glyph, which a screen reader hears as "Subscribed to" and the channel's name

#### Scenario: A channel the user doesn't follow
- **WHEN** the results hold a channel the user didn't subscribe to
- **THEN** its row shows a tonal "Subscribe" button with an add glyph, which a screen reader hears as "Subscribe to" and the channel's name

#### Scenario: A channel that moved
- **WHEN** the user is subscribed under an ID that YouTube now sends on to another channel, and search lists that channel under its new ID
- **THEN** its row shows "Subscribe", because no subscription is kept under the new ID

#### Scenario: Subscribed on the channel page
- **WHEN** the user opens a channel from the results, subscribes on its page, and goes back
- **THEN** that channel's row shows "Subscribed"

#### Scenario: The subscriptions can't be read
- **WHEN** the app can't read the subscriptions, and the user searches for "sourdough" and channels and videos match
- **THEN** the results show, the channel rows show no button, and tapping a channel row or a video row opens it

#### Scenario: The subscriptions can't be read any more
- **WHEN** the Unsubscribe dialog is open over the results, and reading the subscriptions fails
- **THEN** the dialog closes, nothing is unsubscribed, the channel rows show no button, and the results stay

#### Scenario: Opening Search YouTube again
- **WHEN** the subscriptions couldn't be read, the user leaves Search YouTube and opens it again, and the read works
- **THEN** the channel rows of the next results show their buttons
