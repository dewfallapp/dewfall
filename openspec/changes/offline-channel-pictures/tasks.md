# Tasks

## 1. Where a picture lives and how a channel names it

- [x] 1.1 In `:core:model`, add `CHANNEL_CARD_EMBLEM_DP`, `savedChannelPictureWidthPx(density)`, `YOUTUBE_AVATAR_HOSTS` and `isYouTubeAvatarLink`, and `savedPicture: String?` on SubscribedChannel; make the inbox's and the Channels screen's emblem sizes use the width; verify with JVM tests of the width and of the link check (both avatar hosts in any case, i.ytimg.com, other hosts, plain HTTP, a subdomain), and the screenshot tests, which don't change.
- [ ] 1.2 In `:core:database`, add the nullable `picture_file` and `picture_link` columns to ChannelEntity, and ChannelDao's `setPicture` and `pictureFiles`; commit the schema file that the build writes; verify with DAO tests on Android 10 that a new subscription has no picture, `setPicture` sets it and returns 1, returns 0 for a channel that isn't subscribed, `saveChannelUploads` keeps it, `moveSubscription`'s new row has none, and `pictureFiles` lists the names.
- [x] 1.3 In `:core:data`, add ChannelPictureFiles with `channelPictureFiles(context)`, provided by Hilt; verify with JVM tests that `isPicture` accepts `<root>/<uuid>` and refuses a `.part` file, another name, an upper-case UUID, another depth, a path with `.` or `..`, a relative path and a path outside the root.
- [x] 1.4 Make RoomSubscriptionsRepository fill `savedPicture` from the row; verify with its unit tests that a row with a picture gives the file's absolute path and one without gives null, in `subscribedChannels`, `subscribedChannel` and `channelOverviews`.

## 2. Saving and cleaning up

- [x] 2.1 In `:core:download`, move ThumbnailSaver's request and write into ImageFileFetch, and make ThumbnailSaver call it; verify with ThumbnailSaverTest and the runner tests, unchanged.
- [x] 2.2 Add the ChannelPictureSaver interface in `:core:data`, and its `:core:download` implementation, bound by Hilt: `linkToSave` picks the size for the width at this density and keeps only an avatar host's link; `save` calls ImageFileFetch and logs a warning with the reason's name when it fails; verify with JVM tests for the size picked, a link on i.ytimg.com or another host (none), a saved image, a 404, a non-image, an answer over 1 MiB, a failed connection and a cancellation that cancels the call.
- [x] 2.3 Add ChannelPictures in `:core:data`, a singleton with a Mutex: `keep(id)` and `cleanUp()` as design.md says; verify with JVM tests using a fake saver and the database's fake or in-memory DAO: a first save, the same link with its file (no request), the same link with its file missing (a request), a new link (new file, old one deleted), no avatars, a failed save (row unchanged), an unsubscribe during the save (new file deleted), and a cleanup that deletes unnamed files and `.part` files and keeps named ones, and waits for a save in progress.
- [x] 2.4 Call `cleanUp` at the start of each check and `keep` after each channel's save, under the ID YouTube answered for, and count saved pictures in the check's end log line; call `cleanUp` after `unsubscribe` and `moveSubscription` in RoomSubscriptionsRepository; call `keep` after the channel's progress is saved, and send no more picture requests in that check after one fails to reach the host or times out; verify with RepositoriesUploadsChecker tests that a saved channel's picture is kept, a run stopped during a picture request starts its next run after that channel, a picture that can't connect stops the check's later picture requests while a 404 doesn't, a skipped or unreached channel's isn't asked for, a failed picture changes no outcome, a moved channel's picture is kept under the new ID, a cancelled check cancels a picture in progress and asks for no more, and repository tests that unsubscribe and a move clean up.
- [ ] 2.5 Add an emulator test with FakeImageCallsModule answering a made-up avatar link on yt3.ggpht.com, and a fake channel with that avatar and no videos, which no other test subscribes to or lists, so no screen shows it and no activity is launched: subscribe through the repository, run a check, and verify the picture file holds the image, `savedPicture` names it, the image loader opens it and refuses a copy under another name, and unsubscribing deletes it; verify with `:app:connectedDebugAndroidTest` on emulator-5556.

## 3. Showing it

- [x] 3.1 Make ImageLinkRule allow a File that is a saved thumbnail or a saved channel picture, and still refuse every other File and every `file:` link; verify with `:app`'s JVM tests.
- [x] 3.2 Give ChannelAvatar `savedPicture`, passed to RemoteImage, whose parameter becomes `savedImage`; verify with `:core:ui`'s unit tests of `imageModel`, and the screenshot tests, which don't change.
- [x] 3.3 Carry the saved pictures in the inbox's Loaded intent and card group, and pass them, and the Channels screen's, to ChannelAvatar; verify with the inbox reducer's and ViewModel's tests, the Channels screen's tests, and the screenshot tests.

## 4. Docs

- [x] 4.1 Add a dated note to ADR 0011 (the saved channel pictures that ImageLinkRule allows, and the check's requests through the image client) and to ADR 0012 (the overnight check now also requests channel pictures), update docs/architecture.md (the check, the pictures' folder, the shared fetch), PRIVACY.md (the pictures are kept, and a check requests them), docs/testing.md#emulator-tests and AGENTS.md (the architecture rule's images exception names the check's picture saves through `@ImageCalls`, and the testing rule what the fake image calls answer), the KDoc of `unsubscribe` (it waits for a picture save in progress), the KDoc of the changed classes, and add #297 as a Phase 7 task line in docs/roadmap.md; verify each sentence against the specs of this change.

## 5. Checks

- [ ] 5.1 Run `./gradlew spotlessCheck detekt lint test testDebugScreenshotTestDefaultTestSuite assembleDebug` and `python3 scripts/scan_screenshot_tests.py`, and the hand check: subscribe to a channel, run a check, turn off the connection, clear the app's cache, and see its picture in the inbox's card and on the Channels screen; then run two checks in a row online and see the second's log line count 0 pictures.

## Workflow follow-up

- Run the reviewer, then the pre-push gate, then open the pull request that closes #297.
- Archive this change with /opsx:archive as the pull request's last commit, and run the reviewer again on it.
