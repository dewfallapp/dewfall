# Proposal

## Why

The app crashes when the phone's database fails under a subscription (#390). A channel page reads whether the user is subscribed, and nothing catches a read that throws. Unsubscribe on the channel page, Subscribe and Unsubscribe on Search YouTube, and the Takeout import write to the database, and nothing catches a write that throws, such as on a full disk. #378 fixed the same gap for Search YouTube's read. The specs don't say what the user sees in these cases.

## What Changes

- **A channel page whose subscription can't be read** shows no card, as it already does before the first answer. The channel, its uploads and opening a video work as before, and an open Unsubscribe dialog closes. With no connection either, the page of a followed channel shows only that YouTube can't be reached. The next channel page the user opens reads again. There are no new words.
- **Subscribe or Unsubscribe that can't be saved**, on the channel page or on Search YouTube, changes nothing: the card or the button keeps showing what the phone holds, so the user can tap again. There are no new words. The channel page's Subscribe already works this way, and so does the Settings screen when a choice can't be saved.
- **A Takeout import whose channels can't be saved** adds none of them. The import screen shows a banner, as its other failures do: "Dewfall couldn't save your channels, so none were added. Your phone's storage may be full. Choose the file to try again." Its button says "Choose Takeout file", because the file is fine.

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `subscriptions`: the channel page's card, Subscribe and Unsubscribe, and the import's failures say what happens when the phone can't read or save.
- `youtube-search`: Subscribe and Unsubscribe in a channel row say what happens when the phone can't save.

## Impact

- `:feature:channel-page-logic` and `-ui`: one new intent, the ViewModel's read and its unsubscribe.
- `:feature:youtube-search-ui`: the ViewModel's two writes.
- `:core:model`, `:core:data` and `:feature:takeout-import-ui`: one new import failure, where the repository catches it, and its banner.
- No change to the database's schema, the queries or the network calls. The import logs one more warning, with no channel, name or file in it.
- One pull request, which closes #390.
