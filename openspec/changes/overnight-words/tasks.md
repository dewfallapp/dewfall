# Tasks

## 1. Search YouTube's intro

- [ ] 1.1 Set `youtube_search_intro_body` in feature/youtube-search-ui/src/main/res/values/strings.xml to "Videos you open from here stream right away. Subscribe to a channel and its new videos download overnight with the rest." and verify that it matches SearchYouTube-light.dc.html and -dark.dc.html word for word
- [ ] 1.2 Add `@Preview(name = "LargeFont", fontScale = 2f)` to BeforeTheFirstSearchScreenshot, record the module's references with `./gradlew :feature:youtube-search-ui:updateDebugScreenshotTestDefaultTestSuite`, and verify by looking at each image that only BeforeTheFirstSearchScreenshot's Light and Dark images changed and that its new LargeFont image shows the whole message

## 2. The Channels screen with no channels

- [ ] 2.1 Set `channels_no_channels_body` in feature/channels-ui/src/main/res/values/strings.xml to "Find channels with Search YouTube. Their new videos download overnight and wait for you in your inbox." and verify that it matches ChannelsTabEmpty-light.dc.html and -dark.dc.html word for word
- [ ] 2.2 Record the module's references with `./gradlew :feature:channels-ui:updateDebugScreenshotTestDefaultTestSuite`, and verify by looking at each image that only NoChannelsScreenshot (Light, Dark, LargeFont) and NoChannelsDynamicScreenshot changed, and that each shows the new text in full

## 3. The inbox with no channels

- [ ] 3.1 Set `inbox_no_channels_body` in feature/inbox-ui/src/main/res/values/strings.xml to "Find channels with Search YouTube. Their new videos download overnight and wait for you here." and verify that it matches StateNoChannels-light.dc.html and -dark.dc.html word for word
- [ ] 3.2 Record the module's references with `./gradlew :feature:inbox-ui:updateDebugScreenshotTestDefaultTestSuite`, and verify by looking at each image that only NoChannelsScreenshot (Light, Dark, LargeFont) and NoChannelsDynamicScreenshot changed, and that each shows the new text in full

## 4. Checks

- [ ] 4.1 Verify that no other copy of the old texts is left in the repository, outside openspec/changes/archive, with a search for "show in your inbox", "Their new videos show here" and "see its new videos"
- [ ] 4.2 Run `./gradlew spotlessCheck detekt lint test testDebugScreenshotTestDefaultTestSuite assembleDebug` and `python3 scripts/scan_screenshot_tests.py`, and verify that both pass

## Workflow follow-up

- Archive the change with /opsx:archive as the last commit of the pull request, then run the reviewer again.
