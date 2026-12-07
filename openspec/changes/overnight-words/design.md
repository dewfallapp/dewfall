# Design

## Context

Each of the three texts is one string resource, which one composable reads: `youtube_search_intro_body` in `:feature:youtube-search-ui` (SearchResultsArea), `channels_no_channels_body` in `:feature:channels-ui` (ChannelsScreen's NoChannels) and `inbox_no_channels_body` in `:feature:inbox-ui` (InboxScreen's NoChannels). Their previews and screenshot tests already exist:

- Search YouTube's intro: BeforeTheFirstSearchScreenshot, in Light and Dark.
- The Channels screen and the inbox with no channels: NoChannelsScreenshot in Light, Dark and LargeFont, and NoChannelsDynamicScreenshot in DynamicLight.

The emulator test TakeoutImportTest finds the Channels screen's empty state by `channels_no_channels_body` through its resource, so it follows the new words by itself.

## Goals / Non-Goals

**Goals:**
- The three texts match the design's frames word for word, and the specs quote them.

**Non-Goals:**
- No other words on these screens change, such as the titles, the buttons, the inbox's "all caught up" state or the line under Search YouTube's title.
- The inbox's offline banner and the Downloads screen's rows belong to #310, and the Settings screen to #64.
- No layout change. Each text sits in the same component as today, which wraps it.

## Decisions

- **Change the strings' values, keep their names.** The names still say what each string is. Renaming them would touch the composables and the emulator test for nothing.
- **Search YouTube's spec quotes the message.** The requirement today says in its own words what the message says. Quoting the design's sentence, as the inbox and Channels requirements already do, lets the scenario check the words themselves.
- **Add a LargeFont image of Search YouTube's intro.** The new message is longer than the old one, and the intro has only Light and Dark images today. A `@Preview(name = "LargeFont", fontScale = 2f)` on BeforeTheFirstSearchScreenshot shows that the longer text wraps and stays readable at twice the font size. It is one more annotation on an existing one-call wrapper, which scripts/scan_screenshot_tests.py allows. The Channels screen and the inbox already have LargeFont images. The screen's dynamic color is already covered by ResultsDynamicScreenshot, which shows the results rather than the intro, and the empty states' by NoChannelsDynamicScreenshot.
- **Record the references again with the update task, and look at each changed image.** Only images that show one of the three texts should change: BeforeTheFirstSearchScreenshot (Light, Dark, and the new LargeFont), and both modules' NoChannelsScreenshot and NoChannelsDynamicScreenshot. Any other changed image means something else moved, and stops the work.

## Risks / Trade-offs

- [The words promise downloads that a condition can hold back, such as a full storage limit, or a phone that never charges on Wi-Fi] → The design chose these words for the first-run screens. The Settings screen's "Overnight downloads" card and the Downloads screen's storage card already say when downloads wait. This change adds no condition to the words.
- [A longer text could push the buttons below the fold at large font] → The LargeFont images show it. The empty states scroll, as they do today.
