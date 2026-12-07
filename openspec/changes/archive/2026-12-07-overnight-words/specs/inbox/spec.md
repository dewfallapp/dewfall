## MODIFIED Requirements

### Requirement: The inbox says when it is empty
When the user subscribes to no channel, the inbox SHALL say "No channels yet", then "Find channels with Search YouTube. Their new videos download overnight and wait for you here.", with a "Search YouTube" button that opens Search YouTube. When the user subscribes to at least one channel and no video is in the inbox, it SHALL say "You're all caught up", then "Nothing new from your channel." for one channel, or the number of channels, such as "Nothing new from your 4 channels." Neither state SHALL suggest videos or channels.

#### Scenario: No channels yet
- **WHEN** the user subscribes to no channel
- **THEN** the inbox says "No channels yet" and "Find channels with Search YouTube. Their new videos download overnight and wait for you here.", and offers "Search YouTube", and tapping it opens Search YouTube

#### Scenario: All caught up
- **WHEN** the user subscribes to 4 channels and has marked every video in the inbox watched
- **THEN** the inbox says "You're all caught up" and "Nothing new from your 4 channels."

#### Scenario: Subscribed, nothing saved yet
- **WHEN** the user subscribes to channels whose uploads were never saved, such as after an import
- **THEN** the inbox says "You're all caught up" with the number of channels
