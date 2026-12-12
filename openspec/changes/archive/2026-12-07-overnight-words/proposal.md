# Proposal

## Why

Until #60, Dewfall couldn't download by itself, so three screens tell a new user that a channel's new videos "show" in the inbox, where the design says they download overnight. PR #315, which closed #60, merged on December 2, 2026 (UTC), and the app now downloads the inbox's new videos overnight while the phone charges on an unmetered network. The three screens should make that promise again, in the design's words (#311).

## What Changes

Only words change. Every other part of the three screens stays as it is.

- **Search YouTube, before the first search.** The message under "Find a video or a channel" becomes the design's "Videos you open from here stream right away. Subscribe to a channel and its new videos download overnight with the rest." (SearchYouTube-light and -dark). It was "Videos you open from here stream right away. Subscribe to a channel to see its new videos in your inbox."
- **The Channels screen, no channels yet.** The text under "No channels yet" becomes the design's "Find channels with Search YouTube. Their new videos download overnight and wait for you in your inbox." (ChannelsTabEmpty-light and -dark). It was "Find channels with Search YouTube. Their new videos show in your inbox."
- **The inbox, no channels yet.** The text under "No channels yet" becomes the design's "Find channels with Search YouTube. Their new videos download overnight and wait for you here." (StateNoChannels-light and -dark). It was "Find channels with Search YouTube. Their new videos show here."

## Capabilities

### New Capabilities

None.

### Modified Capabilities

- `youtube-search`: "The screen explains itself before the first search" quotes the new message, and says that a subscribed channel's new videos download overnight.
- `subscriptions`: "The Channels screen says when there are no channels" quotes the new text.
- `inbox`: "The inbox says when it is empty" quotes the new text for no channels. The "all caught up" text stays.

## Impact

- `:feature:youtube-search-ui`, `:feature:channels-ui` and `:feature:inbox-ui`: one string each, and the screenshot reference images that show it. No composable, state, intent or reducer changes.
- No new dependency, no schema change, no permission. Nothing is sent anywhere.
- One pull request that closes #311 and archives this change as its last commit.
