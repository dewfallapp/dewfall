## MODIFIED Requirements

### Requirement: The page says whether the user is subscribed
Under the channel, the page SHALL show a card that says in words whether the user is subscribed, with a glyph as a second signal and never color alone, and the one action that changes it. The card SHALL show only once the page knows both the channel and whether the user is subscribed to it.

#### Scenario: A channel the user follows
- **WHEN** the user opens the page of a channel they subscribed to
- **THEN** the card shows a check glyph, "Subscribed", "New videos download overnight while your phone charges.", and a text button "Unsubscribe"

#### Scenario: A channel the user doesn't follow
- **WHEN** the user opens the page of a channel they didn't subscribe to
- **THEN** the card shows an add glyph, "Not subscribed", "Subscribe and this channel's new videos download overnight with the rest.", and a filled button "Subscribe" with the add glyph

#### Scenario: Before the page knows
- **WHEN** the page is still loading the channel, or hasn't yet read whether the user is subscribed
- **THEN** it shows no card
