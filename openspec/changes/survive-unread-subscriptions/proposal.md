# Proposal

## Why

Search YouTube reads which channels the user subscribes to from the phone's database, for the Subscribe button in each channel row. Nothing catches a read that throws, so a database that can't be read crashes the app while the user searches (#378). The inbox, the Channels screen, the Downloads screen and the video screen already survive a read that fails. The youtube-search spec doesn't say what the user sees then.

## What Changes

- **The app stays open.** Searching, the results, and opening a video or a channel work as before when the subscriptions can't be read.
- **Channel rows show no Subscribe button then.** The app doesn't know whether the user is subscribed, and a button would claim one or the other. The rows already show no button until the first answer, so this adds no new look and no new words.
- **An open Unsubscribe dialog closes**, because it asks about a subscription the app can no longer read.
- **The buttons come back the next time the user opens Search YouTube**, if the read works then.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `youtube-search`: "A channel row says whether the user is subscribed" says what shows while the subscriptions can't be read.

## Impact

- `:feature:youtube-search-logic`: one new intent and its place in the reducer.
- `:feature:youtube-search-ui`: the ViewModel's read, its tests, and a screenshot test of channel rows without a button.
- No change to the database, the repositories, the strings or the network calls. Nothing is logged.
- One pull request, which closes #378.
